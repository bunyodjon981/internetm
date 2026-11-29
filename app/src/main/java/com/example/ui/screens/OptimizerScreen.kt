package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DnsBenchmarkItem
import com.example.model.DnsLogEntry
import com.example.model.TargetAppEndpoint
import com.example.ui.BoosterUiState
import com.example.ui.theme.AmberBoost
import com.example.ui.theme.DeepSpaceBg
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSurge
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.vpn.BoosterEngineState

@Composable
fun OptimizerScreen(
    uiState: BoosterUiState,
    engineState: BoosterEngineState,
    onPreWarmApps: () -> Unit,
    onBenchmarkDns: () -> Unit,
    onBackToHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBackToHome)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "Ilovalar va DNS Tezlashtirish",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Telegram rasmlari, video va veb-sahifalar tezroq ochilishi uchun DNS keshini oldindan tayyorlang",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onPreWarmApps,
                    enabled = !uiState.isPreWarmingApps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("prewarm_apps_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSurge,
                        contentColor = DeepSpaceBg,
                    ),
                ) {
                    if (uiState.isPreWarmingApps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = DeepSpaceBg,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kesh tayyorlanmoqda…", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Icon(Icons.Rounded.Bolt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Telegram va ilovalarni tezlashtirish", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            items(uiState.targetApps, key = { it.id }) { target ->
                TargetAppCard(target = target)
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DNS Serverlar Pingi",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Eng tezkor server avtomatik poygada yutib chiqadi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onBenchmarkDns,
                        enabled = !uiState.isBenchmarkingDns,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                        modifier = Modifier.testTag("benchmark_dns_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ping")
                    }
                }
            }

            items(uiState.dnsBenchmarks, key = { it.ip }) { dns ->
                DnsBenchmarkCard(dns = dns)
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Jonli DNS So‘rovlar Jurnali (${engineState.recentLogs.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "VPN yoqilganda har bir domen so‘rovi shu yerda ko‘rinadi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (engineState.recentLogs.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = SlateSurface,
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Hozircha DNS so‘rovlari yo‘q. Yuqoridagi tugmani bosing yoki Asosiy oynadan tezlashtirishni yoqing.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(engineState.recentLogs, key = { it.id }) { log ->
                    DnsLogRow(log = log)
                }
            }
        }
    }
}

@Composable
private fun TargetAppCard(target: TargetAppEndpoint) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (target.isWarmed) EmeraldSurge.copy(alpha = 0.5f) else SlateBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateSurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (target.id == "telegram") Icons.Rounded.Send else Icons.Rounded.Public,
                    contentDescription = null,
                    tint = if (target.isWarmed) EmeraldSurge else ElectricCyan,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = target.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = target.category,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (target.isWarmed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Tezlashtirilgan",
                            tint = EmeraldSurge,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tayyor",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSurge,
                        )
                    }
                }
                Text(
                    text = target.lastPingMs?.let { "$it ms" } ?: "Tekshirilmagan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DnsBenchmarkCard(dns: DnsBenchmarkItem) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = dns.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = dns.ip,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (dns.isChecking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = ElectricCyan,
                    strokeWidth = 2.dp,
                )
            } else {
                val ms = dns.latencyMs
                val color = when {
                    ms == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    ms < 60 -> EmeraldSurge
                    ms < 140 -> AmberBoost
                    else -> Color(0xFFFF7043)
                }
                Text(
                    text = ms?.let { "$it ms" } ?: "—",
                    style = MaterialTheme.typography.titleMedium,
                    color = color,
                )
            }
        }
    }
}

@Composable
private fun DnsLogRow(log: DnsLogEntry) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SlateSurfaceElevated,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.FlashOn,
                contentDescription = null,
                tint = if (log.fromCache) EmeraldSurge else ElectricCyan,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.domain,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = log.resolver,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = (if (log.fromCache) EmeraldSurge else ElectricCyan).copy(alpha = 0.14f),
            ) {
                Text(
                    text = "${log.latencyMs} ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (log.fromCache) EmeraldSurge else ElectricCyan,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}
