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
            require(offlineTracks.size <= MAX_OFFLINE_TRACKS) {
                "Jumlah file offline melebihi batas backup."
            }
            val offlineIndexBytes = if (Files.exists(offlineRepository.metadataFile)) {
                readBoundedFile(offlineRepository.metadataFile, MAX_OFFLINE_INDEX_BYTES)
            } else {
                EMPTY_OFFLINE_INDEX.toByteArray(StandardCharsets.UTF_8)
            }
            val offlineBytes = validateOfflineFiles(offlineRepository, offlineTracks)
            val checksums = linkedMapOf(
                LIBRARY_FILE to sha256(libraryBytes),
                MANUAL_FILE to sha256(manualBytes),
                OFFLINE_INDEX_ENTRY to sha256(offlineIndexBytes),
            )
            offlineTracks.forEach { track ->
                checksums[offlineEntry(track)] = track.sha256
            }

            val createdAt = System.currentTimeMillis()
            val manifest = buildManifest(createdAt, checksums)
            val destinationPath = destination.toAbsolutePath().normalize()
            val parent = destinationPath.parent ?: error("Lokasi backup tidak valid.")
            Files.createDirectories(parent)
            val temporaryZip = Files.createTempFile(parent, "musikku-backup-", ".tmp")
            try {
                ZipOutputStream(Files.newOutputStream(temporaryZip)).use { zip ->
                    writeEntry(zip, MANIFEST_FILE, manifest)
                    writeEntry(zip, LIBRARY_FILE, libraryBytes)
                    writeEntry(zip, MANUAL_FILE, manualBytes)
                    writeEntry(zip, OFFLINE_INDEX_ENTRY, offlineIndexBytes)
                    offlineTracks.forEach { track ->
                        val source = offlineRepository.fileFor(track)
                        writeFileEntry(zip, offlineEntry(track), source, track.sizeBytes, track.sha256)
                    }
                }
                require(Files.size(temporaryZip) <= MAX_ARCHIVE_BYTES) {
                    "Ukuran backup melebihi batas 8 GB."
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
     * Version 2 restores the app-managed OfflineMusic folder as well as metadata.
     * Version 1 archives remain readable and leave the current OfflineMusic folder
     * untouched because those older archives never contained audio payloads.
     */
    fun restoreBackup(backupFile: Path): DesktopBackupSummary {
        require(Files.isRegularFile(backupFile) && Files.isReadable(backupFile)) {
            "File backup tidak dapat dibaca."
        }
        require(Files.size(backupFile) <= MAX_ARCHIVE_BYTES) {
            "Ukuran backup melebihi batas 8 GB."
        }

        val offlineTarget = offlineDirectory.toAbsolutePath().normalize()
        val offlineParent = offlineTarget.parent ?: error("Lokasi koleksi offline tidak valid.")
        Files.createDirectories(offlineParent)
        val temporaryDirectory = Files.createTempDirectory(offlineParent, "musikku-backup-restore-")
        val stagedOffline = temporaryDirectory.resolve("offline-stage")
        Files.createDirectories(stagedOffline)
        val oldOffline = temporaryDirectory.resolve("old-offline")
        try {
            val archive = readArchive(backupFile, stagedOffline)
            val manifestBytes = archive.entries[MANIFEST_FILE] ?: error("Manifest backup tidak ditemukan.")
            val libraryBytes = archive.entries[LIBRARY_FILE] ?: error("Data library tidak ditemukan di dalam backup.")
            val manualBytes = archive.entries[MANUAL_FILE] ?: error("Data koreksi Spotify tidak ditemukan di dalam backup.")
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

            val offlineTracks: List<OfflineTrack>
            val offlineBytes: Long
            if (backupVersion == BACKUP_VERSION) {
                val indexFile = stagedOffline.resolve(OFFLINE_INDEX_FILE)
                require(Files.isRegularFile(indexFile)) {
                    "Index koleksi offline tidak ditemukan di dalam backup."
                }
                val indexBytes = readBoundedFile(indexFile, MAX_OFFLINE_INDEX_BYTES)
                require(checksums.string(OFFLINE_INDEX_ENTRY) == sha256(indexBytes)) {
                    "Index koleksi offline backup rusak atau berubah."
                }
                offlineTracks = validateRestoredOfflineFiles(stagedOffline, archive.offlineEntries, checksums)
                offlineBytes = offlineTracks.sumOf { it.sizeBytes }

                val expectedChecksums = buildSet {
                    add(LIBRARY_FILE)
                    add(MANUAL_FILE)
                    add(OFFLINE_INDEX_ENTRY)
                    offlineTracks.forEach { add(offlineEntry(it)) }
                }
                require(checksums.keys == expectedChecksums) {
                    "Daftar checksum backup tidak sesuai dengan isi koleksi offline."
                }
            } else {
                require(archive.offlineEntries.isEmpty()) {
                    "Backup versi lama tidak boleh berisi file offline tambahan."
                }
                offlineTracks = emptyList()
                offlineBytes = 0L
                require(checksums.keys == setOf(LIBRARY_FILE, MANUAL_FILE)) {
                    "Daftar checksum backup lama tidak valid."
                }
            }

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
            val hadOldOffline = Files.exists(offlineTarget)
            if (hadOldLibrary) Files.copy(libraryFile, oldLibrary, StandardCopyOption.REPLACE_EXISTING)
            if (hadOldManual) Files.copy(manualMatchesFile, oldManual, StandardCopyOption.REPLACE_EXISTING)

            var oldOfflineMoved = false
            var keepRecoveryDirectory = false
            try {
                Files.write(stagedLibraryTarget, libraryBytes)
                Files.write(stagedManualTarget, manualBytes)

                if (backupVersion == BACKUP_VERSION) {
                    if (hadOldOffline) {
                        moveReplace(offlineTarget, oldOffline)
                        oldOfflineMoved = true
                    }
                    moveReplace(stagedOffline, offlineTarget)
                }

                moveReplace(stagedLibraryTarget, libraryFile)
                moveReplace(stagedManualTarget, manualMatchesFile)
            } catch (failure: Exception) {
                runCatching { restorePrevious(libraryFile, oldLibrary, hadOldLibrary) }
                runCatching { restorePrevious(manualMatchesFile, oldManual, hadOldManual) }
                if (backupVersion == BACKUP_VERSION) {
                    runCatching {
                        if (Files.exists(offlineTarget)) offlineTarget.toFile().deleteRecursively()
                        if (oldOfflineMoved && Files.exists(oldOffline)) {
                            moveReplace(oldOffline, offlineTarget)
                        } else if (!hadOldOffline) {
                            offlineTarget.toFile().deleteRecursively()
                        }
                    }.onFailure { recoveryFailure ->
                        keepRecoveryDirectory = Files.exists(oldOffline)
                        failure.addSuppressed(recoveryFailure)
                    }
                }
                throw IllegalStateException(
                    "Restore gagal. Data sebelumnya dipulihkan bila memungkinkan: " +
                        (failure.message ?: "kesalahan file") +
                        if (keepRecoveryDirectory) ". Salinan pemulihan tersimpan di " + oldOffline else "",
                    failure,
                )
            } finally {
                Files.deleteIfExists(stagedLibraryTarget)
                Files.deleteIfExists(stagedManualTarget)
            }

            if (oldOfflineMoved && Files.exists(oldOffline)) {
                oldOffline.toFile().deleteRecursively()
            }

            return DesktopBackupSummary(
                playlistCount = playlists.size,
                trackCount = playlists.sumOf { it.tracks.size },
                manualCorrectionCount = manualCount,
                createdAtEpochMillis = manifest.long("createdAtEpochMillis") ?: 0L,
                offlineTrackCount = offlineTracks.size,
                offlineBytes = offlineBytes,
            )
        } finally {
            if (!Files.exists(oldOffline)) {
                temporaryDirectory.toFile().deleteRecursively()
            }
        }
    }

    private data class ArchivePayloads(
        val entries: Map<String, ByteArray>,
        val offlineEntries: Set<String>,
    )

    private fun readArchive(backupFile: Path, stagedOffline: Path): ArchivePayloads {
        val entries = linkedMapOf<String, ByteArray>()
        val offlineEntries = linkedSetOf<String>()
        var totalBytes = 0L
        var fileCount = 0

        ZipInputStream(Files.newInputStream(backupFile)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory) { "Folder tidak diperbolehkan di dalam backup." }
                fileCount++
                require(fileCount <= MAX_ARCHIVE_ENTRIES) { "Jumlah file di dalam backup terlalu banyak." }

                if (entry.name.startsWith(OFFLINE_PREFIX)) {
                    val relativeName = entry.name.removePrefix(OFFLINE_PREFIX)
                    require(isSafeOfflineName(relativeName)) { "Path file offline di backup tidak aman." }
                    require(offlineEntries.add(entry.name)) { "File offline duplikat di dalam backup." }
                    val destination = stagedOffline.resolve(relativeName).normalize()
                    require(destination.startsWith(stagedOffline) && destination != stagedOffline) {
                        "Path file offline keluar dari folder restore."
                    }
                    val limit = if (relativeName == OFFLINE_INDEX_FILE) {
                        MAX_OFFLINE_INDEX_BYTES
                    } else {
                        MAX_TRACK_BYTES
                    }
                    val written = copyZipEntryBounded(zip, destination, limit)
                    totalBytes += written
                    require(totalBytes <= MAX_ARCHIVE_PAYLOAD_BYTES) {
                        "Konten backup melebihi batas 8 GB."
                    }
                } else {
                    require(entry.name in ALLOWED_FILES) { "Isi backup tidak dikenal: " + entry.name }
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
                }
                zip.closeEntry()
            }
        }
        return ArchivePayloads(entries, offlineEntries)
    }

    private fun validateRestoredOfflineFiles(
        stagedOffline: Path,
        archiveEntries: Set<String>,
        checksums: JsonObject,
    ): List<OfflineTrack> {
        val repository = OfflineLibraryRepository(stagedOffline)
        val tracks = repository.load()
        require(tracks.size <= MAX_OFFLINE_TRACKS) { "Jumlah file offline di backup terlalu banyak." }
        val expectedEntries = linkedSetOf(OFFLINE_INDEX_ENTRY)

        tracks.forEach { track ->
            require(track.sizeBytes in 1L..MAX_TRACK_BYTES) {
                "Ukuran file offline tidak valid untuk \${track.title}."
            }
            val entryName = offlineEntry(track)
            expectedEntries += entryName
            require(archiveEntries.contains(entryName)) {
                "File offline \${track.title} tidak ada di dalam backup."
            }
            require(checksums.string(entryName) == track.sha256) {
                "Checksum file offline \${track.title} tidak cocok dengan index."
            }
            val restoredFile = repository.fileFor(track)
            require(Files.size(restoredFile) == track.sizeBytes) {
                "Ukuran file offline \${track.title} tidak cocok."
            }
            require(sha256(restoredFile) == track.sha256) {
                "File offline \${track.title} rusak atau berubah."
            }
        }

        require(archiveEntries == expectedEntries) {
            "Isi folder offline backup tidak cocok dengan index koleksi."
        }
        return tracks
    }

    private fun validateOfflineFiles(
        repository: OfflineLibraryRepository,
        tracks: List<OfflineTrack>,
    ): Long {
        var total = 0L
        tracks.forEach { track ->
            require(track.sizeBytes in 1L..MAX_TRACK_BYTES) {
                "Ukuran file offline tidak valid untuk \${track.title}."
            }
            val file = repository.fileFor(track)
            val actualSize = Files.size(file)
            require(actualSize == track.sizeBytes) {
                "Ukuran file offline \${track.title} berubah. Impor ulang file tersebut sebelum backup."
            }
            require(sha256(file) == track.sha256) {
                "File offline \${track.title} berubah atau rusak. Impor ulang sebelum backup."
            }
            total += actualSize
            require(total <= MAX_OFFLINE_TOTAL_BYTES) {
                "Total koleksi offline melebihi batas backup 8 GB."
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

    private fun buildManifest(createdAt: Long, checksums: Map<String, String>): ByteArray {
        val manifest = buildJsonObject {
            put("backupVersion", JsonPrimitive(BACKUP_VERSION))
            put("createdAtEpochMillis", JsonPrimitive(createdAt))
            put(
                "checksums",
                buildJsonObject {
                    checksums.forEach { (name, checksum) ->
                        put(name, JsonPrimitive(checksum))
                    }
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

    private fun writeFileEntry(
        zip: ZipOutputStream,
        entryName: String,
        source: Path,
        expectedSize: Long,
        expectedSha256: String,
    ) {
        zip.putNextEntry(ZipEntry(entryName))
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        Files.newInputStream(source).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_TRACK_BYTES) { "File offline terlalu besar untuk backup." }
                digest.update(buffer, 0, count)
                zip.write(buffer, 0, count)
            }
        }
        zip.closeEntry()
        require(total == expectedSize && digest.digest().toHex() == expectedSha256) {
            "File offline berubah saat backup dibuat. Coba ulangi backup."
        }
    }

    private fun copyZipEntryBounded(input: ZipInputStream, destination: Path, maxBytes: Long): Long {
        Files.createDirectories(destination.parent)
        var total = 0L
        Files.newOutputStream(destination).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= maxBytes) { "File di dalam backup terlalu besar." }
                output.write(buffer, 0, count)
            }
        }
        return total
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
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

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
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    private fun offlineEntry(track: OfflineTrack): String {
        require(isSafeOfflineName(track.relativePath) && track.relativePath != OFFLINE_INDEX_FILE) {
            "Nama file offline tidak aman di dalam index."
        }
        return OFFLINE_PREFIX + track.relativePath
    }

    private fun isSafeOfflineName(name: String): Boolean {
        if (name.isBlank() || name == "." || name == "..") return false
        if (name.startsWith("/") || name.contains('\\') || name.contains(':')) return false
        if (name.contains('/') || name.contains("..")) return false
        return true
    }

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    companion object {
        const val MANIFEST_FILE = "manifest.json"
        const val LIBRARY_FILE = "library.json"
        const val MANUAL_FILE = "spotify-manual-matches.json"
        const val OFFLINE_INDEX_FILE = "offline-library.json"
        private const val OFFLINE_INDEX_ENTRY = "offline/$OFFLINE_INDEX_FILE"
        private const val OFFLINE_PREFIX = "offline/"
        private const val LEGACY_BACKUP_VERSION = 1
        private const val BACKUP_VERSION = 2
        private const val MAX_MANIFEST_BYTES = 16L * 1024L * 1024L
        private const val MAX_LIBRARY_BYTES = 16L * 1024L * 1024L
        private const val MAX_MANUAL_BYTES = 4L * 1024L * 1024L
        private const val MAX_OFFLINE_INDEX_BYTES = 8L * 1024L * 1024L
        private const val MAX_TRACK_BYTES = 1L * 1024L * 1024L * 1024L
        private const val MAX_OFFLINE_TOTAL_BYTES = 8L * 1024L * 1024L * 1024L
        private const val MAX_ARCHIVE_BYTES = 8L * 1024L * 1024L * 1024L
        private const val MAX_ARCHIVE_PAYLOAD_BYTES = 8L * 1024L * 1024L * 1024L + 32L * 1024L * 1024L
        private const val MAX_ARCHIVE_ENTRIES = 10_005
        private const val MAX_OFFLINE_TRACKS = 10_000
        private val ALLOWED_FILES = setOf(MANIFEST_FILE, LIBRARY_FILE, MANUAL_FILE)
        private const val EMPTY_MANUAL_MATCHES = """{"schemaVersion":1,"matches":[]}"""
        private const val EMPTY_OFFLINE_INDEX = """{"schemaVersion":1,"tracks":[]}"""
    }
}
