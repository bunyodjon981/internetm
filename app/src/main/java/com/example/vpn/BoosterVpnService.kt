package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.model.BoostTier
import com.example.model.formatSpeedKb
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

class BoosterVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dnsProcessor = DnsPacketProcessor()
    private val writeLock = Any()
    private val txIdGen = AtomicInteger(100)

    private var tunInterface: ParcelFileDescriptor? = null
    private var tunnelJob: Job? = null
    private var statsNotifJob: Job? = null
    private var currentTier: BoostTier = BoostTier.FIVE_X

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopBooster()
                return START_NOT_STICKY
            }

            ACTION_PREWARM -> {
                val hosts = intent.getStringArrayListExtra(EXTRA_HOSTS).orEmpty()
                if (hosts.isNotEmpty()) {
                    serviceScope.launch {
                        preWarmHosts(hosts, currentTier)
                    }
                }
                return START_STICKY
            }

            ACTION_START, null -> {
                val tierName = intent?.getStringExtra(EXTRA_TIER)
                val tier = BoostTier.entries.firstOrNull { it.name == tierName } ?: BoostTier.FIVE_X
                startBooster(tier)
                return START_STICKY
            }

            else -> return START_NOT_STICKY
        }
    }

    private fun startBooster(tier: BoostTier) {
        currentTier = tier
        tunnelJob?.cancel()
        statsNotifJob?.cancel()
        closeTun()

        BoosterStatsRepository.resetSessionCounters()
        BoosterStatsRepository.setReconnecting(tier)
        dnsProcessor.clearCache()

        // Start foreground immediately with initial notification to satisfy Android FGS timing rules
        promoteToForeground(buildOngoingNotification(tier, downloadBps = 0L, uploadBps = 0L, avgLatencyMs = 0L))

        tunnelJob = serviceScope.launch {
            // Brief real interface reset window so Android refreshes network routes cleanly
            delay(850L)

            val established = establishTun(tier)
            if (established == null) {
                BoosterStatsRepository.setError("VPN ruxsati berilmadi yoki tizim rad etdi.")
                stopSelf()
                return@launch
            }

            tunInterface = established
            BoosterStatsRepository.setActive(tier)
            postBoostActivatedBanner(tier)
            updateOngoingNotification(tier, 0L, 0L)

            // Pre-warm popular messaging & media CDNs immediately
            launch {
                preWarmHosts(DEFAULT_PREWARM_HOSTS, tier)
            }

            startNotificationStatsLoop(tier)
            runTunnelReadLoop(established, tier)
        }
    }

    private fun establishTun(tier: BoostTier): ParcelFileDescriptor? {
        return try {
            Builder()
                .setSession("TezNet • ${tier.title}")
                .addAddress(VPN_CLIENT_IP, 32)
                .addDnsServer(VPN_DNS_IP)
                .addRoute(VPN_DNS_IP, 32)
                .setMtu(1500)
                .setBlocking(true)
                .establish()
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun runTunnelReadLoop(pfd: ParcelFileDescriptor, tier: BoostTier) {
        val inputStream = FileInputStream(pfd.fileDescriptor)
        val outputStream = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(32767)

        try {
            while (serviceScope.isActive && tunInterface === pfd) {
                val length = inputStream.read(buffer)
                if (length < 0) break
                if (length == 0) continue

                val packetCopy = buffer.copyOf(length)
                val parsed = dnsProcessor.parseIpv4UdpDns(packetCopy, length) ?: continue

                serviceScope.launch(Dispatchers.IO) {
                    handleDnsPacket(parsed, outputStream, tier)
                }
            }
        } catch (_: Exception) {
            // Tunnel closed or interrupted during stop/reconnect
        }
    }

    private suspend fun handleDnsPacket(
        parsed: ParsedUdpDnsPacket,
        outputStream: FileOutputStream,
        tier: BoostTier,
    ) {
        val question = parsed.question
        val startNs = System.nanoTime()

        if (question != null) {
            val cached = dnsProcessor.getCachedResponse(question)
            if (cached != null) {
                val responsePacket = dnsProcessor.buildIpv4UdpResponse(parsed, cached.responseBytes)
                writePacketSafe(outputStream, responsePacket)
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                BoosterStatsRepository.recordDnsResolution(
                    domain = question.qname,
                    latencyMs = elapsedMs,
                    fromCache = true,
                    resolver = "${cached.resolver} (Kesh)",
                )
                return
            }
        }

        val upstreamResult = raceUpstreamDns(parsed.dnsPayload, tier.dnsServers)
        if (upstreamResult != null) {
            val (dnsResp, resolverIp) = upstreamResult
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            if (question != null) {
                dnsProcessor.putCachedResponse(
                    question = question,
                    responseBytes = dnsResp,
                    ttlSeconds = tier.cacheTtlSeconds,
                    resolver = resolverIp,
                )
                BoosterStatsRepository.recordDnsResolution(
                    domain = question.qname,
                    latencyMs = elapsedMs,
                    fromCache = false,
                    resolver = resolverIp,
                )
            }
            val responsePacket = dnsProcessor.buildIpv4UdpResponse(parsed, dnsResp)
            writePacketSafe(outputStream, responsePacket)
        }
    }

    private fun writePacketSafe(outputStream: FileOutputStream, packet: ByteArray) {
        synchronized(writeLock) {
            try {
                outputStream.write(packet)
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun raceUpstreamDns(
        queryPayload: ByteArray,
        servers: List<String>,
    ): Pair<ByteArray, String>? = kotlinx.coroutines.coroutineScope {
        val winner = CompletableDeferred<Pair<ByteArray, String>?>()
        val jobs = servers.map { serverIp ->
            launch(Dispatchers.IO) {
                val response = sendUdpDnsQuery(queryPayload, serverIp)
                if (response != null) {
                    winner.complete(response to serverIp)
                }
            }
        }
        val result = withTimeoutOrNull(1800L) {
            winner.await()
        }
        jobs.forEach { it.cancel() }
        result
    }

    private fun sendUdpDnsQuery(queryPayload: ByteArray, serverIp: String): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            protect(socket)
            socket.soTimeout = 1500
            val address = InetAddress.getByName(serverIp)
            val outPacket = DatagramPacket(queryPayload, queryPayload.size, address, 53)
            socket.send(outPacket)

            val respBuffer = ByteArray(4096)
            val inPacket = DatagramPacket(respBuffer, respBuffer.size)
            socket.receive(inPacket)
            respBuffer.copyOf(inPacket.length)
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun preWarmHosts(hosts: List<String>, tier: BoostTier) {
        hosts.forEach { host ->
            val txId = txIdGen.getAndIncrement() and 0xFFFF
            val queryPayload = dnsProcessor.buildDnsQueryPayload(host, txId, qtype = 1)
            val question = dnsProcessor.parseDnsQuestion(queryPayload) ?: return@forEach
            if (dnsProcessor.getCachedResponse(question) != null) return@forEach

            val startNs = System.nanoTime()
            val upstream = raceUpstreamDns(queryPayload, tier.dnsServers)
            if (upstream != null) {
                val (respBytes, resolverIp) = upstream
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                dnsProcessor.putCachedResponse(
                    question = question,
                    responseBytes = respBytes,
                    ttlSeconds = tier.cacheTtlSeconds,
                    resolver = resolverIp,
                )
                BoosterStatsRepository.recordDnsResolution(
                    domain = host,
                    latencyMs = elapsedMs,
                    fromCache = false,
                    resolver = "$resolverIp (Pre-warm)",
                )
            }
        }
    }

    private fun startNotificationStatsLoop(tier: BoostTier) {
        statsNotifJob = serviceScope.launch {
            var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var prevTime = System.currentTimeMillis()
            while (isActive) {
                delay(2000L)
                val now = System.currentTimeMillis()
                val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val elapsedMs = (now - prevTime).coerceAtLeast(1L)
                val rxBps = if (curRx >= prevRx) ((curRx - prevRx) * 1000L) / elapsedMs else 0L
                val txBps = if (curTx >= prevTx) ((curTx - prevTx) * 1000L) / elapsedMs else 0L
                prevRx = curRx
                prevTx = curTx
                prevTime = now
                updateOngoingNotification(tier, rxBps, txBps)
            }
        }
    }

    private fun stopBooster() {
        tunnelJob?.cancel()
        statsNotifJob?.cancel()
        closeTun()
        dnsProcessor.clearCache()
        BoosterStatsRepository.setIdle()
        val nm = getSystemService(NotificationManager::class.java)
        nm?.cancel(NOTIF_ID_ALERT)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeTun() {
        try {
            tunInterface?.close()
        } catch (_: Exception) {
        }
        tunInterface = null
    }

    override fun onRevoke() {
        stopBooster()
        super.onRevoke()
    }

    override fun onDestroy() {
        tunnelJob?.cancel()
        statsNotifJob?.cancel()
        closeTun()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID_ONGOING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIF_ID_ONGOING, notification)
            }
        } catch (_: Exception) {
        }
    }

    private fun updateOngoingNotification(tier: BoostTier, downloadBps: Long, uploadBps: Long) {
        val stats = BoosterStatsRepository.state.value
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(
            NOTIF_ID_ONGOING,
            buildOngoingNotification(tier, downloadBps, uploadBps, stats.avgLatencyMs),
        )
    }

    private fun buildOngoingNotification(
        tier: BoostTier,
        downloadBps: Long,
        uploadBps: Long,
        avgLatencyMs: Long,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = Intent(this, BoosterVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val pingLabel = if (avgLatencyMs > 0) "${avgLatencyMs} ms" else "tayyor"
        val title = getString(R.string.notif_title_active, tier.title)
        val body = getString(
            R.string.notif_body_active,
            formatSpeedKb(downloadBps),
            formatSpeedKb(uploadBps),
            pingLabel,
        )

        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_bolt)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.boost_off_cta), stopPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun postBoostActivatedBanner(tier: BoostTier) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            2,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_bolt)
            .setContentTitle(getString(R.string.notif_alert_title))
            .setContentText(getString(R.string.notif_alert_body, tier.title))
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .build()

        nm.notify(NOTIF_ID_ALERT, notif)
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val statusChannel = NotificationChannel(
                CHANNEL_STATUS,
                getString(R.string.notif_channel_status),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Internet tezlashtirish holati haqida doimiy bildirishnoma"
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS,
                getString(R.string.notif_channel_alerts),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Internet oshirilganda tepada ko'rinadigan tezkor xabar"
            }
            nm.createNotificationChannel(statusChannel)
            nm.createNotificationChannel(alertChannel)
        }
    }

    companion object {
        const val ACTION_START = "com.example.vpn.ACTION_START"
        const val ACTION_STOP = "com.example.vpn.ACTION_STOP"
        const val ACTION_PREWARM = "com.example.vpn.ACTION_PREWARM"
        const val EXTRA_TIER = "extra_tier"
        const val EXTRA_HOSTS = "extra_hosts"

        private const val VPN_CLIENT_IP = "10.255.0.2"
        private const val VPN_DNS_IP = "10.255.0.1"
        private const val CHANNEL_STATUS = "teznet_status_channel"
        private const val CHANNEL_ALERTS = "teznet_alert_channel"
        private const val NOTIF_ID_ONGOING = 1001
        private const val NOTIF_ID_ALERT = 1002

        val DEFAULT_PREWARM_HOSTS = listOf(
            "telegram.org",
            "t.me",
            "api.telegram.org",
            "cdn1.telegram-cdn.org",
            "cdn4.telegram-cdn.org",
            "google.com",
            "youtube.com",
            "instagram.com",
            "cloudflare.com",
        )

        fun startService(context: Context, tier: BoostTier) {
            val intent = Intent(context, BoosterVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TIER, tier.name)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, BoosterVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun preWarmHosts(context: Context, hosts: List<String>) {
            val intent = Intent(context, BoosterVpnService::class.java).apply {
                action = ACTION_PREWARM
                putStringArrayListExtra(EXTRA_HOSTS, ArrayList(hosts))
            }
            context.startService(intent)
        }
    }
}
