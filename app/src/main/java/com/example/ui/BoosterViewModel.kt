package com.example.ui

import android.app.Application
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserPreferencesRepository
import com.example.model.BoostPhase
import com.example.model.BoostTier
import com.example.model.DnsBenchmarkItem
import com.example.model.DownloadTaskState
import com.example.model.LiveTrafficSpeed
import com.example.model.NetworkInfoState
import com.example.model.SpeedTestResult
import com.example.model.TargetAppEndpoint
import com.example.network.NetworkTelemetryRepository
import com.example.network.TurboDownloader
import com.example.vpn.BoosterEngineState
import com.example.vpn.BoosterStatsRepository
import com.example.vpn.BoosterVpnService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    HOME,
    OPTIMIZER,
    DOWNLOADER,
}

data class BoosterUiState(
    val currentTab: AppTab = AppTab.HOME,
    val selectedTier: BoostTier = BoostTier.FIVE_X,
    val pendingTierToStart: BoostTier = BoostTier.FIVE_X,
    val showTierSelector: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isVpnPrepared: Boolean = false,
    val telegramPingMs: Long? = null,
    val cloudPingMs: Long? = null,
    val speedTest: SpeedTestResult = SpeedTestResult(),
    val isPreWarmingApps: Boolean = false,
    val isBenchmarkingDns: Boolean = false,
    val targetApps: List<TargetAppEndpoint> = defaultTargetApps(),
    val dnsBenchmarks: List<DnsBenchmarkItem> = defaultDnsBenchmarks(),
)

private fun defaultTargetApps(): List<TargetAppEndpoint> = listOf(
    TargetAppEndpoint(
        id = "telegram",
        name = "Telegram Media va Chat",
        category = "Rasm, video va xabarlar",
        hosts = listOf("telegram.org", "t.me", "api.telegram.org", "cdn1.telegram-cdn.org", "cdn4.telegram-cdn.org"),
        tcpPingHost = "149.154.167.99",
    ),
    TargetAppEndpoint(
        id = "youtube",
        name = "YouTube Video",
        category = "HD video oqimi",
        hosts = listOf("youtube.com", "googlevideo.com", "ytimg.com"),
        tcpPingHost = "youtube.com",
    ),
    TargetAppEndpoint(
        id = "instagram",
        name = "Instagram va Media",
        category = "Rasmlar va Reels",
        hosts = listOf("instagram.com", "i.instagram.com", "scontent.cdninstagram.com"),
        tcpPingHost = "instagram.com",
    ),
    TargetAppEndpoint(
        id = "browser",
        name = "Veb Brauzer va Google",
        category = "Qidiruv va yuklab olish",
        hosts = listOf("google.com", "cloudflare.com", "wikimedia.org"),
        tcpPingHost = "1.1.1.1",
    ),
)

private fun defaultDnsBenchmarks(): List<DnsBenchmarkItem> = listOf(
    DnsBenchmarkItem(name = "Cloudflare DNS", ip = "1.1.1.1", latencyMs = null),
    DnsBenchmarkItem(name = "Cloudflare Secondary", ip = "1.0.0.1", latencyMs = null),
    DnsBenchmarkItem(name = "Google Public DNS", ip = "8.8.8.8", latencyMs = null),
    DnsBenchmarkItem(name = "Quad9 Secure DNS", ip = "9.9.9.9", latencyMs = null),
)

class BoosterViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application)
    private val telemetryRepo = NetworkTelemetryRepository(application)
    private val downloader = TurboDownloader(application)

    private val _uiState = MutableStateFlow(BoosterUiState())
    val uiState: StateFlow<BoosterUiState> = _uiState.asStateFlow()

    val engineState: StateFlow<BoosterEngineState> = BoosterStatsRepository.state

    val networkState: StateFlow<NetworkInfoState> = telemetryRepo.observeNetworkState()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = telemetryRepo.readCurrentNetworkState(),
        )

    val liveSpeed: StateFlow<LiveTrafficSpeed> = telemetryRepo.observeLiveTrafficSpeed()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LiveTrafficSpeed(),
        )

    val downloads: StateFlow<List<DownloadTaskState>> = downloader.downloads

    init {
        viewModelScope.launch {
            prefsRepo.selectedTierFlow.collect { savedTier ->
                _uiState.update {
                    it.copy(
                        selectedTier = savedTier,
                        pendingTierToStart = savedTier,
                    )
                }
            }
        }
        refreshPermissionStatus()
        refreshQuickPings()
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun openTierSelector() {
        _uiState.update {
            it.copy(
                showTierSelector = true,
                pendingTierToStart = it.selectedTier,
            )
        }
    }

    fun closeTierSelector() {
        _uiState.update { it.copy(showTierSelector = false) }
    }

    fun selectPendingTier(tier: BoostTier) {
        _uiState.update { it.copy(pendingTierToStart = tier) }
    }

    fun updateNotificationPermission(granted: Boolean) {
        _uiState.update { it.copy(hasNotificationPermission = granted) }
    }

    fun refreshPermissionStatus() {
        val prepared = VpnService.prepare(getApplication()) == null
        _uiState.update { it.copy(isVpnPrepared = prepared) }
    }

    fun activateBoost(tier: BoostTier) {
        viewModelScope.launch {
            prefsRepo.saveSelectedTier(tier)
            telemetryRepo.clearConnectionPools()
            _uiState.update {
                it.copy(
                    selectedTier = tier,
                    pendingTierToStart = tier,
                    showTierSelector = false,
                )
            }
            BoosterVpnService.startService(getApplication(), tier)
            refreshPermissionStatus()
            kotlinx.coroutines.delay(1400L)
            refreshQuickPings()
            preWarmAllApps()
        }
    }

    fun deactivateBoost() {
        BoosterVpnService.stopService(getApplication())
        viewModelScope.launch {
            kotlinx.coroutines.delay(400L)
            refreshQuickPings()
        }
    }

    fun refreshQuickPings() {
        viewModelScope.launch {
            val tgPing = telemetryRepo.measureTcpPingMs("149.154.167.99", 443)
            val cloudPing = telemetryRepo.measureTcpPingMs("1.1.1.1", 443)
            _uiState.update {
                it.copy(
                    telegramPingMs = tgPing,
                    cloudPingMs = cloudPing,
                )
            }
        }
    }

    fun runSpeedTest() {
        if (_uiState.value.speedTest.isRunning) return
        _uiState.update {
            it.copy(speedTest = it.speedTest.copy(isRunning = true, error = null))
        }
        viewModelScope.launch {
            val result = telemetryRepo.runRealSpeedTest()
            _uiState.update {
                it.copy(
                    speedTest = result,
                    cloudPingMs = result.pingMs ?: it.cloudPingMs,
                )
            }
        }
    }

    fun preWarmAllApps() {
        if (_uiState.value.isPreWarmingApps) return
        _uiState.update { it.copy(isPreWarmingApps = true) }
        viewModelScope.launch {
            val isActive = engineState.value.phase == BoostPhase.ACTIVE
            val updated = telemetryRepo.preWarmAppEndpoints(
                targets = _uiState.value.targetApps,
                isBoosterActive = isActive,
                tier = _uiState.value.selectedTier,
            )
            val tgUpdated = updated.firstOrNull { it.id == "telegram" }?.lastPingMs
            _uiState.update {
                it.copy(
                    targetApps = updated,
                    isPreWarmingApps = false,
                    telegramPingMs = tgUpdated ?: it.telegramPingMs,
                )
            }
        }
    }

    fun benchmarkDnsServers() {
        if (_uiState.value.isBenchmarkingDns) return
        _uiState.update {
            it.copy(
                isBenchmarkingDns = true,
                dnsBenchmarks = it.dnsBenchmarks.map { item -> item.copy(isChecking = true) },
            )
        }
        viewModelScope.launch {
            val measured = telemetryRepo.benchmarkDnsServers(_uiState.value.dnsBenchmarks)
            _uiState.update {
                it.copy(
                    dnsBenchmarks = measured.sortedBy { d -> d.latencyMs ?: Long.MAX_VALUE },
                    isBenchmarkingDns = false,
                )
            }
        }
    }

    fun startTurboDownload(url: String) {
        val activeTier = if (engineState.value.phase == BoostPhase.ACTIVE) {
            engineState.value.activeTier
        } else {
            _uiState.value.selectedTier
        }
        downloader.startDownload(viewModelScope, url, activeTier)
    }

    fun cancelDownload(taskId: String) {
        downloader.cancelDownload(taskId)
    }
}
