package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

fun isRecoverablePlaybackError(error: PlaybackException): Boolean {
    val code = error.errorCode
    if (code in 2000..2008 || code in 3001..3004) return true
    return error.message?.contains("Source error", ignoreCase = true) == true
}

fun formatPlaybackFailureDetail(error: PlaybackException): String {
    return formatThrowableChainDetail(error, error.errorCodeName)
}

@OptIn(UnstableApi::class)
internal fun formatThrowableChainDetail(
    root: Throwable,
    fallbackCodeName: String = "PLAYBACK_ERROR"
): String {
    val chain = generateSequence<Throwable>(root) { it.cause }.toList()

    chain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.let { httpErr ->
        val host = runCatching { httpErr.dataSpec.uri.host }.getOrNull()
        return formatHttpStatusDetail(httpErr.responseCode, host)
    }

    chain.filterIsInstance<UnrecognizedInputFormatException>().firstOrNull()?.let { formatErr ->
        val host = runCatching { formatErr.uri.host }.getOrNull()?.takeIf { it.isNotBlank() } ?: "stream"
        return "Unsupported audio format ($host)"
    }

    chain.filterIsInstance<UnknownHostException>().firstOrNull()?.let { dnsErr ->
        val host = dnsErr.message?.takeIf { it.isNotBlank() } ?: "network"
        return "DNS error ($host)"
    }

    if (chain.any { it is SocketTimeoutException }) {
        val host = chain.filterIsInstance<HttpDataSource.HttpDataSourceException>()
            .firstOrNull()?.let { runCatching { it.dataSpec.uri.host }.getOrNull() }
        return if (!host.isNullOrBlank()) "Connection timeout ($host)" else "Stream connection timeout"
    }

    if (chain.any { it is ConnectException }) {
        return "Stream connection refused"
    }

    if (chain.any { it is SSLException }) {
        return "TLS/SSL stream error"
    }

    chain.filterIsInstance<HttpDataSource.HttpDataSourceException>().firstOrNull()?.let { httpEx ->
        val host = runCatching { httpEx.dataSpec.uri.host }.getOrNull()?.takeIf { it.isNotBlank() }
        val innerMsg = httpEx.cause?.message?.takeIf { it.isNotBlank() }
            ?: httpEx.message?.takeIf { it.isNotBlank() }
        return when {
            innerMsg != null && host != null -> "$innerMsg ($host)"
            innerMsg != null -> innerMsg
            host != null -> "HTTP error ($host)"
            else -> fallbackCodeName
        }
    }

    chain.filterIsInstance<ParserException>().firstOrNull()?.let { parserEx ->
        val msg = parserEx.message.takeIf { !it.isNullOrBlank() }
        return if (msg != null) "Audio parse error: $msg" else "Audio parse error"
    }

    val deepestMeaningful = chain
        .asReversed()
        .firstOrNull { t ->
            val msg = t.message?.trim()
            !msg.isNullOrBlank() && !msg.equals("Source error", ignoreCase = true)
        }

    return deepestMeaningful?.let {
        "${it.javaClass.simpleName}: ${it.message}"
    } ?: fallbackCodeName
}

internal fun formatHttpStatusDetail(responseCode: Int, host: String?): String {
    val cleanHost = host?.takeIf { it.isNotBlank() } ?: "stream"
    return "HTTP $responseCode from $cleanHost"
}
