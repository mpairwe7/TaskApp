package me.mpairwelauben.taskapp.shared

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class BackoffTest {
    private fun assertDelayBetween(min: Long, max: Long, attempt: Int) {
        repeat(50) { seed ->
            val delay = backoffDelayMillis(attempt, Random(seed))
            assertTrue(delay in min..max, "attempt $attempt gave $delay, expected $min..$max")
        }
    }

    @Test
    fun firstRetryWaitsAboutOneSecond() = assertDelayBetween(800, 1_000, attempt = 0)

    @Test
    fun delayDoublesEachAttempt() = assertDelayBetween(6_400, 8_000, attempt = 3)

    @Test
    fun delayIsCappedAtOneMinute() = assertDelayBetween(48_000, 60_000, attempt = 40)

    @Test
    fun negativeAttemptIsTreatedAsTheFirst() = assertDelayBetween(800, 1_000, attempt = -5)
}
