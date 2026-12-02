package id.musikku.desktop.party

import java.util.ArrayDeque

/**
 * Estimates this desktop's offset from the Listen Together server clock.
 *
 * Samples use a monotonic local clock and the NTP midpoint calculation:
 * offset = server - (sent + received) / 2. The lowest-latency recent sample is
 * preferred because a delayed packet should not pull the estimate away from
 * the best available measurement.
 */
class ServerClock(
    private val localNowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private data class Sample(
        val offsetMs: Long,
        val roundTripMs: Long,
        val takenAtMs: Long,
    )

    private val samples = ArrayDeque<Sample>()

    @Volatile
    var offsetMs: Long? = null
        private set

    @Volatile
    var roundTripMs: Long = 0
        private set

    val synced: Boolean
        get() = offsetMs != null

    @Synchronized
    fun record(sentAtLocalMs: Long, serverMs: Long, receivedAtLocalMs: Long) {
        val roundTrip = (receivedAtLocalMs - sentAtLocalMs).coerceAtLeast(0L)
        val midpoint = sentAtLocalMs + roundTrip / 2L
        samples.addLast(
            Sample(
                offsetMs = serverMs - midpoint,
                roundTripMs = roundTrip,
                takenAtMs = receivedAtLocalMs,
            ),
        )
        while (samples.size > WINDOW_SIZE) samples.removeFirst()

        val cutoff = receivedAtLocalMs - SAMPLE_TTL_MS
        val usable = samples.filter { it.takenAtMs >= cutoff }.ifEmpty { samples.toList() }
        val best = usable.minByOrNull(Sample::roundTripMs) ?: return
        offsetMs = best.offsetMs
        roundTripMs = best.roundTripMs
    }

    fun serverNowMs(): Long? = offsetMs?.let { localNowMs() + it }

    @Synchronized
    fun reset() {
        samples.clear()
        offsetMs = null
        roundTripMs = 0
    }

    fun nowMs(): Long = localNowMs()

    private companion object {
        const val WINDOW_SIZE = 12
        const val SAMPLE_TTL_MS = 120_000L
    }
}
