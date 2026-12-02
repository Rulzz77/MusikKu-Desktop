package id.musikku.desktop

internal data class ExploreCategory(
    val label: String,
    val searchQuery: String,
)

internal object DesktopExploreCatalog {
    val genres = listOf(
        ExploreCategory("Pop Indonesia", "lagu pop Indonesia"),
        ExploreCategory("K-Pop", "K-pop songs"),
        ExploreCategory("Rock", "lagu rock"),
        ExploreCategory("R&B", "R&B songs"),
        ExploreCategory("Dangdut", "lagu dangdut"),
        ExploreCategory("Jazz", "jazz music"),
    )

    val moods = listOf(
        ExploreCategory("Santai", "lagu santai"),
        ExploreCategory("Fokus", "musik instrumental untuk fokus"),
        ExploreCategory("Workout", "workout music"),
        ExploreCategory("Nostalgia 2000-an", "lagu hits tahun 2000-an"),
        ExploreCategory("Akustik", "lagu akustik"),
        ExploreCategory("Galau", "lagu galau Indonesia"),
    )
}
