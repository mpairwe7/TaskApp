package me.mpairwelauben.taskapp.shared

import kotlin.math.min
import kotlin.random.Random

/**
 * Reconnect delay for attempt 0, 1, 2…: 1 s, 2 s, 4 s, doubling up to [maxMillis].
 * Up to 20% is taken off at random so phones that lost the same cell tower don't all reconnect at once.
 */
fun backoffDelayMillis(
    attempt: Int,
    random: Random = Random.Default,
    baseMillis: Long = 1_000,
    maxMillis: Long = 60_000,
): Long {
    val exponential = baseMillis shl attempt.coerceIn(0, 16)
    val capped = min(exponential, maxMillis)
    return capped - (capped * 0.2 * random.nextDouble()).toLong()
}
