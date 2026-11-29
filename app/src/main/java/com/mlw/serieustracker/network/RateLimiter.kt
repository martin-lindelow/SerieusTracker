package com.mlw.serieustracker.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps requests to one service within the rate limit it reports in its response headers, as AniList does:
 * `X-RateLimit-Remaining` after every request, and on HTTP 429 `Retry-After` (seconds) and `X-RateLimit-Reset`
 * (epoch seconds).
 *
 * When no requests remain, or the service answers 429, every following request waits until the limit resets. A
 * request that got 429 is sent again after the wait, up to [MAX_ATTEMPTS] times in all. [now] and [sleep] can be
 * replaced in tests.
 */
class RateLimiter(
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val gate = Mutex()
    private var blockedUntil = 0L
    private val _waitingUntil = MutableStateFlow(0L)

    /** Epoch millis until which requests are paused for the rate limit, or 0 when they are not. */
    val waitingUntil: StateFlow<Long> = _waitingUntil.asStateFlow()

    /** Sends a request through [send] and returns its reply, waiting and retrying as the rate limit requires. */
    suspend fun send(send: suspend () -> Http.Reply): Http.Reply {
        var reply: Http.Reply
        var attempt = 0
        do {
            awaitTurn()
            reply = send()
            attempt++
            update(reply)
        } while (reply.code == TOO_MANY_REQUESTS && attempt < MAX_ATTEMPTS)
        return reply
    }

    /** Waits while the limit is used up. Holding the lock while waiting keeps the other requests in line behind it. */
    private suspend fun awaitTurn() = gate.withLock {
        val wait = blockedUntil - now()
        if (wait > 0) {
            _waitingUntil.value = blockedUntil
            try {
                sleep(wait)
            } finally {
                _waitingUntil.value = 0L
            }
        }
    }

    private fun update(reply: Http.Reply) {
        val time = now()
        val remaining = reply.header("X-RateLimit-Remaining")?.trim()?.toIntOrNull()
        val until = when {
            reply.code == TOO_MANY_REQUESTS -> resetTime(reply, time)
            remaining != null && remaining <= 0 -> resetTime(reply, time)
            else -> return
        }
        blockedUntil = maxOf(blockedUntil, until)
    }

    /** When the limit resets: from Retry-After, else X-RateLimit-Reset, else a minute from now. Never too far ahead. */
    private fun resetTime(reply: Http.Reply, time: Long): Long {
        val retryAfter = reply.header("Retry-After")?.trim()?.toLongOrNull()?.let { time + it * 1000 }
        val reset = reply.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()?.let { it * 1000 }
        val until = (retryAfter ?: reset ?: (time + DEFAULT_WAIT_MS)) + MARGIN_MS
        return until.coerceIn(time, time + MAX_WAIT_MS)
    }

    companion object {
        const val TOO_MANY_REQUESTS = 429
        const val MAX_ATTEMPTS = 3
        const val DEFAULT_WAIT_MS = 60_000L
        const val MAX_WAIT_MS = 2 * 60_000L
        /** A little extra so the first request after the wait does not arrive just before the reset. */
        const val MARGIN_MS = 1_000L
    }
}
