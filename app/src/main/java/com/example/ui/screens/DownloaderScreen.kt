package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BoostPhase
import com.example.model.DownloadStatus
import com.example.model.DownloadTaskState
import com.example.ui.BoosterUiState
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSpaceBg
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSurge
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.vpn.BoosterEngineState
import java.util.Locale

private data class SampleDownloadItem(
    val label: String,
    val url: String,
)

private val SAMPLE_DOWNLOADS = listOf(
    SampleDownloadItem("5 MB Test Fayl", "https://speed.cloudflare.com/__down?bytes=5000000"),
    SampleDownloadItem("10 MB Test Fayl", "https://speed.cloudflare.com/__down?bytes=10000000"),
    SampleDownloadItem("HD Rasm Namuna", "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloaderScreen(
    uiState: BoosterUiState,
    engineState: BoosterEngineState,
    downloads: List<DownloadTaskState>,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onBackToHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBackToHome)

    var urlInput by remember { mutableStateOf("") }
    val activeTier = if (engineState.phase == BoostPhase.ACTIVE) {
        engineState.activeTier
    } else {
        uiState.selectedTier
    }
    val accent = tierAccentColor(activeTier)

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
                    text = "Tezkor Yuklovchi",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Faol kuch: ${activeTier.title} (${activeTier.downloadThreads} ta parallel oqimda yuklash)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                )
                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Yuklab olish havolasi (https://…)") },
                            placeholder = { Text("https://example.com/file.zip") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_url_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = SlateBorder,
                                focusedLabelColor = ElectricCyan,
                            ),
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Tez sinab ko‘rish uchun:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SAMPLE_DOWNLOADS.forEach { sample ->
                                AssistChip(
                                    onClick = { urlInput = sample.url },
                                    label = { Text(sample.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = SlateSurfaceElevated,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                if (urlInput.isNotBlank()) {
                                    onStartDownload(urlInput)
                                }
                            },
                            enabled = urlInput.trim().startsWith("http"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_turbo_download_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = DeepSpaceBg,
                            ),
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${activeTier.downloadThreads}x Oqimda Yuklash",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }

            if (downloads.isEmpty()) {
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
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(30.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Hozircha yuklangan fayllar yo‘q. Istalgan fayl havolasini kiriting yoki sinov faylini tanlang.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(downloads, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onCancel = { onCancelDownload(task.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskState,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface,
        border = BorderStroke(
            1.dp,
            when (task.status) {
                DownloadStatus.COMPLETED -> EmeraldSurge.copy(alpha = 0.5f)
                DownloadStatus.FAILED -> CoralError.copy(alpha = 0.5f)
                else -> SlateBorder
            },
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${task.activeThreads} oqim • ${formatBytes(task.downloadedBytes)} / ${
                            if (task.totalBytes > 0) formatBytes(task.totalBytes) else "…"
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PREPARING) {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Rounded.Cancel,
                            contentDescription = "Bekor qilish",
                            tint = CoralError,
                        )
                    }
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PREPARING) {
                Spacer(modifier = Modifier.height(10.dp))
                if (task.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = ElectricCyan,
                        trackColor = SlateSurfaceElevated,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = ElectricCyan,
                        trackColor = SlateSurfaceElevated,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tezlik: ${formatSpeed(task.speedBytesPerSec)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                )
            }

            if (task.status == DownloadStatus.COMPLETED) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = task.savedLocationLabel ?: "Yuklandi",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSurge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (task.openUriString != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(task.openUriString), task.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EmeraldSurge.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldSurge),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ochish")
                        }
                    }
                }
            }

            if (task.status == DownloadStatus.FAILED && task.errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoralError,
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}

private fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB/s", kb)
    return String.format(Locale.US, "%.2f MB/s", kb / 1024.0)
}
