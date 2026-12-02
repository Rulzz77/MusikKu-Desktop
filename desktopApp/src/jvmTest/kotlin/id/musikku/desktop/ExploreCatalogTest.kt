package id.musikku.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopExploreCatalogTest {
    @Test
    fun genreAndMoodShortcutsHaveUniqueLabelsAndNonBlankQueries() {
        val categories = DesktopExploreCatalog.genres + DesktopExploreCatalog.moods

        assertEquals(categories.size, categories.map { it.label.lowercase() }.toSet().size)
        assertTrue(categories.all { it.label.isNotBlank() })
        assertTrue(categories.all { it.searchQuery.isNotBlank() })
    }

    @Test
    fun catalogueIncludesTheCoreDiscoveryGroups() {
        assertFalse(DesktopExploreCatalog.genres.isEmpty())
        assertFalse(DesktopExploreCatalog.moods.isEmpty())
        assertTrue(DesktopExploreCatalog.genres.any { it.label == "Pop Indonesia" })
        assertTrue(DesktopExploreCatalog.moods.any { it.label == "Santai" })
    }
}
