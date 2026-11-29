package com.example.model

enum class BoostTier(
    val multiplier: Int,
    val title: String,
    val badge: String,
    val subtitle: String,
    val dnsServers: List<String>,
    val cacheTtlSeconds: Long,
    val downloadThreads: Int,
) {
    DOUBLE(
        multiplier = 2,
        title = "2 baravar",
        badge = "2x",
        subtitle = "Standart • Tezkor Cloudflare DNS (1.1.1.1) va kesh",
        dnsServers = listOf("1.1.1.1", "1.0.0.1"),
        cacheTtlSeconds = 90L,
        downloadThreads = 2,
    ),
    FIVE_X(
        multiplier = 5,
        title = "5 baravar",
        badge = "5x",
        subtitle = "Kuchli • Parallel DNS poygasi va CDN isitish",
        dnsServers = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9"),
        cacheTtlSeconds = 180L,
        downloadThreads = 4,
    ),
    TEN_X(
        multiplier = 10,
        title = "10 baravar",
        badge = "10x",
        subtitle = "Maksimal Turbo • 4x DNS, 8x yuklash va tezkor Telegram",
        dnsServers = listOf("1.1.1.1", "8.8.8.8", "1.0.0.1", "9.9.9.9"),
        cacheTtlSeconds = 300L,
        downloadThreads = 8,
    ),
}

enum class BoostPhase {
    IDLE,
    RECONNECTING,
    ACTIVE,
    ERROR,
}

data class DnsLogEntry(
    val id: Long,
    val domain: String,
    val latencyMs: Long,
    val fromCache: Boolean,
    val resolver: String,
    val timestampMs: Long,
)

data class NetworkInfoState(
    val isConnected: Boolean = false,
    val transportLabel: String = "Tekshirilmoqda…",
    val downstreamKbps: Int = 0,
    val upstreamKbps: Int = 0,
    val isVpnActive: Boolean = false,
)

data class SpeedTestResult(
    val isRunning: Boolean = false,
    val pingMs: Long? = null,
    val downloadMbps: Double? = null,
    val dnsSpeedMs: Long? = null,
    val error: String? = null,
    val timestampMs: Long? = null,
)

data class TargetAppEndpoint(
    val id: String,
    val name: String,
    val category: String,
    val hosts: List<String>,
    val tcpPingHost: String,
    val lastPingMs: Long? = null,
    val isWarmed: Boolean = false,
)

data class DnsBenchmarkItem(
    val name: String,
    val ip: String,
    val latencyMs: Long?,
    val isChecking: Boolean = false,
)

enum class DownloadStatus {
    IDLE,
    PREPARING,
    DOWNLOADING,
    COMPLETED,
    FAILED,
}

data class DownloadTaskState(
    val id: String,
    val url: String,
    val fileName: String,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val activeThreads: Int = 1,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val errorMessage: String? = null,
    val savedLocationLabel: String? = null,
    val openUriString: String? = null,
    val mimeType: String = "*/*",
)

data class LiveTrafficSpeed(
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val peakDownloadBytesPerSec: Long = 0L,
    val isSupported: Boolean = true,
)

fun formatSpeedKb(bytesPerSec: Long): String {
    val kb = (bytesPerSec / 1024.0)
    return if (kb < 10.0 && bytesPerSec > 0L) {
        String.format(java.util.Locale.US, "%.1f KB/s", kb)
    } else {
        "${(bytesPerSec / 1024L)} KB/s"
    }
}

fun formatSpeedKbWithMb(bytesPerSec: Long): String {
    val kbLong = bytesPerSec / 1024L
    return if (kbLong >= 1024L) {
        val mb = bytesPerSec / (1024.0 * 1024.0)
        String.format(java.util.Locale.US, "%d KB/s (%.1f MB/s)", kbLong, mb)
    } else {
        formatSpeedKb(bytesPerSec)
    }
}
