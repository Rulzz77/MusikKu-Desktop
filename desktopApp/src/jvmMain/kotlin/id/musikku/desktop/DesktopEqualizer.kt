package id.musikku.desktop

/**
 * A conservative 10-band graphic equalizer built from FFmpeg's peaking EQ
 * filters through MPV's lavfi audio-filter wrapper.
 */
internal object DesktopEqualizer {
    const val BAND_COUNT = 10
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f
    const val STEP_DB = 0.5f
    const val FILTER_LABEL = "@musikku_eq"

    val FREQUENCIES_HZ = listOf(
        31.5f,
        63f,
        125f,
        250f,
        500f,
        1_000f,
        2_000f,
        4_000f,
        8_000f,
        16_000f,
    )

    val FLAT_GAINS: List<Float> = List(BAND_COUNT) { 0f }

    val PRESETS: Map<String, List<Float>> = linkedMapOf(
        "Flat" to FLAT_GAINS,
        "Bass Boost" to listOf(5f, 4f, 3f, 1f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Vocal" to listOf(-2f, -1f, 0f, 1f, 2f, 3f, 2f, 1f, 0f, -1f),
        "Treble" to listOf(0f, 0f, -1f, -1f, 0f, 1f, 2f, 3f, 4f, 4f),
        "Rock" to listOf(4f, 3f, 1f, 0f, -1f, 0f, 2f, 3f, 4f, 4f),
        "Jazz" to listOf(3f, 2f, 1f, 1f, -1f, -1f, 0f, 1f, 2f, 3f),
    )

    fun validate(gains: List<Float>): List<Float> {
        require(gains.size == BAND_COUNT) {
            "Equalizer harus memiliki tepat $BAND_COUNT band."
        }
        require(gains.all { it.isFinite() && it in MIN_GAIN_DB..MAX_GAIN_DB }) {
            "Gain equalizer harus berada di antara -12 dan +12 dB."
        }
        return gains.map { if (it == 0f) 0f else it }
    }

    fun filterArgument(gains: List<Float>): String? {
        val normalized = validate(gains)
        if (normalized.all { it == 0f }) return null

        val graph = FREQUENCIES_HZ.zip(normalized)
            .filter { (_, gain) -> gain != 0f }
            .joinToString(",") { (frequency, gain) ->
                "equalizer=f=${formatNumber(frequency)}:t=o:w=1:g=${formatNumber(gain)}"
            }
        return "$FILTER_LABEL:lavfi=[$graph]"
    }

    private fun formatNumber(value: Float): String =
        if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
}
