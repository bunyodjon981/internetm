package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.BoostTier
import com.example.ui.AppTab
import com.example.ui.BoosterViewModel
import com.example.ui.screens.BoostModeSheet
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.HomeBoostScreen
import com.example.ui.screens.OptimizerScreen
import com.example.ui.theme.DeepSpaceBg
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TezNetTheme
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TezNetTheme {
                TezNetApp()
            }
        }
    }
}

@Composable
fun TezNetApp(
    viewModel: BoosterViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val networkState by viewModel.networkState.collectAsStateWithLifecycle()
    val liveSpeed by viewModel.liveSpeed.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()

    var pendingVpnTier by remember { mutableStateOf<BoostTier?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.updateNotificationPermission(granted)
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val targetTier = pendingVpnTier
        pendingVpnTier = null
        if (result.resultCode == Activity.RESULT_OK && targetTier != null) {
            viewModel.activateBoost(targetTier)
        } else if (result.resultCode != Activity.RESULT_OK) {
            scope.launch {
                snackbarHostState.showSnackbar("Tezlashtirish uchun VPN ulanish ruxsati zarur.")
            }
        }
        viewModel.refreshPermissionStatus()
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            viewModel.updateNotificationPermission(granted)
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.updateNotificationPermission(true)
        }
    }

    fun triggerBoostWithConsent(tier: BoostTier) {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent == null) {
            viewModel.activateBoost(tier)
        } else {
            pendingVpnTier = tier
            vpnConsentLauncher.launch(prepareIntent)
        }
    }

    LaunchedEffect(Unit) {
        requestNotificationPermissionIfNeeded()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = DeepSpaceBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SlateSurface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tabTitle(tab),
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabTitle(tab),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = SlateSurfaceElevated,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SlateSurface,
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tabTitle(tab),
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabTitle(tab),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = SlateSurfaceElevated,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (uiState.currentTab) {
                        AppTab.HOME -> HomeBoostScreen(
                            uiState = uiState,
                            engineState = engineState,
                            networkState = networkState,
                            liveSpeed = liveSpeed,
                            onOpenTierSelector = viewModel::openTierSelector,
                            onDeactivateBoost = viewModel::deactivateBoost,
                            onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                            onRunSpeedTest = viewModel::runSpeedTest,
                            onRefreshPings = viewModel::refreshQuickPings,
                        )

                        AppTab.OPTIMIZER -> OptimizerScreen(
                            uiState = uiState,
                            engineState = engineState,
                            onPreWarmApps = viewModel::preWarmAllApps,
                            onBenchmarkDns = viewModel::benchmarkDnsServers,
                            onBackToHome = { viewModel.selectTab(AppTab.HOME) },
                        )

                        AppTab.DOWNLOADER -> DownloaderScreen(
                            uiState = uiState,
                            engineState = engineState,
                            downloads = downloads,
                            onStartDownload = viewModel::startTurboDownload,
                            onCancelDownload = viewModel::cancelDownload,
                            onBackToHome = { viewModel.selectTab(AppTab.HOME) },
                        )
                    }
                }
            }
        }
    }

    if (uiState.showTierSelector) {
        BoostModeSheet(
            selectedTier = uiState.pendingTierToStart,
            onSelectTier = viewModel::selectPendingTier,
            onActivate = { chosenTier ->
                triggerBoostWithConsent(chosenTier)
            },
            onDismiss = viewModel::closeTierSelector,
        )
    }
}

private fun tabTitle(tab: AppTab): String = when (tab) {
    AppTab.HOME -> "Asosiy"
    AppTab.OPTIMIZER -> "Tezlashtirish"
    AppTab.DOWNLOADER -> "Yuklovchi"
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.HOME -> if (selected) Icons.Rounded.Bolt else Icons.Outlined.Bolt
    AppTab.OPTIMIZER -> if (selected) Icons.Rounded.Speed else Icons.Outlined.Speed
    AppTab.DOWNLOADER -> if (selected) Icons.Rounded.CloudDownload else Icons.Outlined.CloudDownload
}
