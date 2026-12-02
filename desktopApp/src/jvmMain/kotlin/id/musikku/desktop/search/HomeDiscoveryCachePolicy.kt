package id.musikku.desktop.search

internal const val HOME_DISCOVERY_CACHE_TTL_MILLIS = 15 * 60 * 1000L

/**
 * A cache is fresh only when its timestamp is valid, not in the future,
 * and still strictly inside the configured time-to-live window.
 */
internal fun isHomeDiscoveryCacheFresh(
    nowMillis: Long,
    cachedAtMillis: Long,
): Boolean =
    cachedAtMillis > 0L &&
        nowMillis >= cachedAtMillis &&
        nowMillis - cachedAtMillis < HOME_DISCOVERY_CACHE_TTL_MILLIS
