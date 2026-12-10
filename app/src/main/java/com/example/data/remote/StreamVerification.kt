package com.example.data.remote

import androidx.media3.common.MimeTypes
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer

data class StreamProbeResult(
    val isPlayable: Boolean,
    val httpCode: Int = 0,
    val contentType: String? = null,
    val finalUrl: String? = null,
    val failureReason: String? = null
)

private val REJECTED_MIME_PREFIXES = listOf(
    "text/html",
    "application/xhtml",
    "application/json",
    "text/xml",
    "application/xml",
    "image/"
)

fun toExoPlayerMimeType(rawMimeType: String?, url: String?): String? {
    if (isHlsStream(url, rawMimeType)) {
        return MimeTypes.APPLICATION_M3U8
    }
    val mime = rawMimeType
        ?.substringBefore(";")
        ?.trim()
        ?.lowercase()
        .orEmpty()
    val normalizedUrl = url?.lowercase().orEmpty()

    return when (mime) {
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac", "audio/mp4a-latm" -> MimeTypes.AUDIO_MP4
        "video/mp4" -> MimeTypes.VIDEO_MP4
        "audio/webm", "audio/opus" -> MimeTypes.AUDIO_WEBM
        "video/webm" -> MimeTypes.VIDEO_WEBM
        "audio/mpeg", "audio/mp3" -> MimeTypes.AUDIO_MPEG
        "audio/ogg", "application/ogg" -> MimeTypes.AUDIO_OGG
        "audio/flac", "audio/x-flac" -> MimeTypes.AUDIO_FLAC
        "audio/wav", "audio/x-wav" -> MimeTypes.AUDIO_WAV
        else -> when {
            normalizedUrl.contains("mime=audio/mp4") ||
                normalizedUrl.contains("mime=audio%2fmp4") ||
                normalizedUrl.contains(".m4a") ||
                normalizedUrl.contains("itag=140") ||
                normalizedUrl.contains("itag=139") ||
                normalizedUrl.contains("itag=141") -> MimeTypes.AUDIO_MP4
            normalizedUrl.contains("mime=video/mp4") ||
                normalizedUrl.contains("mime=video%2fmp4") ||
                normalizedUrl.contains("itag=18") -> MimeTypes.VIDEO_MP4
            normalizedUrl.contains("mime=audio/webm") ||
                normalizedUrl.contains("mime=audio%2fwebm") ||
                normalizedUrl.contains(".webm") ||
                normalizedUrl.contains("itag=251") ||
                normalizedUrl.contains("itag=250") ||
                normalizedUrl.contains("itag=249") -> MimeTypes.AUDIO_WEBM
            normalizedUrl.contains(".mp3") -> MimeTypes.AUDIO_MPEG
            normalizedUrl.contains(".ogg") -> MimeTypes.AUDIO_OGG
            normalizedUrl.contains(".flac") -> MimeTypes.AUDIO_FLAC
            mime.startsWith("audio/") && mime != "audio/*" -> mime
            else -> null
        }
    }
}

fun mergeVerifiedMimeType(declaredMime: String?, probedContentType: String?): String {
    val cleanProbed = probedContentType?.substringBefore(";")?.trim()?.lowercase()
    if (!cleanProbed.isNullOrBlank() &&
        cleanProbed != "application/octet-stream" &&
        cleanProbed != "binary/octet-stream" &&
        (cleanProbed.startsWith("audio/") ||
            cleanProbed == "video/mp4" ||
            cleanProbed == "video/webm" ||
            cleanProbed.contains("mpegurl"))
    ) {
        return cleanProbed
    }
    return declaredMime?.substringBefore(";")?.trim()?.takeIf { it.isNotBlank() } ?: "audio/mp4"
}

fun evaluateStreamProbeResponse(
    httpCode: Int,
    rawContentType: String?,
    bodyPreviewBytes: ByteArray,
    isHlsCandidate: Boolean = false,
    finalUrl: String? = null
): StreamProbeResult {
    if (httpCode !in 200..299) {
        return StreamProbeResult(
            isPlayable = false,
            httpCode = httpCode,
            contentType = rawContentType,
            finalUrl = finalUrl,
            failureReason = "HTTP $httpCode"
        )
    }

    val cleanMime = rawContentType
        ?.substringBefore(";")
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotBlank() }

    if (cleanMime != null && REJECTED_MIME_PREFIXES.any { cleanMime.startsWith(it) }) {
        return StreamProbeResult(
            isPlayable = false,
            httpCode = httpCode,
            contentType = cleanMime,
            finalUrl = finalUrl,
            failureReason = "Rejected non-audio Content-Type ($cleanMime)"
        )
    }

    val previewText = bodyPreviewBytes
        .take(256)
        .toByteArray()
        .toString(Charsets.UTF_8)
        .trimStart()
        .lowercase()

    if (previewText.startsWith("<!doctype") ||
        previewText.startsWith("<html") ||
        previewText.startsWith("<head") ||
        previewText.startsWith("<script") ||
        previewText.startsWith("{\"error") ||
        previewText.startsWith("{\"status\"")
    ) {
        return StreamProbeResult(
            isPlayable = false,
            httpCode = httpCode,
            contentType = cleanMime,
            finalUrl = finalUrl,
            failureReason = "Received HTML/JSON payload instead of audio"
        )
    }

    if (cleanMime == "text/plain") {
        val looksLikeHls = isHlsCandidate && previewText.startsWith("#extm3u")
        if (!looksLikeHls) {
            return StreamProbeResult(
                isPlayable = false,
                httpCode = httpCode,
                contentType = cleanMime,
                finalUrl = finalUrl,
                failureReason = "Unexpected text/plain response"
            )
        }
    }

    if (cleanMime != null) {
        val allowed = cleanMime.startsWith("audio/") ||
            cleanMime == "video/mp4" ||
            cleanMime == "video/webm" ||
            cleanMime == "video/3gpp" ||
            cleanMime == "application/ogg" ||
            cleanMime == "application/octet-stream" ||
            cleanMime == "binary/octet-stream" ||
            cleanMime == "application/vnd.apple.mpegurl" ||
            cleanMime == "application/x-mpegurl" ||
            (cleanMime == "text/plain" && isHlsCandidate)
        if (!allowed) {
            return StreamProbeResult(
                isPlayable = false,
                httpCode = httpCode,
                contentType = cleanMime,
                finalUrl = finalUrl,
                failureReason = "Unsupported Content-Type ($cleanMime)"
            )
        }
    } else if (bodyPreviewBytes.isEmpty()) {
        return StreamProbeResult(
            isPlayable = false,
            httpCode = httpCode,
            contentType = null,
            finalUrl = finalUrl,
            failureReason = "Empty audio probe response"
        )
    }

    return StreamProbeResult(
        isPlayable = true,
        httpCode = httpCode,
        contentType = cleanMime,
        finalUrl = finalUrl
    )
}

suspend fun verifyStreamByteRange(
    client: OkHttpClient,
    url: String,
    userAgent: String,
    isHlsCandidate: Boolean = false
): StreamProbeResult {
    val safeUrl = normalizeHttpsStreamUrl(url)
    if (!safeUrl.startsWith("https://", ignoreCase = true)) {
        return StreamProbeResult(
            isPlayable = false,
            failureReason = "Non-HTTPS stream URL rejected"
        )
    }
    return try {
        val req = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=0-1023")
            .get()
            .build()
        client.executeCancellable(req).use { resp ->
            val previewBytes = resp.body?.source()?.let { source ->
                val buffer = Buffer()
                runCatching { source.read(buffer, 1024L) }
                buffer.readByteArray()
            } ?: ByteArray(0)
            val contentType = resp.header("Content-Type")
                ?: resp.body?.contentType()?.toString()
            evaluateStreamProbeResponse(
                httpCode = resp.code,
                rawContentType = contentType,
                bodyPreviewBytes = previewBytes,
                isHlsCandidate = isHlsCandidate || isHlsStream(safeUrl, contentType),
                finalUrl = resp.request.url.toString()
            )
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        StreamProbeResult(
            isPlayable = false,
            failureReason = e.message ?: e.javaClass.simpleName
        )
    }
}
