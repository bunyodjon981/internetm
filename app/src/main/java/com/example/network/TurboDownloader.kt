package com.example.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.BoostTier
import com.example.model.DownloadStatus
import com.example.model.DownloadTaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class TurboDownloader(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _downloads = MutableStateFlow<List<DownloadTaskState>>(emptyList())
    val downloads: StateFlow<List<DownloadTaskState>> = _downloads.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    fun startDownload(
        scope: CoroutineScope,
        rawUrl: String,
        tier: BoostTier,
    ) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return

        val taskId = "dl_${System.currentTimeMillis()}"
        val fileName = deriveFileName(url)
        val initial = DownloadTaskState(
            id = taskId,
            url = url,
            fileName = fileName,
            activeThreads = tier.downloadThreads,
            status = DownloadStatus.PREPARING,
        )
        _downloads.update { listOf(initial) + it }

        val job = scope.launch(Dispatchers.IO) {
            executeMultiThreadDownload(taskId, url, fileName, tier)
        }
        activeJobs[taskId] = job
    }

    fun cancelDownload(taskId: String) {
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        _downloads.update { list -> list.filterNot { it.id == taskId && it.status != DownloadStatus.COMPLETED } }
    }

    private suspend fun executeMultiThreadDownload(
        taskId: String,
        url: String,
        fileName: String,
        tier: BoostTier,
    ) {
        val tempFile = File(context.cacheDir, "${taskId}_$fileName")
        try {
            val probe = probeRemoteFile(url)
            val totalBytes = probe.contentLength
            val supportsRange = probe.acceptRanges && totalBytes > 256 * 1024L
            val threads = if (supportsRange) tier.downloadThreads else 1

            updateTask(taskId) {
                it.copy(
                    totalBytes = totalBytes,
                    activeThreads = threads,
                    status = DownloadStatus.DOWNLOADING,
                    mimeType = probe.mimeType,
                )
            }

            val bytesCounter = AtomicLong(0L)
            val monitorJob = coroutineScope {
                val speedTracker = launch {
                    var prevBytes = 0L
                    var prevTime = System.currentTimeMillis()
                    while (true) {
                        kotlinx.coroutines.delay(500L)
                        val now = System.currentTimeMillis()
                        val cur = bytesCounter.get()
                        val dtMs = (now - prevTime).coerceAtLeast(1L)
                        val speed = ((cur - prevBytes) * 1000L) / dtMs
                        prevBytes = cur
                        prevTime = now
                        updateTask(taskId) { task ->
                            task.copy(
                                downloadedBytes = cur,
                                speedBytesPerSec = speed.coerceAtLeast(0L),
                            )
                        }
                    }
                }

                try {
                    if (supportsRange && threads > 1) {
                        RandomAccessFile(tempFile, "rw").use { raf ->
                            raf.setLength(totalBytes)
                        }
                        val chunkSize = totalBytes / threads
                        (0 until threads).map { index ->
                            val start = index * chunkSize
                            val end = if (index == threads - 1) totalBytes - 1 else (start + chunkSize - 1)
                            async(Dispatchers.IO) {
                                downloadChunk(url, tempFile, start, end, bytesCounter)
                            }
                        }.awaitAll()
                    } else {
                        downloadSingleStream(url, tempFile, bytesCounter)
                    }
                } finally {
                    speedTracker.cancel()
                }
            }

            val finalBytes = tempFile.length()
            val saved = saveToPublicDownloads(tempFile, fileName, probe.mimeType)
            tempFile.delete()

            updateTask(taskId) {
                it.copy(
                    totalBytes = if (it.totalBytes > 0) it.totalBytes else finalBytes,
                    downloadedBytes = finalBytes,
                    speedBytesPerSec = 0L,
                    status = DownloadStatus.COMPLETED,
                    savedLocationLabel = saved.first,
                    openUriString = saved.second?.toString(),
                )
            }
        } catch (e: Exception) {
            tempFile.delete()
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = e.localizedMessage ?: "Yuklab olishda xatolik yuz berdi",
                )
            }
        } finally {
            activeJobs.remove(taskId)
        }
    }

    private data class ProbeResult(
        val contentLength: Long,
        val acceptRanges: Boolean,
        val mimeType: String,
    )

    private fun probeRemoteFile(url: String): ProbeResult {
        val headReq = Request.Builder().url(url).head().build()
        return try {
            client.newCall(headReq).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()
                    ?: "application/octet-stream"
                ProbeResult(len, acceptRanges, mime)
            }
        } catch (_: Exception) {
            ProbeResult(-1L, false, "application/octet-stream")
        }
    }

    private fun downloadChunk(
        url: String,
        targetFile: File,
        startByte: Long,
        endByte: Long,
        counter: AtomicLong,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("Range", "bytes=$startByte-$endByte")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val stream = response.body?.byteStream() ?: throw IllegalStateException("Bo‘sh javob")
            val buffer = ByteArray(32 * 1024)
            RandomAccessFile(targetFile, "rw").use { raf ->
                raf.seek(startByte)
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    raf.write(buffer, 0, read)
                    counter.addAndGet(read.toLong())
                }
            }
        }
    }

    private fun downloadSingleStream(
        url: String,
        targetFile: File,
        counter: AtomicLong,
    ) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val stream = response.body?.byteStream() ?: throw IllegalStateException("Bo‘sh javob")
            val buffer = ByteArray(32 * 1024)
            targetFile.outputStream().use { out ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    counter.addAndGet(read.toLong())
                }
            }
        }
    }

    private fun saveToPublicDownloads(
        sourceFile: File,
        fileName: String,
        mimeType: String,
    ): Pair<String, Uri?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return "Downloads/$fileName" to uri
            }
        }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        if (!dir.exists()) dir.mkdirs()
        val dest = File(dir, fileName)
        sourceFile.copyTo(dest, overwrite = true)
        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        } catch (_: Exception) {
            null
        }
        return "Ilova yuklamalari/$fileName" to uri
    }

    private fun deriveFileName(url: String): String {
        val pathPart = url.substringBefore('?').substringAfterLast('/')
        if (pathPart.isNotBlank() && pathPart.contains('.')) {
            return pathPart.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        }
        return "teznet_file_${System.currentTimeMillis() % 10000}.bin"
    }

    private inline fun updateTask(id: String, transform: (DownloadTaskState) -> DownloadTaskState) {
        _downloads.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }
}
