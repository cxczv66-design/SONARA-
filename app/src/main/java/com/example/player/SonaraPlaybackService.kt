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
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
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
import com.example.data.remote.ResolvedAudioStream
import com.example.data.remote.isHlsStream
import com.example.data.remote.normalizeHttpsStreamUrl
import com.example.data.remote.toExoPlayerMimeType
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
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class SonaraPlaybackService : MediaSessionService() {

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.example.sonara.OPEN_NOW_PLAYING"
        const val CMD_SET_GAPLESS = "SONARA_SET_GAPLESS"
        const val ARG_GAPLESS_ENABLED = "gapless_enabled"
        const val CMD_RECOVERY_FAILED = "SONARA_RECOVERY_FAILED"
        const val ARG_ERROR_MESSAGE = "error_message"
        const val SONARA_SCHEME = "sonara"
        const val DEFAULT_USER_AGENT = "SONARA/1.0 Android"
        private const val MAX_RECOVERY_ATTEMPTS_PER_TRACK = 2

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

    private val lastResolvedByTrackId = ConcurrentHashMap<String, ResolvedAudioStream>()
    private val urlToUserAgentMap = ConcurrentHashMap<String, String>()
    private val recoveryAttemptCount = ConcurrentHashMap<String, Int>()

    @Volatile
    private var activeMediaIdForHeaders: String? = null

    override fun onCreate() {
        super.onCreate()

        val core = SonaraCore.getInstance(this)
        musicRepo = core.musicRepository

        val dynamicHttpFactory = DynamicUserAgentHttpDataSourceFactory(
            urlToUserAgentLookup = { url ->
                urlToUserAgentMap[url] ?: musicRepo.findCachedUserAgentForUrl(url)
            },
            activeTrackUaLookup = {
                activeMediaIdForHeaders?.let { id ->
                    lastResolvedByTrackId[id]?.userAgent
                        ?: musicRepo.getCachedResolvedStream(id)?.userAgent
                }
            }
        )

        val baseDataSourceFactory = DefaultDataSource.Factory(this, dynamicHttpFactory)

        val resolvingDataSourceFactory = ResolvingDataSource.Factory(
            baseDataSourceFactory
        ) { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == SONARA_SCHEME) {
                val trackId = uri.getQueryParameter("id")
                    ?: uri.lastPathSegment
                    ?: throw IOException("Missing track id in SONARA URI: $uri")
                val resolved = runBlocking(Dispatchers.IO) {
                    musicRepo.resolvePlayableAudioForService(
                        trackId = trackId,
                        forceRefresh = false
                    )
                } ?: throw IOException("No playable audio stream available for $trackId")

                val safeUrl = if (resolved.url.startsWith("http", ignoreCase = true)) {
                    normalizeHttpsStreamUrl(resolved.url)
                } else {
                    resolved.url
                }
                val ua = resolved.userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT
                val recorded = resolved.copy(url = safeUrl)
                lastResolvedByTrackId[trackId] = recorded
                if (safeUrl.startsWith("https://")) {
                    trimUrlMapIfNeeded()
                    urlToUserAgentMap[safeUrl] = ua
                }

                val headers = LinkedHashMap<String, String>(dataSpec.httpRequestHeaders).apply {
                    if (safeUrl.startsWith("https://")) {
                        put("User-Agent", ua)
                    }
                }
                dataSpec.buildUpon()
                    .setUri(Uri.parse(safeUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            } else if (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) {
                val safeUrl = normalizeHttpsStreamUrl(uri.toString())
                val resolvedUa = dataSpec.httpRequestHeaders["User-Agent"]?.takeIf { it.isNotBlank() }
                    ?: urlToUserAgentMap[safeUrl]
                    ?: urlToUserAgentMap[uri.toString()]
                    ?: musicRepo.findCachedUserAgentForUrl(safeUrl)
                    ?: activeMediaIdForHeaders?.let { id ->
                        lastResolvedByTrackId[id]?.userAgent
                            ?: musicRepo.getCachedResolvedStream(id)?.userAgent
                    }
                    ?: DEFAULT_USER_AGENT
                val headers = LinkedHashMap<String, String>(dataSpec.httpRequestHeaders).apply {
                    put("User-Agent", resolvedUa)
                }
                dataSpec.buildUpon()
                    .setUri(Uri.parse(safeUrl))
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
                        recoveryAttemptCount.remove(id)
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                activeMediaIdForHeaders = mediaItem?.mediaId
                mediaItem?.mediaId?.let { recoveryAttemptCount.remove(it) }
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
                val currentItem = player.currentMediaItem ?: return
                val mediaId = currentItem.mediaId
                if (mediaId.isBlank()) return
                activeMediaIdForHeaders = mediaId

                val recoverable = isRecoverablePlaybackError(error)
                val diagnosticDetail = formatPlaybackFailureDetail(error)
                val failedIndex = player.currentMediaItemIndex
                val resumePositionMs = player.currentPosition.coerceAtLeast(0L)
                val lastResolved = lastResolvedByTrackId[mediaId]

                // If a track resolved dynamically to an .m3u8 HLS manifest on a progressive MediaItem,
                // immediately rebind the MediaItem with MimeTypes.APPLICATION_M3U8.
                if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED &&
                    lastResolved != null &&
                    isHlsStream(lastResolved.url, lastResolved.mimeType) &&
                    currentItem.localConfiguration?.mimeType != MimeTypes.APPLICATION_M3U8 &&
                    failedIndex != C.INDEX_UNSET
                ) {
                    Log.w("SonaraPlaybackService", "Rebinding $mediaId as HLS APPLICATION_M3U8")
                    val hlsItem = currentItem.buildUpon()
                        .setUri(Uri.parse(lastResolved.url))
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build()
                    player.replaceMediaItem(failedIndex, hlsItem)
                    player.seekTo(failedIndex, resumePositionMs)
                    player.prepare()
                    player.play()
                    return
                }

                val nextAttempt = (recoveryAttemptCount[mediaId] ?: 0) + 1
                if (!recoverable || nextAttempt > MAX_RECOVERY_ATTEMPTS_PER_TRACK || failedIndex == C.INDEX_UNSET) {
                    broadcastRecoveryFailed(diagnosticDetail)
                    return
                }
                recoveryAttemptCount[mediaId] = nextAttempt

                Log.w(
                    "SonaraPlaybackService",
                    "Playback error ($diagnosticDetail) for $mediaId (attempt $nextAttempt); resolving backup stream"
                )

                serviceScope.launch {
                    val backup = musicRepo.resolveBackupAudioForSourceError(
                        trackId = mediaId,
                        failedStream = lastResolved
                    )
                    withContext(Dispatchers.Main.immediate) {
                        val activeNow = player.currentMediaItem
                        if (activeNow == null || activeNow.mediaId != mediaId) {
                            return@withContext
                        }
                        if (backup == null) {
                            val resolveErr = musicRepo.getLastResolutionFailureDetail(mediaId)
                            broadcastRecoveryFailed(
                                if (!resolveErr.isNullOrBlank()) "$diagnosticDetail • $resolveErr"
                                else diagnosticDetail
                            )
                            return@withContext
                        }

                        val safeUrl = if (backup.url.startsWith("http", ignoreCase = true)) {
                            normalizeHttpsStreamUrl(backup.url)
                        } else {
                            backup.url
                        }
                        val ua = backup.userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT
                        val recorded = backup.copy(url = safeUrl)
                        lastResolvedByTrackId[mediaId] = recorded
                        if (safeUrl.startsWith("https://")) {
                            trimUrlMapIfNeeded()
                            urlToUserAgentMap[safeUrl] = ua
                        }

                        val targetIdx = player.currentMediaItemIndex
                        if (targetIdx == C.INDEX_UNSET) return@withContext
                        val updatedItem = if (!safeUrl.startsWith("http", ignoreCase = true)) {
                            activeNow.buildUpon()
                                .setUri(Uri.parse(safeUrl))
                                .setMimeType(null)
                                .build()
                        } else {
                            val explicitMime = toExoPlayerMimeType(recorded.mimeType, safeUrl)
                            activeNow.buildUpon()
                                .setUri(Uri.parse(safeUrl))
                                .setMimeType(explicitMime)
                                .build()
                        }
                        player.replaceMediaItem(targetIdx, updatedItem)
                        player.seekTo(targetIdx, resumePositionMs)
                        player.prepare()
                        player.play()
                    }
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

    private fun broadcastRecoveryFailed(message: String) {
        val args = Bundle().apply {
            putString(ARG_ERROR_MESSAGE, message)
        }
        mediaSession?.broadcastCustomCommand(
            SessionCommand(CMD_RECOVERY_FAILED, Bundle.EMPTY),
            args
        )
    }

    private fun trimUrlMapIfNeeded() {
        if (urlToUserAgentMap.size > 120) {
            urlToUserAgentMap.keys.take(40).forEach { urlToUserAgentMap.remove(it) }
        }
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
                .add(SessionCommand(CMD_RECOVERY_FAILED, Bundle.EMPTY))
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
                val cachedStream = if (item.mediaId.isNotBlank()) {
                    musicRepo.getCachedResolvedStream(item.mediaId)
                } else null

                if (cachedStream != null && cachedStream.url.startsWith("http", ignoreCase = true)) {
                    val safeUrl = normalizeHttpsStreamUrl(cachedStream.url)
                    trimUrlMapIfNeeded()
                    urlToUserAgentMap[safeUrl] = cachedStream.userAgent ?: DEFAULT_USER_AGENT
                    lastResolvedByTrackId[item.mediaId] = cachedStream.copy(url = safeUrl)
                }

                val existingLocal = item.localConfiguration
                val withUri = when {
                    existingLocal != null -> {
                        val rawUri = existingLocal.uri.toString()
                        if (rawUri.startsWith("http", ignoreCase = true)) {
                            val safeUrl = normalizeHttpsStreamUrl(rawUri)
                            val explicitMime = existingLocal.mimeType
                                ?: toExoPlayerMimeType(cachedStream?.mimeType, safeUrl)
                            if (safeUrl != rawUri || explicitMime != existingLocal.mimeType) {
                                item.buildUpon()
                                    .setUri(Uri.parse(safeUrl))
                                    .setMimeType(explicitMime)
                                    .build()
                            } else {
                                item
                            }
                        } else {
                            item
                        }
                    }
                    cachedStream != null && cachedStream.url.startsWith("http", ignoreCase = true) -> {
                        val safeUrl = normalizeHttpsStreamUrl(cachedStream.url)
                        val explicitMime = toExoPlayerMimeType(cachedStream.mimeType, safeUrl)
                        item.buildUpon()
                            .setUri(Uri.parse(safeUrl))
                            .setMimeType(explicitMime)
                            .build()
                    }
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

/**
 * Custom HTTP DataSource.Factory that preserves per-stream User-Agent headers cleanly across
 * progressive audio requests, cross-protocol HTTP redirects, and HLS manifest/segment fetches.
 * Media3's DefaultHttpDataSource overwrites dataSpec's User-Agent if factory.userAgent is non-null,
 * so we construct/configure the delegate per open(DataSpec) with the exact matching User-Agent.
 */
@OptIn(UnstableApi::class)
private class DynamicUserAgentHttpDataSourceFactory(
    private val urlToUserAgentLookup: (String) -> String?,
    private val activeTrackUaLookup: () -> String?
) : DataSource.Factory {

    override fun createDataSource(): DataSource {
        return DynamicUserAgentHttpDataSource(urlToUserAgentLookup, activeTrackUaLookup)
    }

    private class DynamicUserAgentHttpDataSource(
        private val urlToUserAgentLookup: (String) -> String?,
        private val activeTrackUaLookup: () -> String?
    ) : DataSource {
        private val listeners = ArrayList<TransferListener>()
        private var currentDelegate: DefaultHttpDataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            listeners.add(transferListener)
            currentDelegate?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val rawUrl = dataSpec.uri.toString()
            val safeUrl = if (rawUrl.startsWith("http", ignoreCase = true)) {
                normalizeHttpsStreamUrl(rawUrl)
            } else {
                rawUrl
            }
            val effectiveUa = dataSpec.httpRequestHeaders["User-Agent"]?.takeIf { it.isNotBlank() }
                ?: urlToUserAgentLookup(safeUrl)
                ?: urlToUserAgentLookup(rawUrl)
                ?: activeTrackUaLookup()?.takeIf { it.isNotBlank() }
                ?: SonaraPlaybackService.DEFAULT_USER_AGENT

            val delegate = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
                .setUserAgent(effectiveUa)
                .createDataSource()
            listeners.forEach { delegate.addTransferListener(it) }
            currentDelegate = delegate

            val normalizedSpec = if (safeUrl != rawUrl) {
                dataSpec.buildUpon().setUri(Uri.parse(safeUrl)).build()
            } else {
                dataSpec
            }
            return delegate.open(normalizedSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return currentDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = currentDelegate?.uri

        override fun getResponseHeaders(): Map<String, List<String>> {
            return currentDelegate?.responseHeaders ?: emptyMap()
        }

        override fun close() {
            try {
                currentDelegate?.close()
            } finally {
                currentDelegate = null
            }
        }
    }
}
