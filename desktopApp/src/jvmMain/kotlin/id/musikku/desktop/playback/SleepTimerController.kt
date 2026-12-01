package id.musikku.desktop.playback

import kotlin.math.roundToInt

data class SleepTimerSnapshot(
    val deadlineMillis: Long?,
    val minutes: Int?,
    val afterTrack: Boolean,
) {
    val isRunning: Boolean get() = deadlineMillis != null || afterTrack
}

/**
 * Monotonic sleep timer for the Windows player.
 *
 * It uses a monotonic clock, so changing the Windows date/time cannot shorten
 * or extend an active countdown. The controller has no Compose or Android
 * dependency and can be tested with a deterministic clock.
 */
class SleepTimerController(
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private var deadlineMillis: Long? = null
    private var selectedMinutes: Int? = null
    private var afterTrack = false

    @Synchronized
    fun snapshot(): SleepTimerSnapshot = SleepTimerSnapshot(
        deadlineMillis = deadlineMillis,
        minutes = selectedMinutes,
        afterTrack = afterTrack,
    )

    @Synchronized
    fun start(minutes: Int) {
        require(minutes in STEP_MINUTES..MAX_MINUTES && minutes % STEP_MINUTES == 0) {
            "Durasi sleep timer harus 5 sampai 720 menit dengan kelipatan 5."
        }
        selectedMinutes = minutes
        afterTrack = false
        deadlineMillis = monotonicMillis() + minutes * 60_000L
    }

    @Synchronized
    fun startAfterTrack() {
        deadlineMillis = null
        selectedMinutes = null
        afterTrack = true
    }

    @Synchronized
    fun cancel() {
        deadlineMillis = null
        selectedMinutes = null
        afterTrack = false
    }

    @Synchronized
    fun remainingMs(): Long? =
        deadlineMillis?.let { (it - monotonicMillis()).coerceAtLeast(0L) }

    fun minutesAt(fraction: Float): Int {
        val bounded = fraction.coerceIn(0f, 1f)
        val raw = STEP_MINUTES + bounded * (MAX_MINUTES - STEP_MINUTES)
        return (raw / STEP_MINUTES).roundToInt() * STEP_MINUTES
    }

    fun fractionOf(minutes: Int): Float {
        require(minutes in STEP_MINUTES..MAX_MINUTES && minutes % STEP_MINUTES == 0)
        return (minutes - STEP_MINUTES).toFloat() / (MAX_MINUTES - STEP_MINUTES)
    }

    fun fadeMultiplier(
        remainingMs: Long,
        fadeEnabled: Boolean = true,
    ): Float = calculateFadeVolume(remainingMs, fadeEnabled = fadeEnabled)

    companion object {
        val PRESETS = listOf(15, 30, 45, 60)
        const val STEP_MINUTES = 5
        const val MAX_MINUTES = 720
        const val FADE_OUT_DURATION_MS = 30_000L

        fun calculateFadeVolume(
            remainingMs: Long,
            fadeDurationMs: Long = FADE_OUT_DURATION_MS,
            fadeEnabled: Boolean = true,
        ): Float {
            if (!fadeEnabled || remainingMs >= fadeDurationMs) return 1f
            if (remainingMs <= 0L || fadeDurationMs <= 0L) return 0f
            return (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
        }
    }
}
