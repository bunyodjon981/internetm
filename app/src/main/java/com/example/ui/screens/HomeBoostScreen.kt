package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BoostPhase
import com.example.model.BoostTier
import com.example.model.LiveTrafficSpeed
import com.example.model.NetworkInfoState
import com.example.model.formatSpeedKb
import com.example.model.formatSpeedKbWithMb
import com.example.ui.BoosterUiState
import com.example.ui.theme.AmberBoost
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSpaceBg
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSurge
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.vpn.BoosterEngineState
import java.util.Locale

@Composable
fun HomeBoostScreen(
    uiState: BoosterUiState,
    engineState: BoosterEngineState,
    networkState: NetworkInfoState,
    liveSpeed: LiveTrafficSpeed,
    onOpenTierSelector: () -> Unit,
    onDeactivateBoost: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRunSpeedTest: () -> Unit,
    onRefreshPings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTier = if (engineState.phase == BoostPhase.ACTIVE || engineState.phase == BoostPhase.RECONNECTING) {
        engineState.activeTier
    } else {
        uiState.selectedTier
    }

    val statusColor = when (engineState.phase) {
        BoostPhase.ACTIVE -> EmeraldSurge
        BoostPhase.RECONNECTING -> AmberBoost
        BoostPhase.ERROR -> CoralError
        BoostPhase.IDLE -> ElectricCyan
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DeepSpaceBg,
                        Color(0xFF0A1120),
                        DeepSpaceBg,
                    ),
                ),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Connection & VPN Pill Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConnectionStatusPill(networkState = networkState)

                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (engineState.phase) {
                                BoostPhase.ACTIVE -> "${activeTier.badge} FAOL"
                                BoostPhase.RECONNECTING -> "ULANMOQDA"
                                BoostPhase.ERROR -> "XATO"
                                BoostPhase.IDLE -> "TAYYOR"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                        )
                    }
                }
            }

            // Notification Permission Prompt Banner (if not granted)
            AnimatedVisibility(visible = !uiState.hasNotificationPermission) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = AmberBoost.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AmberBoost.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = AmberBoost,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Bildirishnoma ruxsati kerak",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Tepada «Internet oshirildi» xabarini ko‘rsatish uchun ruxsat bering.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onRequestNotificationPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberBoost,
                                    contentColor = DeepSpaceBg,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("grant_notification_button"),
                            ) {
                                Text("Ruxsat", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Hero Orbital Boost Reactor
            OrbitalBoostReactor(
                phase = engineState.phase,
                tier = activeTier,
                liveDownloadBps = liveSpeed.downloadBytesPerSec,
                onClick = {
                    if (engineState.phase != BoostPhase.RECONNECTING) {
                        onOpenTierSelector()
                    }
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Status Headline
            Text(
                text = when (engineState.phase) {
                    BoostPhase.IDLE -> "Internetni tezlashtirishga tayyor"
                    BoostPhase.RECONNECTING -> "Tarmoq qayta ulanmoqda…"
                    BoostPhase.ACTIVE -> "Internet oshirildi • ${activeTier.title}"
                    BoostPhase.ERROR -> engineState.errorMessage ?: "Ulanishda xatolik"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = when (engineState.phase) {
                    BoostPhase.IDLE -> "2, 5 yoki 10 baravar rejimni tanlab ulanishni kuchaytiring"
                    BoostPhase.RECONNECTING -> "Tezkor DNS kanali sozlanmoqda va ulanish yangilanmoqda"
                    BoostPhase.ACTIVE -> "${activeTier.dnsServers.joinToString(" • ")} • ${activeTier.downloadThreads}x yuklash oqimi faol"
                    BoostPhase.ERROR -> "Qayta urinish uchun «Internetni oshirish» tugmasini bosing"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Primary Action Buttons
            if (engineState.phase == BoostPhase.ACTIVE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onDeactivateBoost,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("deactivate_boost_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, CoralError.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("O‘chirish", style = MaterialTheme.typography.titleMedium)
                    }

                    Button(
                        onClick = onOpenTierSelector,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(54.dp)
                            .testTag("boost_internet_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tierAccentColor(activeTier),
                            contentColor = DeepSpaceBg,
                        ),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Rejim (${activeTier.badge})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onOpenTierSelector,
                    enabled = engineState.phase != BoostPhase.RECONNECTING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("boost_internet_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = DeepSpaceBg,
                    ),
                ) {
                    if (engineState.phase == BoostPhase.RECONNECTING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = DeepSpaceBg,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Ulanmoqda…", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Internetni oshirish",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Live KB/s Real-Time Speed Card
            LiveTrafficSpeedCard(
                liveSpeed = liveSpeed,
                isBoostActive = engineState.phase == BoostPhase.ACTIVE,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 2x2 Real-time Telemetry Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TelemetryMetricCard(
                    icon = Icons.Rounded.NetworkCheck,
                    label = "Cloudflare Ping",
                    value = uiState.cloudPingMs?.let { "$it ms" } ?: "—",
                    accent = ElectricCyan,
                    onClick = onRefreshPings,
                    modifier = Modifier.weight(1f),
                )
                TelemetryMetricCard(
                    icon = Icons.Rounded.Send,
                    label = "Telegram CDN",
                    value = uiState.telegramPingMs?.let { "$it ms" } ?: "—",
                    accent = EmeraldSurge,
                    onClick = onRefreshPings,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TelemetryMetricCard(
                    icon = Icons.Rounded.Memory,
                    label = "DNS Kesh / So‘rov",
                    value = "${engineState.cacheHits} / ${engineState.totalQueries}",
                    accent = AmberBoost,
                    onClick = null,
                    modifier = Modifier.weight(1f),
                )
                TelemetryMetricCard(
                    icon = Icons.Rounded.Speed,
                    label = "Yuklash Oqimi",
                    value = "${activeTier.downloadThreads}x parallel",
                    accent = tierAccentColor(activeTier),
                    onClick = onOpenTierSelector,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real Speed Test Card
            SpeedTestCard(
                uiState = uiState,
                onRunSpeedTest = onRunSpeedTest,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConnectionStatusPill(networkState: NetworkInfoState) {
    val icon = if (networkState.transportLabel.contains("Wi-Fi")) {
        Icons.Rounded.Wifi
    } else {
        Icons.Rounded.CellTower
    }
    val tint = if (networkState.isConnected) ElectricCyan else CoralError

    Surface(
        shape = RoundedCornerShape(50),
        color = SlateSurfaceElevated,
        border = BorderStroke(1.dp, SlateBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = networkState.transportLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OrbitalBoostReactor(
    phase: BoostPhase,
    tier: BoostTier,
    liveDownloadBps: Long,
    onClick: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "reactor_spin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    BoostPhase.RECONNECTING -> 900
                    BoostPhase.ACTIVE -> if (tier == BoostTier.TEN_X) 1800 else 3000
                    else -> 8000
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rotation",
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val ringColors = when (phase) {
        BoostPhase.ACTIVE -> tierGradientColors(tier)
        BoostPhase.RECONNECTING -> listOf(AmberBoost, ElectricCyan)
        BoostPhase.ERROR -> listOf(CoralError, AmberBoost)
        BoostPhase.IDLE -> listOf(ElectricCyan, Color(0xFF3B82F6))
    }
    val coreAccent = ringColors.first()

    Box(
        modifier = Modifier
            .size(216.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreAccent.copy(alpha = if (phase == BoostPhase.ACTIVE) 0.28f * pulse else 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = diameter * 0.5f,
                ),
                radius = diameter * 0.5f,
                center = center,
            )

            // Static track ring
            drawCircle(
                color = SlateBorder,
                radius = diameter * 0.42f,
                center = center,
                style = Stroke(width = 3.dp.toPx()),
            )

            // Rotating telemetry arc
            rotate(degrees = rotation, pivot = center) {
                val arcSize = Size(diameter * 0.84f, diameter * 0.84f)
                val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            ringColors.last().copy(alpha = 0.6f),
                            ringColors.first(),
                        ),
                    ),
                    startAngle = 0f,
                    sweepAngle = 220f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Inner dashed/accent ring
            rotate(degrees = -rotation * 0.6f, pivot = center) {
                val innerSize = Size(diameter * 0.68f, diameter * 0.68f)
                val topLeft = Offset((size.width - innerSize.width) / 2f, (size.height - innerSize.height) / 2f)
                drawArc(
                    color = ringColors.last().copy(alpha = 0.45f),
                    startAngle = 30f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = innerSize,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = ringColors.first().copy(alpha = 0.45f),
                    startAngle = 210f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = innerSize,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        Column(
            modifier = Modifier
                .size(138.dp)
                .clip(CircleShape)
                .background(SlateSurface)
                .border(1.5.dp, coreAccent.copy(alpha = 0.5f), CircleShape),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (phase == BoostPhase.ACTIVE) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Faol",
                    tint = EmeraldSurge,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tier.badge,
                    style = MaterialTheme.typography.headlineMedium,
                    color = coreAccent,
                )
                Text(
                    text = "↓ ${formatSpeedKb(liveDownloadBps)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldSurge,
                    maxLines = 1,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Tezlashtirish",
                    tint = coreAccent,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (phase == BoostPhase.RECONNECTING) "…" else tier.badge,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (phase == BoostPhase.RECONNECTING) "ULANMOQDA" else formatSpeedKb(liveDownloadBps),
                    style = MaterialTheme.typography.labelSmall,
                    color = coreAccent,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LiveTrafficSpeedCard(
    liveSpeed: LiveTrafficSpeed,
    isBoostActive: Boolean,
) {
    val accent = if (isBoostActive) EmeraldSurge else ElectricCyan
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_speed_card"),
        shape = RoundedCornerShape(18.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Jonli internet tezligi (KB/s)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = if (isBoostActive) "Kuchaytirilgan" else "Jonli",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateSurfaceElevated)
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                SpeedStatMini(
                    label = "Yuklash ↓",
                    value = formatSpeedKbWithMb(liveSpeed.downloadBytesPerSec),
                    color = accent,
                )
                SpeedStatMini(
                    label = "Yuborish ↑",
                    value = formatSpeedKb(liveSpeed.uploadBytesPerSec),
                    color = ElectricCyan,
                )
                SpeedStatMini(
                    label = "Maksimal",
                    value = formatSpeedKb(liveSpeed.peakDownloadBytesPerSec),
                    color = AmberBoost,
                )
            }
        }
    }
}

@Composable
private fun TelemetryMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SpeedTestCard(
    uiState: BoosterUiState,
    onRunSpeedTest: () -> Unit,
) {
    val speed = uiState.speedTest
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Haqiqiy tezlik testi",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Ping, DNS javobi va yuklab olish tezligi",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Button(
                    onClick = onRunSpeedTest,
                    enabled = !speed.isRunning,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SlateSurfaceElevated,
                        contentColor = ElectricCyan,
                    ),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("speed_test_button"),
                ) {
                    if (speed.isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ElectricCyan,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("O‘lchanmoqda", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tekshirish", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (speed.downloadMbps != null || speed.pingMs != null || speed.error != null) {
                Spacer(modifier = Modifier.height(14.dp))
                if (speed.error != null) {
                    Text(
                        text = speed.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralError,
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SlateSurfaceElevated)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                    ) {
                        SpeedStatMini(
                            label = "Yuklab olish",
                            value = speed.downloadMbps?.let { mbps ->
                                val kbSec = (mbps * 125.0).toLong()
                                String.format(Locale.US, "%d KB/s (%.1f Mbps)", kbSec, mbps)
                            } ?: "—",
                            color = EmeraldSurge,
                        )
                        SpeedStatMini(
                            label = "Ping",
                            value = speed.pingMs?.let { "$it ms" } ?: "—",
                            color = ElectricCyan,
                        )
                        SpeedStatMini(
                            label = "Telegram DNS",
                            value = speed.dnsSpeedMs?.let { "$it ms" } ?: "—",
                            color = AmberBoost,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedStatMini(
    label: String,
    value: String,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
