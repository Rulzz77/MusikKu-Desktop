package id.musikku.desktop.download

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfflineLibraryRepositoryTest {
    @Test
    fun importsCopiesAndDeduplicatesByContent() {
        val directory = Files.createTempDirectory("musikku-offline-import")
        try {
            val sourceA = directory.resolve("first-song.mp3")
            val sourceB = directory.resolve("renamed-song.mp3")
            val unsupported = directory.resolve("notes.txt")
            Files.write(sourceA, byteArrayOf(1, 2, 3, 4, 5))
            Files.write(sourceB, byteArrayOf(1, 2, 3, 4, 5))
            Files.writeString(unsupported, "not audio")

            val repository = OfflineLibraryRepository(directory.resolve("offline"))
            val result = repository.importFiles(listOf(sourceA, sourceB, unsupported))

            assertEquals(1, result.added.size)
            assertEquals(1, result.duplicatesSkipped)
            assertEquals(1, result.rejected)
            assertTrue(Files.exists(repository.fileFor(result.added.single())))
            assertEquals(5L, repository.summary().totalBytes)
            assertEquals("first-song", repository.load().single().title)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun removingManagedCopyKeepsOriginalSourceFile() {
        val directory = Files.createTempDirectory("musikku-offline-remove")
        try {
            val source = directory.resolve("source.flac")
            Files.write(source, byteArrayOf(7, 8, 9))
            val repository = OfflineLibraryRepository(directory.resolve("offline"))
            val added = repository.importFiles(listOf(source)).added.single()
            val managed = repository.fileFor(added)

            assertTrue(Files.exists(source))
            assertTrue(Files.exists(managed))
            assertTrue(repository.remove(added.id))
            assertTrue(Files.exists(source))
            assertFalse(Files.exists(managed))
            assertTrue(repository.load().isEmpty())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun persistsAcrossRepositoryInstancesAndRejectsPathTraversal() {
        val directory = Files.createTempDirectory("musikku-offline-persist")
        try {
            val root = directory.resolve("offline")
            val source = directory.resolve("song.ogg")
            Files.write(source, byteArrayOf(10, 11, 12))
            val first = OfflineLibraryRepository(root)
            val item = first.importFiles(listOf(source)).added.single()

            val second = OfflineLibraryRepository(root)
            assertEquals(item, second.load().single())
            val malicious = """{"schemaVersion":1,"tracks":[{"id":"bad","relativePath":"../outside.mp3","title":"Bad","artist":"X","sizeBytes":1,"sha256":"0000000000000000000000000000000000000000000000000000000000000000","importedAtEpochMillis":1}]}"""
            Files.writeString(second.metadataFile, malicious)

            assertFailsWith<IllegalArgumentException> { second.load() }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
