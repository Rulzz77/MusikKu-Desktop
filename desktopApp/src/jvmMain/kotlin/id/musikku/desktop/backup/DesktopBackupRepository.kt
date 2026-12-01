package id.musikku.desktop.backup

import id.musikku.desktop.library.DesktopLibraryRepository
import id.musikku.desktop.library.DesktopPlaylist
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class DesktopBackupSummary(
    val playlistCount: Int,
    val trackCount: Int,
    val manualCorrectionCount: Int,
    val createdAtEpochMillis: Long,
)

class DesktopBackupRepository(
    private val libraryFile: Path = DesktopLibraryRepository.defaultStorageFile(),
    private val manualMatchesFile: Path = libraryFile.resolveSibling("spotify-manual-matches.json"),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun createBackup(destination: Path): DesktopBackupSummary {
        val temporaryDirectory = Files.createTempDirectory("musikku-backup-create")
        try {
            val libraryBytes = if (Files.exists(libraryFile)) {
                readBoundedFile(libraryFile, MAX_LIBRARY_BYTES)
            } else {
                val emptyLibrary = temporaryDirectory.resolve("empty-library.json")
                DesktopLibraryRepository(emptyLibrary).save(emptyList())
                readBoundedFile(emptyLibrary, MAX_LIBRARY_BYTES)
            }
            val manualBytes = if (Files.exists(manualMatchesFile)) {
                readBoundedFile(manualMatchesFile, MAX_MANUAL_BYTES)
            } else {
                EMPTY_MANUAL_MATCHES.toByteArray(StandardCharsets.UTF_8)
            }

            val playlists = validateLibrary(libraryBytes, temporaryDirectory.resolve("validate-library"))
            val manualCount = validateManualMatches(manualBytes)
            val createdAt = System.currentTimeMillis()
            val manifest = buildManifest(createdAt, libraryBytes, manualBytes)
            val destinationPath = destination.toAbsolutePath().normalize()
            val parent = destinationPath.parent ?: error("Lokasi backup tidak valid.")
            Files.createDirectories(parent)
            val temporaryZip = Files.createTempFile(parent, "musikku-backup-", ".tmp")
            try {
                ZipOutputStream(Files.newOutputStream(temporaryZip)).use { zip ->
                    writeEntry(zip, MANIFEST_FILE, manifest)
                    writeEntry(zip, LIBRARY_FILE, libraryBytes)
                    writeEntry(zip, MANUAL_FILE, manualBytes)
                }
                moveReplace(temporaryZip, destinationPath)
            } finally {
                Files.deleteIfExists(temporaryZip)
            }

            return DesktopBackupSummary(
                playlistCount = playlists.size,
                trackCount = playlists.sumOf { it.tracks.size },
                manualCorrectionCount = manualCount,
                createdAtEpochMillis = createdAt,
            )
        } finally {
            temporaryDirectory.toFile().deleteRecursively()
        }
    }

    /**
     * Validates every entry and payload before replacing user data.
     * If either final move fails, the previous files are put back.
     */
    fun restoreBackup(backupFile: Path): DesktopBackupSummary {
        require(Files.isRegularFile(backupFile) && Files.isReadable(backupFile)) {
            "File backup tidak dapat dibaca."
        }
        require(Files.size(backupFile) <= MAX_ARCHIVE_BYTES) {
            "Ukuran backup melebihi batas yang diizinkan."
        }

        val payloads = readArchive(backupFile)
        val manifestBytes = payloads[MANIFEST_FILE] ?: error("Manifest backup tidak ditemukan.")
        val libraryBytes = payloads[LIBRARY_FILE] ?: error("Data library tidak ditemukan di dalam backup.")
        val manualBytes = payloads[MANUAL_FILE] ?: error("Data koreksi Spotify tidak ditemukan di dalam backup.")
        val manifest = json.parseToJsonElement(String(manifestBytes, StandardCharsets.UTF_8)).jsonObject
        require(manifest.int("backupVersion") == BACKUP_VERSION) {
            "Versi backup MusikKu tidak didukung."
        }
        val checksums = manifest["checksums"]?.jsonObject
            ?: error("Checksum backup tidak lengkap.")
        require(checksums.string(LIBRARY_FILE) == sha256(libraryBytes)) {
            "Data library backup rusak atau berubah."
        }
        require(checksums.string(MANUAL_FILE) == sha256(manualBytes)) {
            "Data koreksi Spotify backup rusak atau berubah."
        }

        val temporaryDirectory = Files.createTempDirectory("musikku-backup-restore")
        try {
            val stagedLibrary = temporaryDirectory.resolve(LIBRARY_FILE)
            val stagedManual = temporaryDirectory.resolve(MANUAL_FILE)
            Files.write(stagedLibrary, libraryBytes)
            Files.write(stagedManual, manualBytes)
            val playlists = validateLibrary(libraryBytes, temporaryDirectory.resolve("validate-library"))
            val manualCount = validateManualMatches(manualBytes)

            val libraryParent = libraryFile.toAbsolutePath().normalize().parent
                ?: error("Lokasi library tidak valid.")
            val manualParent = manualMatchesFile.toAbsolutePath().normalize().parent
                ?: error("Lokasi koreksi Spotify tidak valid.")
            Files.createDirectories(libraryParent)
            Files.createDirectories(manualParent)

            val stagedLibraryTarget = Files.createTempFile(libraryParent, "library-restore-", ".tmp")
            val stagedManualTarget = Files.createTempFile(manualParent, "spotify-restore-", ".tmp")
            val oldLibrary = temporaryDirectory.resolve("old-library.json")
            val oldManual = temporaryDirectory.resolve("old-manual.json")
            val hadOldLibrary = Files.exists(libraryFile)
            val hadOldManual = Files.exists(manualMatchesFile)
            if (hadOldLibrary) Files.copy(libraryFile, oldLibrary, StandardCopyOption.REPLACE_EXISTING)
            if (hadOldManual) Files.copy(manualMatchesFile, oldManual, StandardCopyOption.REPLACE_EXISTING)

            try {
                Files.copy(stagedLibrary, stagedLibraryTarget, StandardCopyOption.REPLACE_EXISTING)
                Files.copy(stagedManual, stagedManualTarget, StandardCopyOption.REPLACE_EXISTING)
                moveReplace(stagedLibraryTarget, libraryFile)
                moveReplace(stagedManualTarget, manualMatchesFile)
            } catch (failure: Exception) {
                restorePrevious(libraryFile, oldLibrary, hadOldLibrary)
                restorePrevious(manualMatchesFile, oldManual, hadOldManual)
                throw IllegalStateException(
                    "Restore gagal. Data sebelumnya sudah dipulihkan: " + (failure.message ?: "kesalahan file"),
                    failure,
                )
            } finally {
                Files.deleteIfExists(stagedLibraryTarget)
                Files.deleteIfExists(stagedManualTarget)
            }

            return DesktopBackupSummary(
                playlistCount = playlists.size,
                trackCount = playlists.sumOf { it.tracks.size },
                manualCorrectionCount = manualCount,
                createdAtEpochMillis = manifest.long("createdAtEpochMillis") ?: 0L,
            )
        } finally {
            temporaryDirectory.toFile().deleteRecursively()
        }
    }

    private fun readArchive(backupFile: Path): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        var totalBytes = 0L
        ZipInputStream(Files.newInputStream(backupFile)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory) { "Folder tidak diperbolehkan di dalam backup." }
                require(entry.name in ALLOWED_FILES) { "Isi backup tidak dikenal: " + entry.name }
                require(!entry.name.startsWith("/") && !entry.name.contains("..") && !entry.name.contains('\\')) {
                    "Path backup tidak aman."
                }
                require(!entries.containsKey(entry.name)) { "File backup duplikat: " + entry.name }
                val limit = when (entry.name) {
                    MANIFEST_FILE -> MAX_MANIFEST_BYTES
                    LIBRARY_FILE -> MAX_LIBRARY_BYTES
                    else -> MAX_MANUAL_BYTES
                }
                val bytes = readEntryBounded(zip, limit)
                totalBytes += bytes.size
                require(totalBytes <= MAX_ARCHIVE_PAYLOAD_BYTES) { "Konten backup terlalu besar." }
                entries[entry.name] = bytes
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun validateLibrary(
        bytes: ByteArray,
        directory: Path,
    ): List<DesktopPlaylist> {
        Files.createDirectories(directory)
        val file = directory.resolve(LIBRARY_FILE)
        Files.write(file, bytes)
        val repository = DesktopLibraryRepository(file)
        val playlists = repository.load()
        repository.save(playlists)
        return playlists
    }

    private fun validateManualMatches(bytes: ByteArray): Int {
        val root = json.parseToJsonElement(String(bytes, StandardCharsets.UTF_8)).jsonObject
        require(root.int("schemaVersion") == 1) {
            "Versi data koreksi Spotify tidak didukung."
        }
        val matches = root["matches"] as? JsonArray
            ?: error("Daftar koreksi Spotify tidak valid.")
        val keys = HashSet<String>()
        matches.forEach { element ->
            val item = element.jsonObject
            val key = item.string("key")?.takeIf(String::isNotBlank)
                ?: error("Key koreksi Spotify tidak valid.")
            val videoId = item.string("videoId")?.takeIf(String::isNotBlank)
                ?: error("ID video koreksi Spotify tidak valid.")
            require(keys.add(key)) { "Koreksi Spotify duplikat ditemukan." }
            require(item.string("title")?.isNotBlank() == true) { "Judul koreksi Spotify kosong." }
            require(item.string("artist")?.isNotBlank() == true) { "Artis koreksi Spotify kosong." }
            require(videoId.length <= 128) { "ID video koreksi Spotify terlalu panjang." }
        }
        return matches.size
    }

    private fun buildManifest(createdAt: Long, library: ByteArray, manual: ByteArray): ByteArray {
        val manifest = buildJsonObject {
            put("backupVersion", JsonPrimitive(BACKUP_VERSION))
            put("createdAtEpochMillis", JsonPrimitive(createdAt))
            put(
                "checksums",
                buildJsonObject {
                    put(LIBRARY_FILE, JsonPrimitive(sha256(library)))
                    put(MANUAL_FILE, JsonPrimitive(sha256(manual)))
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), manifest).toByteArray(StandardCharsets.UTF_8)
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun readEntryBounded(input: ZipInputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            require(output.size().toLong() + read <= maxBytes) { "File backup terlalu besar." }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun readBoundedFile(path: Path, maxBytes: Long): ByteArray {
        require(Files.size(path) <= maxBytes) { "File data terlalu besar untuk dicadangkan." }
        return Files.readAllBytes(path)
    }

    private fun restorePrevious(target: Path, previous: Path, existed: Boolean) {
        if (existed && Files.exists(previous)) {
            val temporary = target.resolveSibling(target.fileName.toString() + ".rollback")
            Files.copy(previous, temporary, StandardCopyOption.REPLACE_EXISTING)
            moveReplace(temporary, target)
        } else {
            Files.deleteIfExists(target)
        }
    }

    private fun moveReplace(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    companion object {
        const val MANIFEST_FILE = "manifest.json"
        const val LIBRARY_FILE = "library.json"
        const val MANUAL_FILE = "spotify-manual-matches.json"
        private const val BACKUP_VERSION = 1
        private const val MAX_MANIFEST_BYTES = 64L * 1024L
        private const val MAX_LIBRARY_BYTES = 16L * 1024L * 1024L
        private const val MAX_MANUAL_BYTES = 4L * 1024L * 1024L
        private const val MAX_ARCHIVE_BYTES = 24L * 1024L * 1024L
        private const val MAX_ARCHIVE_PAYLOAD_BYTES = 20L * 1024L * 1024L
        private val ALLOWED_FILES = setOf(MANIFEST_FILE, LIBRARY_FILE, MANUAL_FILE)
        private const val EMPTY_MANUAL_MATCHES = """{"schemaVersion":1,"matches":[]}"""
    }
}
