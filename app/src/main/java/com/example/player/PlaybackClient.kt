package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.model.RepeatMode
import com.example.model.TrackItem
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class Media3PlaybackSnapshot(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentMediaId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queueMediaIds: List<String> = emptyList(),
    val playbackError: String? = null
)

class PlaybackClient(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var pendingServiceRecoveryMediaId: String? = null

    private val _snapshot = MutableStateFlow(Media3PlaybackSnapshot())
    val snapshot: StateFlow<Media3PlaybackSnapshot> = _snapshot.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                pendingServiceRecoveryMediaId = null
            }
            syncFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                pendingServiceRecoveryMediaId = null
            }
            syncFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            pendingServiceRecoveryMediaId = null
            syncFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromController()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            syncFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentId = controller?.currentMediaItem?.mediaId
            val isRecoverableHttp =
                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED

            // Let SonaraPlaybackService complete one transparent failover retry before surfacing error
            if (isRecoverableHttp && currentId != null && pendingServiceRecoveryMediaId != currentId) {
                pendingServiceRecoveryMediaId = currentId
                Log.w("PlaybackClient", "Transient playback error (${error.errorCodeName}) for $currentId; waiting on service failover")
                return
            }

            Log.e("PlaybackClient", "Player error: ${error.errorCodeName}", error)
            _snapshot.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = error.localizedMessage ?: error.errorCodeName
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, SonaraPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val mc = future.get()
                    controller = mc
                    mc.addListener(playerListener)
                    _snapshot.update { it.copy(isConnected = true) }
                    syncFromController()
                    startPositionTicker()
                }.onFailure { err ->
                    Log.e("PlaybackClient", "Failed to connect MediaController", err)
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun playTracks(
        tracksWithUris: List<Pair<TrackItem, String>>,
        startIndex: Int = 0,
        shuffle: Boolean? = null
    ) {
        val mc = controller ?: run {
            connect()
            return
        }
        if (tracksWithUris.isEmpty()) return

        pendingServiceRecoveryMediaId = null
        val mediaItems = tracksWithUris.map { (track, uri) -> track.toMediaItem(uri) }
        val safeStart = startIndex.coerceIn(0, mediaItems.lastIndex)
        mc.setMediaItems(mediaItems, safeStart, 0L)
        if (shuffle != null) {
            mc.shuffleModeEnabled = shuffle
        }
        mc.prepare()
        mc.play()
        _snapshot.update { it.copy(playbackError = null) }
        syncFromController()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
                mc.prepare()
            }
            mc.play()
        }
        syncFromController()
    }

    fun seekToMs(positionMs: Long) {
        val mc = controller ?: return
        mc.seekTo(positionMs.coerceAtLeast(0L))
        syncFromController()
    }

    fun seekToProgress(progress: Float) {
        val mc = controller ?: return
        val dur = mc.duration.takeIf { it > 0L } ?: return
        val target = (dur * progress.coerceIn(0f, 1f)).toLong()
        mc.seekTo(target)
        syncFromController()
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
            if (!mc.isPlaying) mc.play()
        } else if (mc.mediaItemCount > 0) {
            mc.seekTo(0, 0L)
        }
        syncFromController()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 4000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
            if (!mc.isPlaying) mc.play()
        } else {
            mc.seekTo(0L)
        }
        syncFromController()
    }

    fun setShuffle(enabled: Boolean) {
        val mc = controller ?: return
        mc.shuffleModeEnabled = enabled
        syncFromController()
    }

    fun setRepeatMode(mode: RepeatMode) {
        val mc = controller ?: return
        mc.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        syncFromController()
    }

    fun moveQueueItem(fromIndexInUpcoming: Int, toIndexInUpcoming: Int) {
        val mc = controller ?: return
        val currentIdx = mc.currentMediaItemIndex
        val fromPlayerIdx = currentIdx + 1 + fromIndexInUpcoming
        val toPlayerIdx = currentIdx + 1 + toIndexInUpcoming
        if (fromPlayerIdx in 0 until mc.mediaItemCount && toPlayerIdx in 0 until mc.mediaItemCount) {
            mc.moveMediaItem(fromPlayerIdx, toPlayerIdx)
            syncFromController()
        }
    }

    fun removeQueueItem(indexInUpcoming: Int) {
        val mc = controller ?: return
        val playerIdx = mc.currentMediaItemIndex + 1 + indexInUpcoming
        if (playerIdx in 0 until mc.mediaItemCount) {
            mc.removeMediaItem(playerIdx)
            syncFromController()
        }
    }

    fun clearUpcomingQueue() {
        val mc = controller ?: return
        val currentIdx = mc.currentMediaItemIndex
        val count = mc.mediaItemCount
        if (currentIdx + 1 < count) {
            mc.removeMediaItems(currentIdx + 1, count)
            syncFromController()
        }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        val mc = controller ?: return
        val args = Bundle().apply {
            putBoolean(SonaraPlaybackService.ARG_GAPLESS_ENABLED, enabled)
        }
        mc.sendCustomCommand(SessionCommand(SonaraPlaybackService.CMD_SET_GAPLESS, Bundle.EMPTY), args)
    }

    fun clearError() {
        _snapshot.update { it.copy(playbackError = null) }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && (mc.isPlaying || mc.playbackState == Player.STATE_BUFFERING)) {
                    syncFromController()
                }
                delay(350L)
            }
        }
    }

    private fun syncFromController() {
        val mc = controller ?: return
        val ids = (0 until mc.mediaItemCount).map { idx -> mc.getMediaItemAt(idx).mediaId }
        val repeat = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        val duration = mc.duration.takeIf { it > 0L } ?: 0L
        _snapshot.update {
            it.copy(
                isConnected = true,
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                currentMediaId = mc.currentMediaItem?.mediaId,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = repeat,
                queueMediaIds = ids
            )
        }
    }

    private fun TrackItem.toMediaItem(uri: String): MediaItem {
        val artUri = if (!artworkUrl.isNullOrBlank()) {
            Uri.parse(artworkUrl)
        } else {
            Uri.parse("android.resource://${appContext.packageName}/$artworkRes")
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(albumTitle)
            .setArtworkUri(artUri)
            .build()

        // Use sonara:// URI for remote streams so SonaraPlaybackService's ResolvingDataSource
        // always resolves & refreshes URLs directly—even on lock-screen skips in background.
        val effectiveUri = if (uri.startsWith("file://") || uri.startsWith("content://")) {
            Uri.parse(uri)
        } else {
            SonaraPlaybackService.buildServiceTrackUri(id)
        }

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(effectiveUri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        positionTickerJob?.cancel()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }
}
