package id.musikku.desktop.backup

import id.musikku.desktop.download.OfflineLibraryRepository
import id.musikku.desktop.download.OfflineTrack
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
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class DesktopBackupSummary(
    val playlistCount: Int,
    val trackCount: Int,
    val manualCorrectionCount: Int,
    val createdAtEpochMillis: Long,
    val offlineTrackCount: Int = 0,
    val offlineBytes: Long = 0L,
)

class DesktopBackupRepository(
    private val libraryFile: Path = DesktopLibraryRepository.defaultStorageFile(),
    private val manualMatchesFile: Path = libraryFile.resolveSibling("spotify-manual-matches.json"),
    private val offlineDirectory: Path = libraryFile.toAbsolutePath().normalize().parent.resolve("OfflineMusic"),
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
            val offlineRepository = OfflineLibraryRepository(offlineDirectory)
            val offlineTracks = offlineRepository.load()
            val offlineIndexBytes = if (Files.exists(offlineRepository.metadataFile)) {
                readBoundedFile(offlineRepository.metadataFile, MAX_OFFLINE_INDEX_BYTES)
            } else {
                EMPTY_OFFLINE_INDEX.toByteArray(StandardCharsets.UTF_8)
            }
            val offlineBytes = validateOfflineFiles(offlineRepository, offlineTracks)
            val offlineArchive = temporaryDirectory.resolve(OFFLINE_ARCHIVE_FILE)
            createOfflineArchive(offlineArchive, offlineIndexBytes, offlineRepository, offlineTracks)
            require(Files.size(offlineArchive) <= MAX_OFFLINE_ARCHIVE_BYTES) {
                "Koleksi Offline terlalu besar untuk dicadangkan dalam satu arsip."
            }

            val createdAt = System.currentTimeMillis()
            val manifest = buildManifest(
                createdAt,
                BACKUP_VERSION,
                mapOf(
                    LIBRARY_FILE to sha256(libraryBytes),
                    MANUAL_FILE to sha256(manualBytes),
                    OFFLINE_ARCHIVE_FILE to sha256(offlineArchive),
                ),
            )
            val destinationPath = destination.toAbsolutePath().normalize()
            val parent = destinationPath.parent ?: error("Lokasi backup tidak valid.")
            Files.createDirectories(parent)
            val temporaryZip = Files.createTempFile(parent, "musikku-backup-", ".tmp")
            try {
                ZipOutputStream(Files.newOutputStream(temporaryZip)).use { zip ->
                    writeEntry(zip, MANIFEST_FILE, manifest)
                    writeEntry(zip, LIBRARY_FILE, libraryBytes)
                    writeEntry(zip, MANUAL_FILE, manualBytes)
                    writeFileEntry(zip, OFFLINE_ARCHIVE_FILE, offlineArchive)
                }
                require(Files.size(temporaryZip) <= MAX_ARCHIVE_BYTES) {
                    "Ukuran backup melebihi batas 12 GB."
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
                offlineTrackCount = offlineTracks.size,
                offlineBytes = offlineBytes,
            )
        } finally {
            temporaryDirectory.toFile().deleteRecursively()
        }
    }

    /**
     * V1 archives remain readable. V2 archives additionally contain a nested
     * OfflineMusic archive. Every payload is staged and checked before any
     * current library, correction file or offline folder is replaced.
     */
    fun restoreBackup(backupFile: Path): DesktopBackupSummary {
        require(Files.isRegularFile(backupFile) && Files.isReadable(backupFile)) {
            "File backup tidak dapat dibaca."
        }
        require(Files.size(backupFile) <= MAX_ARCHIVE_BYTES) {
            "Ukuran backup melebihi batas 12 GB."
        }

        val temporaryDirectory = Files.createTempDirectory("musikku-backup-restore")
        var stagedOfflineAtTarget: Path? = null
        try {
            val outer = readOuterArchive(backupFile, temporaryDirectory)
            val manifestBytes = outer.bytes[MANIFEST_FILE] ?: error("Manifest backup tidak ditemukan.")
            val libraryBytes = outer.bytes[LIBRARY_FILE] ?: error("Data library tidak ditemukan di dalam backup.")
            val manualBytes = outer.bytes[MANUAL_FILE] ?: error("Data koreksi Spotify tidak ditemukan di dalam backup.")
            val manifest = json.parseToJsonElement(String(manifestBytes, StandardCharsets.UTF_8)).jsonObject
            val backupVersion = manifest.int("backupVersion")
            require(backupVersion == LEGACY_BACKUP_VERSION || backupVersion == BACKUP_VERSION) {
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

            val playlists = validateLibrary(libraryBytes, temporaryDirectory.resolve("validate-library"))
            val manualCount = validateManualMatches(manualBytes)
            var offlineTrackCount = 0
            var offlineBytes = 0L
            var stagedOffline: Path? = null

            if (backupVersion == LEGACY_BACKUP_VERSION) {
                val existingOffline = OfflineLibraryRepository(offlineDirectory).summary()
                offlineTrackCount = existingOffline.trackCount
                offlineBytes = existingOffline.totalBytes
            }

            if (backupVersion == BACKUP_VERSION) {
                val offlineArchive = outer.offlineArchive
                    ?: error("Arsip audio OfflineMusic tidak ditemukan.")
                require(checksums.string(OFFLINE_ARCHIVE_FILE) == sha256(offlineArchive)) {
                    "Arsip audio OfflineMusic rusak atau berubah."
                }

                val offlineParent = offlineDirectory.toAbsolutePath().normalize().parent
                    ?: error("Lokasi folder OfflineMusic tidak valid.")
                Files.createDirectories(offlineParent)
                stagedOfflineAtTarget = Files.createTempDirectory(offlineParent, ".MusikKu-offline-restore-")
                val summary = extractOfflineArchive(offlineArchive, stagedOfflineAtTarget!!)
                offlineTrackCount = summary.first
                offlineBytes = summary.second
                stagedOffline = stagedOfflineAtTarget
            } else {
                require(outer.offlineArchive == null) {
                    "Backup versi lama berisi data offline yang tidak dikenal."
                }
            }

            val libraryParent = libraryFile.toAbsolutePath().normalize().parent
                ?: error("Lokasi library tidak valid.")
            val manualParent = manualMatchesFile.toAbsolutePath().normalize().parent
                ?: error("Lokasi koreksi Spotify tidak valid.")
            Files.createDirectories(libraryParent)
            Files.createDirectories(manualParent)

            val stagedLibrarySource = temporaryDirectory.resolve("library-restore-source.json")
            val stagedManualSource = temporaryDirectory.resolve("manual-restore-source.json")
            Files.write(stagedLibrarySource, libraryBytes)
            Files.write(stagedManualSource, manualBytes)
            val stagedLibraryTarget = Files.createTempFile(libraryParent, "library-restore-", ".tmp")
            val stagedManualTarget = Files.createTempFile(manualParent, "spotify-restore-", ".tmp")
            val oldLibrary = temporaryDirectory.resolve("old-library.json")
            val oldManual = temporaryDirectory.resolve("old-manual.json")
            val hadOldLibrary = Files.exists(libraryFile)
            val hadOldManual = Files.exists(manualMatchesFile)
            if (hadOldLibrary) Files.copy(libraryFile, oldLibrary, StandardCopyOption.REPLACE_EXISTING)
            if (hadOldManual) Files.copy(manualMatchesFile, oldManual, StandardCopyOption.REPLACE_EXISTING)

            val offlineTarget = offlineDirectory.toAbsolutePath().normalize()
            val oldOffline = offlineTarget.resolveSibling(
                offlineTarget.fileName.toString() + ".rollback-" + UUID.randomUUID(),
            )
            var oldOfflineMoved = false
            var newOfflineMoved = false

            try {
                Files.copy(stagedLibrarySource, stagedLibraryTarget, StandardCopyOption.REPLACE_EXISTING)
                Files.copy(stagedManualSource, stagedManualTarget, StandardCopyOption.REPLACE_EXISTING)

                if (stagedOffline != null) {
                    if (Files.exists(offlineTarget)) {
                        moveDirectory(offlineTarget, oldOffline)
                        oldOfflineMoved = true
                    }
                    moveDirectory(stagedOffline, offlineTarget)
                    newOfflineMoved = true
                    stagedOfflineAtTarget = null
                }

                moveReplace(stagedLibraryTarget, libraryFile)
                moveReplace(stagedManualTarget, manualMatchesFile)
            } catch (failure: Exception) {
                runCatching { restorePrevious(libraryFile, oldLibrary, hadOldLibrary) }
                runCatching { restorePrevious(manualMatchesFile, oldManual, hadOldManual) }
                if (newOfflineMoved) runCatching { offlineTarget.toFile().deleteRecursively() }
                if (oldOfflineMoved && Files.exists(oldOffline)) {
                    runCatching { moveDirectory(oldOffline, offlineTarget) }
                }
                throw IllegalStateException(
                    "Restore gagal. Data sebelumnya sudah dipulihkan: " + (failure.message ?: "kesalahan file"),
                    failure,
                )
            } finally {
                Files.deleteIfExists(stagedLibraryTarget)
                Files.deleteIfExists(stagedManualTarget)
            }

            if (oldOfflineMoved) oldOffline.toFile().deleteRecursively()
            return DesktopBackupSummary(
                playlistCount = playlists.size,
                trackCount = playlists.sumOf { it.tracks.size },
                manualCorrectionCount = manualCount,
                createdAtEpochMillis = manifest.long("createdAtEpochMillis") ?: 0L,
                offlineTrackCount = offlineTrackCount,
                offlineBytes = offlineBytes,
            )
        } finally {
            stagedOfflineAtTarget?.toFile()?.deleteRecursively()
            temporaryDirectory.toFile().deleteRecursively()
        }
    }

    private data class OuterArchive(
        val bytes: Map<String, ByteArray>,
        val offlineArchive: Path?,
    )

    private fun readOuterArchive(backupFile: Path, temporaryDirectory: Path): OuterArchive {
        val entries = linkedMapOf<String, ByteArray>()
        var offlineArchive: Path? = null
        val seen = HashSet<String>()
        ZipInputStream(Files.newInputStream(backupFile)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory) { "Folder tidak diperbolehkan di dalam backup." }
                require(!entry.name.startsWith("/") && !entry.name.contains("..") && !entry.name.contains('\\')) {
                    "Path backup tidak aman."
                }
                require(seen.add(entry.name)) { "File backup duplikat: " + entry.name }
                when (entry.name) {
                    MANIFEST_FILE -> entries[entry.name] = readEntryBounded(zip, MAX_MANIFEST_BYTES)
                    LIBRARY_FILE -> entries[entry.name] = readEntryBounded(zip, MAX_LIBRARY_BYTES)
                    MANUAL_FILE -> entries[entry.name] = readEntryBounded(zip, MAX_MANUAL_BYTES)
                    OFFLINE_ARCHIVE_FILE -> {
                        val target = temporaryDirectory.resolve(OFFLINE_ARCHIVE_FILE)
                        copyEntryBounded(zip, target, MAX_OFFLINE_ARCHIVE_BYTES)
                        offlineArchive = target
                    }
                    else -> error("Isi backup tidak dikenal: " + entry.name)
                }
                zip.closeEntry()
            }
        }
        return OuterArchive(entries, offlineArchive)
    }

    private fun createOfflineArchive(
        destination: Path,
        indexBytes: ByteArray,
        repository: OfflineLibraryRepository,
        tracks: List<OfflineTrack>,
    ) {
        ZipOutputStream(Files.newOutputStream(destination)).use { zip ->
            writeEntry(zip, OFFLINE_INDEX_FILE, indexBytes)
            tracks.forEach { track ->
                val source = repository.fileFor(track)
                require(Files.size(source) == track.sizeBytes && sha256(source) == track.sha256) {
                    "File offline '" + track.title + "' berubah atau rusak; backup dibatalkan."
                }
                require(isSafeOfflineFileName(track.relativePath)) {
                    "Nama file offline tidak aman untuk backup."
                }
                writeFileEntry(zip, track.relativePath, source)
            }
        }
    }

    private fun extractOfflineArchive(
        source: Path,
        destinationRoot: Path,
    ): Pair<Int, Long> {
        val seen = HashSet<String>()
        var totalBytes = 0L
        var indexFound = false
        ZipInputStream(Files.newInputStream(source)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory) { "Folder tidak diperbolehkan di dalam arsip OfflineMusic." }
                require(!entry.name.startsWith("/") && !entry.name.contains("..") && !entry.name.contains('\\')) {
                    "Path file offline di backup tidak aman."
                }
                require(seen.add(entry.name)) { "File offline duplikat ditemukan di backup." }
                when (entry.name) {
                    OFFLINE_INDEX_FILE -> {
                        val bytes = readEntryBounded(zip, MAX_OFFLINE_INDEX_BYTES)
                        Files.write(destinationRoot.resolve(OFFLINE_INDEX_FILE), bytes)
                        indexFound = true
                    }
                    else -> {
                        require(isSafeOfflineFileName(entry.name)) {
                            "Nama file audio di backup tidak valid: " + entry.name
                        }
                        val target = destinationRoot.resolve(entry.name).normalize()
                        require(target.parent == destinationRoot.normalize()) {
                            "Path audio di backup keluar dari folder OfflineMusic."
                        }
                        val copied = copyEntryBounded(zip, target, MAX_TRACK_BYTES)
                        totalBytes += copied
                        require(totalBytes <= MAX_TOTAL_OFFLINE_BYTES) {
                            "Total audio offline di backup melebihi batas 10 GB."
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        require(indexFound) { "Index koleksi OfflineMusic tidak ditemukan di backup." }

        val repository = OfflineLibraryRepository(destinationRoot)
        val tracks = repository.load()
        val expectedFiles = tracks.mapTo(mutableSetOf()) { it.relativePath }
        val archivedFiles = seen - OFFLINE_INDEX_FILE
        require(expectedFiles == archivedFiles) {
            "Isi arsip OfflineMusic tidak sesuai dengan index koleksi."
        }
        tracks.forEach { track ->
            val file = repository.fileFor(track)
            require(Files.size(file) == track.sizeBytes && sha256(file) == track.sha256) {
                "File offline '" + track.title + "' gagal pemeriksaan checksum."
            }
        }
        return tracks.size to totalBytes
    }

    private fun validateOfflineFiles(
        repository: OfflineLibraryRepository,
        tracks: List<OfflineTrack>,
    ): Long {
        var total = 0L
        tracks.forEach { track ->
            val file = repository.fileFor(track)
            require(Files.size(file) == track.sizeBytes && sha256(file) == track.sha256) {
                "File offline '" + track.title + "' berubah atau rusak."
            }
            total += track.sizeBytes
            require(total <= MAX_TOTAL_OFFLINE_BYTES) {
                "Total koleksi OfflineMusic melebihi batas backup 10 GB."
            }
        }
        return total
    }

    private fun validateLibrary(bytes: ByteArray, directory: Path): List<DesktopPlaylist> {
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

    private fun buildManifest(createdAt: Long, version: Int, checksums: Map<String, String>): ByteArray {
        val manifest = buildJsonObject {
            put("backupVersion", JsonPrimitive(version))
            put("createdAtEpochMillis", JsonPrimitive(createdAt))
            put(
                "checksums",
                buildJsonObject {
                    checksums.forEach { (name, checksum) -> put(name, JsonPrimitive(checksum)) }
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

    private fun writeFileEntry(zip: ZipOutputStream, name: String, file: Path) {
        zip.putNextEntry(ZipEntry(name))
        Files.newInputStream(file).use { input -> input.copyTo(zip, DEFAULT_BUFFER_SIZE * 16) }
        zip.closeEntry()
    }

    private fun readEntryBounded(input: InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "File backup terlalu besar." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun copyEntryBounded(input: InputStream, destination: Path, maxBytes: Long): Long {
        var total = 0L
        Files.newOutputStream(destination).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= maxBytes) { "File backup terlalu besar." }
                output.write(buffer, 0, count)
            }
        }
        return total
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

    private fun moveDirectory(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target)
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isSafeOfflineFileName(name: String): Boolean =
        name.length <= 64 &&
            OFFLINE_FILE_NAME_PATTERN.matches(name) &&
            !name.contains('/') &&
            !name.contains('\\') &&
            name != OFFLINE_INDEX_FILE

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    companion object {
        const val MANIFEST_FILE = "manifest.json"
        const val LIBRARY_FILE = "library.json"
        const val MANUAL_FILE = "spotify-manual-matches.json"
        const val OFFLINE_ARCHIVE_FILE = "offline-library.zip"
        private const val OFFLINE_INDEX_FILE = "offline-library.json"
        private const val LEGACY_BACKUP_VERSION = 1
        private const val BACKUP_VERSION = 2
        private const val MAX_MANIFEST_BYTES = 64L * 1024L
        private const val MAX_LIBRARY_BYTES = 16L * 1024L * 1024L
        private const val MAX_MANUAL_BYTES = 4L * 1024L * 1024L
        private const val MAX_OFFLINE_INDEX_BYTES = 8L * 1024L * 1024L
        private const val MAX_TRACK_BYTES = 1L * 1024L * 1024L * 1024L
        private const val MAX_TOTAL_OFFLINE_BYTES = 10L * 1024L * 1024L * 1024L
        private const val MAX_OFFLINE_ARCHIVE_BYTES = 10L * 1024L * 1024L * 1024L + MAX_OFFLINE_INDEX_BYTES
        private const val MAX_ARCHIVE_BYTES = 12L * 1024L * 1024L * 1024L
        private val OFFLINE_FILE_NAME_PATTERN = Regex("[0-9a-fA-F-]{36}\\.[a-zA-Z0-9]{1,8}")
        private const val EMPTY_MANUAL_MATCHES = """{"schemaVersion":1,"matches":[]}"""
        private const val EMPTY_OFFLINE_INDEX = """{"schemaVersion":1,"tracks":[]}"""
    }
}
