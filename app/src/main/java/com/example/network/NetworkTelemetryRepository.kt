package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import com.example.model.BoostTier
import com.example.model.DnsBenchmarkItem
import com.example.model.LiveTrafficSpeed
import com.example.model.NetworkInfoState
import com.example.model.SpeedTestResult
import com.example.model.TargetAppEndpoint
import com.example.vpn.BoosterStatsRepository
import com.example.vpn.BoosterVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

class NetworkTelemetryRepository(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val httpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(12, 3, TimeUnit.MINUTES))
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    fun observeLiveTrafficSpeed(): Flow<LiveTrafficSpeed> = flow {
        val initialRx = TrafficStats.getTotalRxBytes()
        val initialTx = TrafficStats.getTotalTxBytes()
        if (initialRx == TrafficStats.UNSUPPORTED.toLong() || initialTx == TrafficStats.UNSUPPORTED.toLong()) {
            emit(LiveTrafficSpeed(isSupported = false))
            return@flow
        }

        var prevRx = initialRx
        var prevTx = initialTx
        var prevTime = System.currentTimeMillis()
        var peakRx = 0L

        emit(LiveTrafficSpeed())

        while (currentCoroutineContext().isActive) {
            delay(1000L)
            val now = System.currentTimeMillis()
            val curRx = TrafficStats.getTotalRxBytes()
            val curTx = TrafficStats.getTotalTxBytes()
            val elapsedMs = (now - prevTime).coerceAtLeast(1L)

            val rxRate = if (curRx >= prevRx) ((curRx - prevRx) * 1000L) / elapsedMs else 0L
            val txRate = if (curTx >= prevTx) ((curTx - prevTx) * 1000L) / elapsedMs else 0L

            if (rxRate > peakRx) peakRx = rxRate

            prevRx = curRx
            prevTx = curTx
            prevTime = now

            emit(
                LiveTrafficSpeed(
                    downloadBytesPerSec = rxRate,
                    uploadBytesPerSec = txRate,
                    peakDownloadBytesPerSec = peakRx,
                    isSupported = true,
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    fun observeNetworkState(): Flow<NetworkInfoState> = callbackFlow {
        fun emitCurrent() {
            trySend(readCurrentNetworkState())
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = emitCurrent()
            override fun onLost(network: Network) = emitCurrent()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = emitCurrent()
        }

        emitCurrent()
        val request = NetworkRequest.Builder().build()
        try {
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
        }

        awaitClose {
            try {
                connectivityManager.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    fun readCurrentNetworkState(): NetworkInfoState {
        val activeNetwork = connectivityManager.activeNetwork
        val caps = if (activeNetwork != null) {
            connectivityManager.getNetworkCapabilities(activeNetwork)
        } else {
            null
        }
        val allNetworksVpn = connectivityManager.allNetworks.any { net ->
            connectivityManager.getNetworkCapabilities(net)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }

        if (caps == null) {
            return NetworkInfoState(
                isConnected = false,
                transportLabel = "Internet yo‘q",
                isVpnActive = allNetworksVpn,
            )
        }

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil tarmoq (4G/5G)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Tunnel"
            else -> "Tarmoq"
        }

        val isConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        return NetworkInfoState(
            isConnected = isConnected,
            transportLabel = transport,
            downstreamKbps = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0),
            upstreamKbps = caps.linkUpstreamBandwidthKbps.coerceAtLeast(0),
            isVpnActive = allNetworksVpn || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
        )
    }

    suspend fun measureTcpPingMs(host: String, port: Int = 443): Long? = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var socket: Socket? = null
        try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), 2500)
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun measureDnsResolveMs(domain: String): Long? = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        try {
            InetAddress.getAllByName(domain)
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun runRealSpeedTest(): SpeedTestResult = withContext(Dispatchers.IO) {
        val pingMs = measureTcpPingMs("1.1.1.1", 443)
            ?: measureTcpPingMs("8.8.8.8", 443)
        val dnsMs = measureDnsResolveMs("cdn1.telegram-cdn.org")
            ?: measureDnsResolveMs("google.com")

        if (pingMs == null) {
            return@withContext SpeedTestResult(
                isRunning = false,
                error = "Tarmoqqa ulanib bo‘lmadi. Wi-Fi yoki Mobil internetni tekshiring.",
                timestampMs = System.currentTimeMillis(),
            )
        }

        try {
            val request = Request.Builder()
                .url("https://speed.cloudflare.com/__down?bytes=2000000")
                .header("Cache-Control", "no-cache")
                .build()

            val startNs = System.nanoTime()
            var totalBytes = 0L
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SpeedTestResult(
                        isRunning = false,
                        pingMs = pingMs,
                        dnsSpeedMs = dnsMs,
                        error = "Tezlik serveri javob bermadi (HTTP ${response.code}).",
                        timestampMs = System.currentTimeMillis(),
                    )
                }
                val stream = response.body?.byteStream()
                val buf = ByteArray(16 * 1024)
                if (stream != null) {
                    while (true) {
                        val read = stream.read(buf)
                        if (read == -1) break
                        totalBytes += read
                    }
                }
            }
            val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)

            SpeedTestResult(
                isRunning = false,
                pingMs = pingMs,
                downloadMbps = mbps,
                dnsSpeedMs = dnsMs,
                timestampMs = System.currentTimeMillis(),
            )
        } catch (e: Exception) {
            SpeedTestResult(
                isRunning = false,
                pingMs = pingMs,
                dnsSpeedMs = dnsMs,
                error = "Tezlik o‘lchashda xatolik: ${e.localizedMessage ?: "ulanish uzildi"}",
                timestampMs = System.currentTimeMillis(),
            )
        }
    }

    suspend fun benchmarkDnsServers(items: List<DnsBenchmarkItem>): List<DnsBenchmarkItem> =
        withContext(Dispatchers.IO) {
            items.map { item ->
                val ping = measureTcpPingMs(item.ip, 53) ?: measureTcpPingMs(item.ip, 443)
                item.copy(latencyMs = ping, isChecking = false)
            }
        }

    suspend fun preWarmAppEndpoints(
        targets: List<TargetAppEndpoint>,
        isBoosterActive: Boolean,
        tier: BoostTier,
    ): List<TargetAppEndpoint> = withContext(Dispatchers.IO) {
        if (isBoosterActive) {
            val allHosts = targets.flatMap { it.hosts }.distinct()
            BoosterVpnService.preWarmHosts(context, allHosts)
        }

        targets.map { target ->
            var warmedOk = false
            target.hosts.forEach { host ->
                val ms = measureDnsResolveMs(host)
                if (ms != null) {
                    warmedOk = true
                    if (!isBoosterActive) {
                        BoosterStatsRepository.recordDnsResolution(
                            domain = host,
                            latencyMs = ms,
                            fromCache = false,
                            resolver = "Tizim DNS (${tier.badge})",
                        )
                    }
                }
            }
            // Warm TLS/HTTP keep-alive pool for faster subsequent media/API requests
            try {
                val headReq = Request.Builder()
                    .url("https://${target.hosts.first()}")
                    .head()
                    .build()
                httpClient.newCall(headReq).execute().close()
            } catch (_: Exception) {
            }
            val ping = measureTcpPingMs(target.tcpPingHost, 443)
            target.copy(lastPingMs = ping, isWarmed = warmedOk || ping != null)
        }
    }

    fun clearConnectionPools() {
        httpClient.connectionPool.evictAll()
    }
}
