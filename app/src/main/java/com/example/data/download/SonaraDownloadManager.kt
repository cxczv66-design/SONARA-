package com.example.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.SonaraPreferencesRepository
import com.example.data.local.DownloadEntity
import com.example.data.local.SonaraDatabase
import com.example.data.repository.MusicRepository
import com.example.model.AudioQualityOption
import com.example.model.DownloadStatus
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SonaraDownloadManager(
    context: Context,
    private val database: SonaraDatabase,
    private val musicRepository: MusicRepository,
    private val prefsRepo: SonaraPreferencesRepository
) {
    private val appContext = context.applicationContext
    private val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }

    suspend fun enqueueTrackDownload(
        track: TrackItem,
        quality: AudioQualityOption? = null
    ) = withContext(Dispatchers.IO) {
        if (track.sourceKind == TrackSourceKind.DEVICE_LOCAL) return@withContext

        musicRepository.registerKnownTracks(listOf(track))
        val targetQuality = quality ?: runCatching { prefsRepo.getCurrentAudioQuality() }
            .getOrDefault(AudioQualityOption.HIGH)

        val existing = database.downloadDao().getById(track.id)
        if (existing != null &&
            existing.status == DownloadStatus.COMPLETED.name &&
            !existing.localFilePath.isNullOrBlank() &&
            File(existing.localFilePath).exists()
        ) {
            return@withContext
        }

        val resolved = musicRepository.resolvePlayableAudio(
            trackId = track.id,
            fallbackTrack = track,
            quality = targetQuality,
            forceRefresh = false
        )
        val remoteUrl = resolved?.url?.takeIf { it.startsWith("http") }
            ?: track.streamUrl?.takeIf { it.startsWith("http") }
            ?: ""

        database.downloadDao().upsert(
            DownloadEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                albumTitle = track.albumTitle,
                durationSeconds = track.durationSeconds,
                durationLabel = track.durationLabel,
                artworkUrl = track.artworkUrl,
                remoteStreamUrl = remoteUrl,
                localFilePath = null,
                fileSizeMb = track.fileSizeMb,
                progress = 0f,
                status = DownloadStatus.QUEUED.name
            )
        )

        val input = Data.Builder()
            .putString(TrackDownloadWorker.KEY_TRACK_ID, track.id)
            .putString(TrackDownloadWorker.KEY_STREAM_URL, remoteUrl)
            .putString(TrackDownloadWorker.KEY_AUDIO_QUALITY, targetQuality.name)
            .putFloat(TrackDownloadWorker.KEY_ESTIMATED_MB, track.fileSizeMb)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<TrackDownloadWorker>()
            .setInputData(input)
            .setConstraints(constraints)
            .addTag("sonara_downloads")
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(track.id),
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    suspend fun enqueueCollectionDownload(
        tracks: List<TrackItem>,
        quality: AudioQualityOption? = null
    ) {
        val targetQuality = quality ?: runCatching { prefsRepo.getCurrentAudioQuality() }
            .getOrDefault(AudioQualityOption.HIGH)
        tracks.forEach { track ->
            enqueueTrackDownload(track, targetQuality)
        }
    }

    suspend fun deleteOrCancelDownload(trackId: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        val existing = database.downloadDao().getById(trackId)
        existing?.localFilePath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { File(path).delete() }
        }
        database.downloadDao().delete(trackId)
    }

    private fun uniqueWorkName(trackId: String): String = "sonara_dl_$trackId"
}
