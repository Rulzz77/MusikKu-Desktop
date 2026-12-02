package id.musikku.desktop.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Equal-power crossfade math. Both gains stay in 0..1 and the perceived
 * loudness remains more consistent than a linear volume ramp.
 */
internal object DesktopAutoMixMath {
    const val MIN_CROSSFADE_SECONDS = 3
    const val MAX_CROSSFADE_SECONDS = 12
    const val DEFAULT_CROSSFADE_SECONDS = 6

    fun startPositionMillis(durationMillis: Long, crossfadeSeconds: Int): Long? {
        if (durationMillis <= 0L || crossfadeSeconds !in MIN_CROSSFADE_SECONDS..MAX_CROSSFADE_SECONDS) {
            return null
        }
        val fadeMillis = crossfadeSeconds * 1_000L
        if (durationMillis <= fadeMillis) return null
        return durationMillis - fadeMillis
    }

    fun progress(
        positionMillis: Long,
        durationMillis: Long,
        crossfadeSeconds: Int,
    ): Float {
        val start = startPositionMillis(durationMillis, crossfadeSeconds) ?: return 0f
        return ((positionMillis - start).toFloat() / (crossfadeSeconds * 1_000L))
            .coerceIn(0f, 1f)
    }

    fun gains(progress: Float): AutoMixGains {
        val angle = progress.coerceIn(0f, 1f) * (PI / 2.0)
        return AutoMixGains(
            outgoing = cos(angle).toFloat().coerceIn(0f, 1f),
            incoming = sin(angle).toFloat().coerceIn(0f, 1f),
        )
    }
}

internal data class AutoMixGains(
    val outgoing: Float,
    val incoming: Float,
)
