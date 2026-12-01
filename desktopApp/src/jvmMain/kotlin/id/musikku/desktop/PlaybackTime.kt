package id.musikku.desktop

internal fun formatPlaybackTime(positionMillis: Long): String {
    val totalSeconds = (positionMillis.coerceAtLeast(0L) / 1_000L)
    val seconds = (totalSeconds % 60L).toString().padStart(2, '0')
    val totalMinutes = totalSeconds / 60L
    val minutes = (totalMinutes % 60L).toString().padStart(2, '0')
    val hours = totalMinutes / 60L

    return if (hours > 0L) {
        "$hours:$minutes:$seconds"
    } else {
        "${totalMinutes}:$seconds"
    }
}
