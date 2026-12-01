package id.musikku.desktop.backup

import id.musikku.desktop.download.OfflineLibraryRepository
import id.musikku.desktop.library.DesktopLibraryRepository
import id.musikku.desktop.library.DesktopPlaylist
import id.musikku.desktop.library.DesktopSavedTrack
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DesktopBackupRepositoryTest {
    private fun sha256ForTest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun backupAndRestoreRoundTripsLibraryAndManualCorrections() {
        val directory = Files.createTempDirectory("musikku-backup-roundtrip")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val manualFile = directory.resolve("data/spotify-manual-matches.json")
            val offlineDirectory = directory.resolve("data/OfflineMusic")
            val offlineSource = directory.resolve("source-song.flac")
            val originalAudio = byteArrayOf(3, 7, 11, 19, 23, 29)
            Files.write(offlineSource, originalAudio)
            val offlineRepository = OfflineLibraryRepository(offlineDirectory)
            val offlineTrack = offlineRepository.importFiles(listOf(offlineSource)).added.single()
            val repository = DesktopLibraryRepository(libraryFile)
            val original = listOf(
                DesktopPlaylist(
                    id = "favorites",
                    name = "Favorit",
                    createdAtEpochMillis = 100L,
                    tracks = listOf(
                        DesktopSavedTrack(
                            videoId = "abcdefghijk",
                            title = "YouTube song",
                            artist = "Singer",
                            durationText = "3:00",
                            addedAtEpochMillis = 101L,
                        ),
                        DesktopSavedTrack(
                            localPath = "C:\\\\Music\\\\local.flac",
                            title = "Local song",
                            artist = "File lokal",
                            durationText = null,
                            addedAtEpochMillis = 102L,
                        ),
                    ),
                ),
            )
            repository.save(original)
            Files.createDirectories(manualFile.parent)
            Files.writeString(
                manualFile,
                """{"schemaVersion":1,"matches":[{"key":"spotify:track-1","videoId":"abcdefghijk","title":"Manual song","artist":"Singer","thumbnailUrl":null,"durationText":"3:00"}]}""",
                StandardCharsets.UTF_8,
            )

            val backupFile = directory.resolve("backup.musikku.zip")
            val backupRepository = DesktopBackupRepository(libraryFile, manualFile, offlineDirectory)
            val created = backupRepository.createBackup(backupFile)
            assertEquals(1, created.playlistCount)
            assertEquals(2, created.trackCount)
            assertEquals(1, created.manualCorrectionCount)
            assertEquals(1, created.offlineTrackCount)
            assertEquals(originalAudio.size.toLong(), created.offlineBytes)

            repository.save(emptyList())
            Files.writeString(manualFile, """{"schemaVersion":1,"matches":[]}""")
            assertTrue(offlineRepository.remove(offlineTrack.id))
            assertTrue(offlineRepository.load().isEmpty())

            val restored = backupRepository.restoreBackup(backupFile)
            assertEquals(1, restored.playlistCount)
            assertEquals(2, restored.trackCount)
            assertEquals(1, restored.manualCorrectionCount)
            assertEquals(1, restored.offlineTrackCount)
            assertEquals(originalAudio.size.toLong(), restored.offlineBytes)
            assertEquals(original, repository.load())
            assertTrue(Files.readString(manualFile).contains("spotify:track-1"))
            val restoredOffline = offlineRepository.load().single()
            assertTrue(Files.readAllBytes(offlineRepository.fileFor(restoredOffline)).contentEquals(originalAudio))
            assertTrue(Files.exists(offlineSource))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun restoresLegacyV1AndPreservesExistingOfflineFolder() {
        val directory = Files.createTempDirectory("musikku-backup-v1")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val manualFile = directory.resolve("data/spotify-manual-matches.json")
            val offlineDirectory = directory.resolve("data/OfflineMusic")
            val existing = listOf(DesktopPlaylist("current", "Current", 1L, emptyList()))
            DesktopLibraryRepository(libraryFile).save(existing)

            val source = directory.resolve("kept-offline.mp3")
            val sourceBytes = byteArrayOf(9, 8, 7, 6)
            Files.write(source, sourceBytes)
            val offlineRepository = OfflineLibraryRepository(offlineDirectory)
            val offlineTrack = offlineRepository.importFiles(listOf(source)).added.single()

            val libraryBytes = """{"schemaVersion":1,"playlists":[]}""".toByteArray()
            val manualBytes = """{"schemaVersion":1,"matches":[]}""".toByteArray()
            val libraryHash = sha256ForTest(libraryBytes)
            val manualHash = sha256ForTest(manualBytes)
            val manifest = """{"backupVersion":1,"createdAtEpochMillis":123,"checksums":{"library.json":"$libraryHash","spotify-manual-matches.json":"$manualHash"}}"""

            val backup = directory.resolve("legacy-v1.zip")
            ZipOutputStream(Files.newOutputStream(backup)).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest.toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("library.json"))
                zip.write(libraryBytes)
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("spotify-manual-matches.json"))
                zip.write(manualBytes)
                zip.closeEntry()
            }

            val summary = DesktopBackupRepository(libraryFile, manualFile, offlineDirectory).restoreBackup(backup)

            assertTrue(DesktopLibraryRepository(libraryFile).load().isEmpty())
            assertEquals(1, summary.offlineTrackCount)
            assertEquals(sourceBytes.size.toLong(), summary.offlineBytes)
            val restored = offlineRepository.load().single()
            assertEquals(offlineTrack.id, restored.id)
            assertTrue(Files.readAllBytes(offlineRepository.fileFor(restored)).contentEquals(sourceBytes))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsPathTraversalEntryWithoutChangingCurrentLibrary() {
        val directory = Files.createTempDirectory("musikku-backup-slip")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val repository = DesktopLibraryRepository(libraryFile)
            val original = listOf(DesktopPlaylist("one", "One", 1L, emptyList()))
            repository.save(original)
            val malicious = directory.resolve("malicious.zip")
            ZipOutputStream(Files.newOutputStream(malicious)).use { zip ->
                zip.putNextEntry(ZipEntry("../library.json"))
                zip.write("""{"schemaVersion":1,"playlists":[]}""".toByteArray())
                zip.closeEntry()
            }

            assertFailsWith<IllegalArgumentException> {
                DesktopBackupRepository(libraryFile).restoreBackup(malicious)
            }
            assertEquals(original, repository.load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsChecksumMismatchWithoutChangingCurrentLibrary() {
        val directory = Files.createTempDirectory("musikku-backup-checksum")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val repository = DesktopLibraryRepository(libraryFile)
            val original = listOf(DesktopPlaylist("current", "Current", 1L, emptyList()))
            repository.save(original)

            val invalid = directory.resolve("checksum-mismatch.zip")
            ZipOutputStream(Files.newOutputStream(invalid)).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(
                    """{"backupVersion":1,"createdAtEpochMillis":1,"checksums":{"library.json":"bad","spotify-manual-matches.json":"bad"}}"""
                        .toByteArray(),
                )
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("library.json"))
                zip.write("""{"schemaVersion":1,"playlists":[]}""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("spotify-manual-matches.json"))
                zip.write("""{"schemaVersion":1,"matches":[]}""".toByteArray())
                zip.closeEntry()
            }

            assertFailsWith<IllegalArgumentException> {
                DesktopBackupRepository(libraryFile).restoreBackup(invalid)
            }
            assertEquals(original, repository.load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsUnsupportedBackupBeforeReplacingExistingData() {
        val directory = Files.createTempDirectory("musikku-backup-invalid")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val repository = DesktopLibraryRepository(libraryFile)
            val original = listOf(DesktopPlaylist("one", "One", 1L, emptyList()))
            repository.save(original)

            val invalid = directory.resolve("bad.zip")
            ZipOutputStream(Files.newOutputStream(invalid)).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write("""{"backupVersion":99,"createdAtEpochMillis":1,"checksums":{}}""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("library.json"))
                zip.write("""{"schemaVersion":1,"playlists":[]}""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("spotify-manual-matches.json"))
                zip.write("""{"schemaVersion":1,"matches":[]}""".toByteArray())
                zip.closeEntry()
            }

            assertFailsWith<IllegalArgumentException> {
                DesktopBackupRepository(libraryFile).restoreBackup(invalid)
            }
            assertEquals(original, repository.load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
