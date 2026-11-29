package com.mlw.serieustracker.network

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RateLimiterTest {

    /** A clock that only moves when the limiter sleeps, and a record of every sleep. */
    private var clock = 1_000_000L
    private val sleeps = mutableListOf<Long>()
    private val waitingDuringSleep = mutableListOf<Long>()
    private val limiter = RateLimiter(now = { clock }, sleep = { ms ->
        sleeps += ms
        waitingDuringSleep += limiterWaiting()
        clock += ms
    })

    private fun limiterWaiting(): Long = limiter.waitingUntil.value

    private fun reply(code: Int, vararg headers: Pair<String, String>): Http.Reply {
        val map = headers.associate { (name, value) -> name.lowercase() to value }
        return Http.Reply(code, "/", "", { map[it.lowercase()] })
    }

    @Test
    fun requestsWithinTheLimitAreNotDelayed() = runBlocking {
        repeat(3) { limiter.send { reply(200, "X-RateLimit-Remaining" to "10") } }
        assertEquals(emptyList<Long>(), sleeps)
    }

    @Test
    fun waitsAfterTheLastRemainingRequest() = runBlocking {
        limiter.send { reply(200, "X-RateLimit-Remaining" to "0") }
        assertEquals(emptyList<Long>(), sleeps)
        limiter.send { reply(200, "X-RateLimit-Remaining" to "29") }
        assertEquals(listOf(RateLimiter.DEFAULT_WAIT_MS + RateLimiter.MARGIN_MS), sleeps)
    }

    @Test
    fun retriesAfterRetryAfterOn429() = runBlocking {
        val replies = ArrayDeque(listOf(reply(429, "Retry-After" to "30"), reply(200, "X-RateLimit-Remaining" to "29")))
        var sent = 0
        val result = limiter.send { sent++; replies.removeFirst() }
        assertEquals(200, result.code)
        assertEquals(2, sent)
        assertEquals(listOf(31_000L), sleeps)
    }

    @Test
    fun usesTheResetTimeWhenThereIsNoRetryAfter() = runBlocking {
        val reset = (clock / 1000) + 20
        val replies = ArrayDeque(listOf(reply(429, "X-RateLimit-Reset" to "$reset"), reply(200)))
        limiter.send { replies.removeFirst() }
        assertEquals(listOf(reset * 1000 + RateLimiter.MARGIN_MS - 1_000_000L), sleeps)
    }

    @Test
    fun givesUpAfterMaxAttempts() = runBlocking {
        var sent = 0
        val result = limiter.send { sent++; reply(429, "Retry-After" to "5") }
        assertEquals(429, result.code)
        assertEquals(RateLimiter.MAX_ATTEMPTS, sent)
        assertEquals(RateLimiter.MAX_ATTEMPTS - 1, sleeps.size)
    }

    @Test
    fun neverWaitsLongerThanTheMaximum() = runBlocking {
        val replies = ArrayDeque(listOf(reply(429, "Retry-After" to "86400"), reply(200)))
        limiter.send { replies.removeFirst() }
        assertEquals(listOf(RateLimiter.MAX_WAIT_MS), sleeps)
    }

    @Test
    fun reportsTheWaitWhileWaiting() = runBlocking {
        limiter.send { reply(200, "X-RateLimit-Remaining" to "0") }
        val expected = clock + RateLimiter.DEFAULT_WAIT_MS + RateLimiter.MARGIN_MS
        limiter.send { reply(200) }
        assertEquals(listOf(expected), waitingDuringSleep)
        assertEquals(0L, limiterWaiting())
    }
}
