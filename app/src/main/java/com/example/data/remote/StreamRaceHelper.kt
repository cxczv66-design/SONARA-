package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

suspend fun <T : Any> raceFirstNonNull(
    tasks: List<suspend () -> T?>
): T? {
    if (tasks.isEmpty()) return null
    if (tasks.size == 1) {
        return try {
            tasks[0]()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    return coroutineScope {
        val resultChannel = Channel<T>(Channel.UNLIMITED)
        val remaining = AtomicInteger(tasks.size)

        val jobs = tasks.map { block ->
            launch {
                val value = try {
                    block()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (value != null) {
                    resultChannel.trySend(value)
                }
                if (remaining.decrementAndGet() == 0) {
                    resultChannel.close()
                }
            }
        }

        val winner = resultChannel.receiveCatching().getOrNull()
        jobs.forEach { it.cancel() }
        resultChannel.close()
        winner
    }
}

suspend fun OkHttpClient.executeCancellable(request: Request): Response {
    val call = newCall(request)
    return suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            call.cancel()
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }
}
