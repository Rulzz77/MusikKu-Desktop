package id.musikku.desktop.library

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopLibraryRepositoryTest {
    @Test
    fun missingLibraryStartsAsAnEmptyCollection() {
        val directory = Files.createTempDirectory("musikku-library-empty")
        try {
            val repository = DesktopLibraryRepository(directory.resolve("library.json"))
            assertTrue(repository.load().isEmpty())
            assertFalse(Files.exists(directory.resolve("library.json")))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun savesAndRestoresPlaylistsAndTracks() {
        val directory = Files.createTempDirectory("musikku-library-roundtrip")
        try {
            val file = directory.resolve("library.json")
            val repository = DesktopLibraryRepository(file)
            val expected = listOf(
                DesktopPlaylist(
                    id = "playlist-1",
                    name = "Lagu Favorit",
                    createdAtEpochMillis = 1_700_000_000_000,
                    tracks = listOf(
                        DesktopSavedTrack(
                            videoId = "video-123",
                            title = "Contoh Lagu",
                            artist = "Contoh Artis",
                            durationText = "3:42",
                            addedAtEpochMillis = 1_700_000_000_123,
                        ),
                        DesktopSavedTrack(
                            videoId = "video-456",
                            title = "Lagu Kedua",
                            artist = "Artis Kedua",
                            durationText = null,
                            addedAtEpochMillis = 1_700_000_000_456,
                        ),
                        DesktopSavedTrack(
                            localPath = "C:\\Music\\Lagu Lokal.flac",
                            title = "Lagu Lokal",
                            artist = "File lokal",
                            durationText = null,
                            addedAtEpochMillis = 1_700_000_000_789,
                        ),
                    ),
                ),
            )

            repository.save(expected)

            assertEquals(expected, repository.load())
            assertTrue(Files.readString(file).contains("\"schemaVersion\": 1"))
            assertFalse(Files.exists(directory.resolve("library.json.tmp")))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun readsLegacyYoutubeOnlyEntriesWithoutLocalPathField() {
        val directory = Files.createTempDirectory("musikku-library-legacy")
        try {
            val file = directory.resolve("library.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"playlists":[{"id":"legacy","name":"Lama","createdAtEpochMillis":1,"tracks":[{"videoId":"old-video","title":"Lagu Lama","artist":"Artis Lama","durationText":"2:30","addedAtEpochMillis":2}]}]}""",
            )

            val loaded = DesktopLibraryRepository(file).load()
            assertEquals("old-video", loaded.single().tracks.single().videoId)
            assertEquals(null, loaded.single().tracks.single().localPath)
            assertEquals("youtube:old-video", loaded.single().tracks.single().stableId)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsTracksThatDoNotHaveExactlyOneSource() {
        assertFailsWith<IllegalArgumentException> {
            DesktopSavedTrack(
                title = "Tanpa sumber",
                artist = "Test",
                durationText = null,
                addedAtEpochMillis = 1L,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopSavedTrack(
                videoId = "youtube-id",
                localPath = "C:\\Music\\file.mp3",
                title = "Dua sumber",
                artist = "Test",
                durationText = null,
                addedAtEpochMillis = 1L,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopSavedTrack(
                videoId = "",
                localPath = "C:\\Music\\file.mp3",
                title = "ID kosong",
                artist = "Test",
                durationText = null,
                addedAtEpochMillis = 1L,
            )
        }
    }

    @Test
    fun replacesExistingLibraryOnSubsequentSave() {
        val directory = Files.createTempDirectory("musikku-library-replace")
        try {
            val repository = DesktopLibraryRepository(directory.resolve("library.json"))
            val first = DesktopPlaylist("one", "Satu", 10L, emptyList())
            val second = DesktopPlaylist("two", "Dua", 20L, emptyList())

            repository.save(listOf(first))
            repository.save(listOf(second))

            assertEquals(listOf(second), repository.load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun refusesUnsupportedSchemaInsteadOfOverwritingUnknownData() {
        val directory = Files.createTempDirectory("musikku-library-schema")
        try {
            val file = directory.resolve("library.json")
            Files.writeString(file, """{"schemaVersion":99,"playlists":[]}""")
            val repository = DesktopLibraryRepository(file)

            assertFailsWith<IllegalArgumentException> { repository.load() }
            assertEquals("""{"schemaVersion":99,"playlists":[]}""", Files.readString(file))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsDuplicatePlaylistIdsNamesAndTrackIds() {
        val directory = Files.createTempDirectory("musikku-library-duplicates")
        try {
            val repository = DesktopLibraryRepository(directory.resolve("library.json"))
            assertFailsWith<IllegalArgumentException> {
                repository.save(
                    listOf(
                        DesktopPlaylist("same", "Playlist A", 1L, emptyList()),
                        DesktopPlaylist("same", "Playlist B", 2L, emptyList()),
                    ),
                )
            }
            assertFailsWith<IllegalArgumentException> {
                repository.save(
                    listOf(
                        DesktopPlaylist("one", "Favorit", 1L, emptyList()),
                        DesktopPlaylist("two", "favorit", 2L, emptyList()),
                    ),
                )
            }
            assertFailsWith<IllegalArgumentException> {
                repository.save(
                    listOf(
                        DesktopPlaylist(
                            "one",
                            "Favorit",
                            1L,
                            listOf(
                                DesktopSavedTrack(videoId = "same-video", title = "A", artist = "X", durationText = null, addedAtEpochMillis = 1L),
                                DesktopSavedTrack(videoId = "same-video", title = "B", artist = "Y", durationText = null, addedAtEpochMillis = 2L),
                            ),
                        ),
                    ),
                )
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
