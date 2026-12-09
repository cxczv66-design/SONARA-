package com.example.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.example.data.SonaraCore
import com.example.data.repository.MusicRepository
import com.example.model.ArtworkUrlHelper
import com.example.model.AudioQualityOption
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class SonaraPlaybackService : MediaSessionService() {

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.example.sonara.OPEN_NOW_PLAYING"
        const val CMD_SET_GAPLESS = "SONARA_SET_GAPLESS"
        const val ARG_GAPLESS_ENABLED = "gapless_enabled"
        const val SONARA_SCHEME = "sonara"

        fun buildServiceTrackUri(trackId: String): Uri =
            Uri.Builder()
                .scheme(SONARA_SCHEME)
                .authority("track")
                .appendQueryParameter("id", trackId)
                .build()
    }

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var musicRepo: MusicRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val forceRefreshNextIds = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val serviceRecoveredIds = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    override fun onCreate() {
        super.onCreate()

        val core = SonaraCore.getInstance(this)
        musicRepo = core.musicRepository

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent("SONARA/1.0 Android")

        val baseDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)

        val resolvingDataSourceFactory = ResolvingDataSource.Factory(
            baseDataSourceFactory
        ) { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == SONARA_SCHEME) {
                val trackId = uri.getQueryParameter("id")
                    ?: uri.lastPathSegment
                    ?: throw IOException("Missing track id in SONARA URI: $uri")
                val forceRefresh = forceRefreshNextIds.remove(trackId)
                val resolved = runBlocking(Dispatchers.IO) {
                    musicRepo.resolvePlayableAudioForService(
                        trackId = trackId,
                        forceRefresh = forceRefresh
                    )
                } ?: throw IOException("No playable audio stream available for $trackId")

                val headers = LinkedHashMap<String, String>(dataSpec.httpRequestHeaders).apply {
                    if (!resolved.userAgent.isNullOrBlank() && resolved.url.startsWith("http")) {
                        put("User-Agent", resolved.userAgent)
                    }
                }
                dataSpec.buildUpon()
                    .setUri(Uri.parse(resolved.url))
                    .setHttpRequestHeaders(headers)
                    .build()
            } else {
                dataSpec
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(resolvingDataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.skipSilenceEnabled = false
        SonaraAudioSessionBridge.updateSessionId(player.audioSessionId)

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                SonaraAudioSessionBridge.updateSessionId(audioSessionId)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    player.currentMediaItem?.mediaId?.let { id ->
                        serviceRecoveredIds.remove(id)
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem?.mediaId?.let { serviceRecoveredIds.remove(it) }
                val idx = player.currentMediaItemIndex
                if (idx == C.INDEX_UNSET) return
                val upcomingTracks = (1..2).mapNotNull { offset ->
                    val targetIdx = idx + offset
                    if (targetIdx in 0 until player.mediaItemCount) {
                        val id = player.getMediaItemAt(targetIdx).mediaId
                        musicRepo.getKnownTrack(id)
                    } else null
                }
                val currentTrack = mediaItem?.mediaId?.let { musicRepo.getKnownTrack(it) }
                serviceScope.launch {
                    val quality = runCatching { core.prefsRepo.getCurrentAudioQuality() }
                        .getOrDefault(AudioQualityOption.HIGH)
                    if (currentTrack != null && !currentTrack.artworkUrl.isNullOrBlank()) {
                        musicRepo.fetchOrGetArtworkBytes(currentTrack.id, currentTrack.artworkUrl)
                    }
                    if (upcomingTracks.isNotEmpty()) {
                        musicRepo.prefetchStreams(upcomingTracks, quality)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val mediaId = player.currentMediaItem?.mediaId ?: return
                val isHttpOrNetworkError =
                    error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED

                if (isHttpOrNetworkError && serviceRecoveredIds.add(mediaId)) {
                    Log.w("SonaraPlaybackService", "Recovering expired/failed stream for $mediaId (${error.errorCodeName})")
                    musicRepo.invalidateStreamCache(mediaId)
                    forceRefreshNextIds.add(mediaId)
                    val idx = player.currentMediaItemIndex
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    if (idx != C.INDEX_UNSET) {
                        player.seekTo(idx, pos)
                    }
                    player.prepare()
                    player.play()
                }
            }
        })

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.notification_channel_playback)
            .setChannelId("sonara_playback_channel")
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_sonara_notification)
        setMediaNotificationProvider(notificationProvider)

        val openNowPlayingIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            openNowPlayingIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(SonaraSessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private inner class SonaraSessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(CMD_SET_GAPLESS, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == CMD_SET_GAPLESS) {
                val enabled = args.getBoolean(ARG_GAPLESS_ENABLED, true)
                player.pauseAtEndOfMediaItems = false
                player.skipSilenceEnabled = enabled
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item ->
                val withUri = when {
                    item.localConfiguration != null -> item
                    item.requestMetadata.mediaUri != null -> item.buildUpon()
                        .setUri(item.requestMetadata.mediaUri)
                        .build()
                    item.mediaId.isNotBlank() -> item.buildUpon()
                        .setUri(buildServiceTrackUri(item.mediaId))
                        .build()
                    else -> item
                }
                val meta = withUri.mediaMetadata
                val normalizedUri = meta.artworkUri?.toString()?.let { raw ->
                    if (raw.startsWith("http")) ArtworkUrlHelper.normalizeArtworkUrl(raw)?.let { Uri.parse(it) }
                    else meta.artworkUri
                }
                val cachedBytes = if (meta.artworkData == null && withUri.mediaId.isNotBlank()) {
                    musicRepo.getCachedArtworkBytes(withUri.mediaId)
                } else null

                if (normalizedUri != meta.artworkUri || cachedBytes != null) {
                    val metaBuilder = meta.buildUpon()
                    if (normalizedUri != null) {
                        metaBuilder.setArtworkUri(normalizedUri)
                    }
                    if (cachedBytes != null && cachedBytes.isNotEmpty()) {
                        metaBuilder.setArtworkData(cachedBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    }
                    withUri.buildUpon().setMediaMetadata(metaBuilder.build()).build()
                } else {
                    withUri
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }
    }
}
