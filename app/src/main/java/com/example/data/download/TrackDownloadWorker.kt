package com.example.data.download

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.SonaraCore
import com.example.model.AudioQualityOption
import com.example.model.DownloadStatus
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class TrackDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_TRACK_ID = "track_id"
        const val KEY_STREAM_URL = "stream_url"
        const val KEY_AUDIO_QUALITY = "audio_quality"
        const val KEY_ESTIMATED_MB = "estimated_mb"
    }

    override suspend fun doWork(): Result {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: return Result.failure()
        val initialStreamUrl = inputData.getString(KEY_STREAM_URL).orEmpty()
        val qualityName = inputData.getString(KEY_AUDIO_QUALITY) ?: AudioQualityOption.HIGH.name
        val quality = runCatching { AudioQualityOption.valueOf(qualityName) }
            .getOrDefault(AudioQualityOption.HIGH)
        val estimatedMb = inputData.getFloat(KEY_ESTIMATED_MB, 6.0f).coerceAtLeast(1.0f)

        val core = SonaraCore.getInstance(applicationContext)
        val dao = core.database.downloadDao()
        val musicRepo = core.musicRepository
        val downloadsDir = File(applicationContext.filesDir, "downloads").apply { mkdirs() }

        dao.updateProgress(trackId, 0.02f, DownloadStatus.DOWNLOADING.name)

        val client = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        var resolvedStream = musicRepo.resolvePlayableAudio(
            trackId = trackId,
            fallbackTrack = null,
            quality = quality,
            forceRefresh = initialStreamUrl.isBlank()
        )
        var activeUrl = resolvedStream?.url?.takeIf { it.startsWith("http") } ?: initialStreamUrl
        if (!activeUrl.startsWith("http")) {
            dao.updateProgress(trackId, 0f, DownloadStatus.FAILED.name)
            return Result.failure()
        }

        // Try downloading; on 403/410 expired URL, force-refresh once through InnerTube/Piped failover
        for (attempt in 0..1) {
            val mime = resolvedStream?.mimeType.orEmpty()
            val ext = when {
                mime.contains("webm", true) -> "webm"
                mime.contains("mpeg", true) -> "mp3"
                else -> "m4a"
            }
            val safeFileName = trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".$ext"
            val tempFile = File(downloadsDir, "$safeFileName.part")
            val finalFile = File(downloadsDir, safeFileName)

            try {
                val requestBuilder = Request.Builder().url(activeUrl)
                resolvedStream?.userAgent?.let { requestBuilder.header("User-Agent", it) }

                client.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w("TrackDownloadWorker", "HTTP ${response.code} for $trackId (attempt $attempt)")
                        if (attempt == 0) {
                            resolvedStream = musicRepo.resolvePlayableAudio(
                                trackId = trackId,
                                fallbackTrack = null,
                                quality = quality,
                                forceRefresh = true
                            )
                            val refreshedUrl = resolvedStream?.url?.takeIf { it.startsWith("http") }
                            if (refreshedUrl != null) {
                                activeUrl = refreshedUrl
                                return@use
                            }
                        }
                        dao.updateProgress(trackId, 0f, DownloadStatus.FAILED.name)
                        return Result.failure()
                    }

                    val body = response.body ?: run {
                        dao.updateProgress(trackId, 0f, DownloadStatus.FAILED.name)
                        return Result.failure()
                    }

                    val contentLength = body.contentLength()
                    val expectedBytes = if (contentLength > 0L) contentLength else (estimatedMb * 1024f * 1024f).toLong()

                    var downloadedBytes = 0L
                    var lastReportedPct = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                if (isStopped) {
                                    tempFile.delete()
                                    return Result.retry()
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val ratio = (downloadedBytes.toFloat() / expectedBytes.toFloat()).coerceIn(0.02f, 0.98f)
                                val pct = (ratio * 100).toInt()
                                if (pct >= lastReportedPct + 3) {
                                    lastReportedPct = pct
                                    dao.updateProgress(trackId, ratio, DownloadStatus.DOWNLOADING.name)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }

                    val actualSizeMb = (finalFile.length().toFloat() / (1024f * 1024f)).coerceAtLeast(0.1f)
                    dao.markCompleted(
                        trackId = trackId,
                        localPath = finalFile.absolutePath,
                        sizeMb = actualSizeMb,
                        status = DownloadStatus.COMPLETED.name
                    )
                    return Result.success()
                }
            } catch (e: Exception) {
                Log.e("TrackDownloadWorker", "Download failed for $trackId (attempt $attempt)", e)
                tempFile.delete()
                if (attempt == 1) {
                    dao.updateProgress(trackId, 0f, DownloadStatus.FAILED.name)
                    return if (runAttemptCount < 2) Result.retry() else Result.failure()
                }
                resolvedStream = musicRepo.resolvePlayableAudio(
                    trackId = trackId,
                    fallbackTrack = null,
                    quality = quality,
                    forceRefresh = true
                )
                activeUrl = resolvedStream?.url?.takeIf { it.startsWith("http") } ?: ""
                if (activeUrl.isBlank()) {
                    dao.updateProgress(trackId, 0f, DownloadStatus.FAILED.name)
                    return Result.failure()
                }
            }
        }

        dao.updateProgress(trackId, 0f, DownloadStatus.FAILED.name)
        return Result.failure()
    }
}
