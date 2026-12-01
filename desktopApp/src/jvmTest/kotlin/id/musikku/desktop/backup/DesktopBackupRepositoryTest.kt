package id.musikku.desktop.backup

import id.musikku.desktop.library.DesktopLibraryRepository
import id.musikku.desktop.download.OfflineLibraryRepository
import id.musikku.desktop.library.DesktopPlaylist
import id.musikku.desktop.library.DesktopSavedTrack
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DesktopBackupRepositoryTest {
    @Test
    fun backupAndRestoreRoundTripsLibraryAndManualCorrections() {
        val directory = Files.createTempDirectory("musikku-backup-roundtrip")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val manualFile = directory.resolve("data/spotify-manual-matches.json")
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
            val created = DesktopBackupRepository(libraryFile, manualFile).createBackup(backupFile)
            assertEquals(1, created.playlistCount)
            assertEquals(2, created.trackCount)
            assertEquals(1, created.manualCorrectionCount)

            repository.save(emptyList())
            Files.writeString(manualFile, """{"schemaVersion":1,"matches":[]}""")

            val restored = DesktopBackupRepository(libraryFile, manualFile).restoreBackup(backupFile)
            assertEquals(1, restored.playlistCount)
            assertEquals(2, restored.trackCount)
            assertEquals(1, restored.manualCorrectionCount)
            assertEquals(original, repository.load())
            assertTrue(Files.readString(manualFile).contains("spotify:track-1"))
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
    fun backupAndRestoreIncludesOfflineAudioBytes() {
        val directory = Files.createTempDirectory("musikku-backup-offline")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val manualFile = directory.resolve("data/spotify-manual-matches.json")
            val offlineDirectory = directory.resolve("data/OfflineMusic")
            DesktopLibraryRepository(libraryFile).save(emptyList())

            val source = directory.resolve("original-song.flac")
            val sourceBytes = byteArrayOf(11, 22, 33, 44, 55, 66)
            Files.write(source, sourceBytes)
            val offlineRepository = OfflineLibraryRepository(offlineDirectory)
            val imported = offlineRepository.importFiles(listOf(source)).added.single()
            Files.delete(source)

            val backup = directory.resolve("full-backup.zip")
            val backupRepository = DesktopBackupRepository(libraryFile, manualFile, offlineDirectory)
            val created = backupRepository.createBackup(backup)

            assertEquals(1, created.offlineTrackCount)
            assertEquals(sourceBytes.size.toLong(), created.offlineBytes)
            assertTrue(Files.size(backup) > sourceBytes.size)

            assertTrue(offlineRepository.remove(imported.id))
            assertTrue(offlineRepository.load().isEmpty())

            val restored = backupRepository.restoreBackup(backup)
            assertEquals(1, restored.offlineTrackCount)
            assertEquals(sourceBytes.size.toLong(), restored.offlineBytes)
            val restoredTrack = offlineRepository.load().single()
            assertEquals(imported.id, restoredTrack.id)
            assertEquals(sourceBytes.toList(), Files.readAllBytes(offlineRepository.fileFor(restoredTrack)).toList())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun legacyVersionOneBackupKeepsCurrentOfflineFiles() {
        val directory = Files.createTempDirectory("musikku-backup-legacy")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val manualFile = directory.resolve("data/spotify-manual-matches.json")
            val offlineDirectory = directory.resolve("data/OfflineMusic")
            DesktopLibraryRepository(libraryFile).save(emptyList())

            val source = directory.resolve("keep-me.mp3")
            Files.write(source, byteArrayOf(3, 1, 4, 1, 5))
            val offlineRepository = OfflineLibraryRepository(offlineDirectory)
            val offlineTrack = offlineRepository.importFiles(listOf(source)).added.single()
            val offlinePath = offlineRepository.fileFor(offlineTrack)

            val libraryBytes = Files.readAllBytes(libraryFile)
            val manualBytes = """{"schemaVersion":1,"matches":[]}""".toByteArray()
            val manifest = """{"backupVersion":1,"createdAtEpochMillis":1,"checksums":{"library.json":"%s","spotify-manual-matches.json":"%s"}}"""
                .format(sha256(libraryBytes), sha256(manualBytes))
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

            DesktopBackupRepository(libraryFile, manualFile, offlineDirectory).restoreBackup(backup)

            assertEquals(offlineTrack, offlineRepository.load().single())
            assertTrue(Files.exists(offlinePath))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsOfflineAudioChecksumMismatchWithoutReplacingCurrentCollection() {
        val directory = Files.createTempDirectory("musikku-backup-offline-corrupt")
        try {
            val libraryFile = directory.resolve("data/library.json")
            val manualFile = directory.resolve("data/spotify-manual-matches.json")
            val offlineDirectory = directory.resolve("data/OfflineMusic")
            DesktopLibraryRepository(libraryFile).save(emptyList())
            val source = directory.resolve("original.mp3")
            Files.write(source, byteArrayOf(1, 2, 3, 4, 5, 6))
            val offlineRepository = OfflineLibraryRepository(offlineDirectory)
            val current = offlineRepository.importFiles(listOf(source)).added.single()
            val backupRepository = DesktopBackupRepository(libraryFile, manualFile, offlineDirectory)
            val backup = directory.resolve("valid.zip")
            backupRepository.createBackup(backup)

            val corrupted = directory.resolve("corrupted.zip")
            ZipInputStream(Files.newInputStream(backup)).use { input ->
                ZipOutputStream(Files.newOutputStream(corrupted)).use { output ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        output.putNextEntry(ZipEntry(entry.name))
                        if (entry.name.startsWith("offline/") &&
                            entry.name != "offline/" + DesktopBackupRepository.OFFLINE_INDEX_FILE
                        ) {
                            output.write(byteArrayOf(99, 98, 97))
                        } else {
                            input.copyTo(output)
                        }
                        output.closeEntry()
                        input.closeEntry()
                    }
                }
            }

            assertFailsWith<IllegalArgumentException> {
                backupRepository.restoreBackup(corrupted)
            }
            assertEquals(current, offlineRepository.load().single())
            assertTrue(Files.exists(offlineRepository.fileFor(current)))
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

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
