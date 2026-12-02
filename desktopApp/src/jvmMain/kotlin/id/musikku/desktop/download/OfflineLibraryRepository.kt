package id.musikku.desktop.download

import id.musikku.desktop.library.DesktopLibraryRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

data class OfflineTrack(
    val id: String,
    val relativePath: String,
    val title: String,
    val artist: String,
    val sizeBytes: Long,
    val sha256: String,
    val importedAtEpochMillis: Long,
)

data class OfflineImportResult(
    val added: List<OfflineTrack>,
    val duplicatesSkipped: Int,
    val rejected: Int,
)

data class OfflineStorageSummary(
    val trackCount: Int,
    val totalBytes: Long,
)

class OfflineLibraryRepository(
    private val rootDirectory: Path = defaultStorageDirectory(),
) {
    private val root = rootDirectory.toAbsolutePath().normalize()
    internal val metadataFile: Path get() = root.resolve(INDEX_FILE)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    @Synchronized
    fun load(): List<OfflineTrack> {
        val index = metadataFile
        if (!Files.exists(index)) return emptyList()
        require(Files.size(index) <= MAX_INDEX_BYTES) { "Index koleksi offline terlalu besar." }
        val document = json.parseToJsonElement(Files.readString(index)).jsonObject
        require(document["schemaVersion"]?.jsonPrimitive?.intOrNull == SCHEMA_VERSION) {
            "Versi koleksi offline tidak didukung."
        }
        val tracks = document["tracks"] as? JsonArray
            ?: error("Index koleksi offline tidak memiliki daftar lagu.")
        val loaded = tracks.map { element ->
            val item = element.jsonObject
            val track = OfflineTrack(
                id = item.requiredString("id"),
                relativePath = item.requiredString("relativePath"),
                title = item.requiredString("title"),
                artist = item.requiredString("artist"),
                sizeBytes = item.requiredLong("sizeBytes"),
                sha256 = item.requiredString("sha256"),
                importedAtEpochMillis = item.requiredLong("importedAtEpochMillis"),
            )
            val managedFile = resolveManagedPath(track.relativePath)
            require(managedFile.startsWith(root) && !Files.isSymbolicLink(managedFile)) {
                "Lokasi file koleksi offline keluar dari folder aplikasi atau merupakan symbolic link."
            }
            require(track.sizeBytes >= 0L && SHA256_PATTERN.matches(track.sha256)) {
                "Metadata file koleksi offline tidak valid."
            }
            track
        }
        require(loaded.map { it.id }.distinct().size == loaded.size) {
            "ID lagu offline duplikat ditemukan."
        }
        require(loaded.map { it.relativePath }.distinct().size == loaded.size) {
            "Lokasi file offline duplikat ditemukan."
        }
        return loaded
    }

    /**
     * Copies user-selected audio files into the application-managed offline folder.
     * Existing content is detected by SHA-256, not by filename alone.
     */
    @Synchronized
    fun importFiles(sources: List<Path>): OfflineImportResult {
        Files.createDirectories(root)
        val current = load()
        val knownHashes = current.mapTo(mutableSetOf()) { it.sha256 }
        val added = mutableListOf<OfflineTrack>()
        var duplicates = 0
        var rejected = 0

        try {
            for (source in sources) {
                try {
                    if (!Files.isRegularFile(source) || !Files.isReadable(source)) {
                        rejected++
                        continue
                    }
                    val size = Files.size(source)
                    if (size <= 0L || size > MAX_TRACK_BYTES) {
                        rejected++
                        continue
                    }
                    val extension = source.fileName.toString().substringAfterLast('.', "")
                        .lowercase()
                    if (extension !in AUDIO_EXTENSIONS) {
                        rejected++
                        continue
                    }
                    val digest = sha256(source)
                    if (digest in knownHashes) {
                        duplicates++
                        continue
                    }

                    val id = java.util.UUID.randomUUID().toString()
                    val fileName = id + "." + extension
                    val target = root.resolve(fileName)
                    val temporary = root.resolve(id + ".tmp")
                    try {
                        Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING)
                        moveReplace(temporary, target)
                    } finally {
                        Files.deleteIfExists(temporary)
                    }

                    val originalName = source.fileName.toString()
                    val title = originalName.substringBeforeLast('.', originalName)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .ifBlank { "Audio lokal" }
                    knownHashes.add(digest)
                    added += OfflineTrack(
                        id = id,
                        relativePath = fileName,
                        title = title,
                        artist = "File lokal",
                        sizeBytes = size,
                        sha256 = digest,
                        importedAtEpochMillis = System.currentTimeMillis(),
                    )
                } catch (_: Exception) {
                    rejected++
                }
            }

            if (added.isNotEmpty()) {
                try {
                    save(current + added)
                } catch (failure: Exception) {
                    added.forEach { track ->
                        Files.deleteIfExists(resolveManagedPath(track.relativePath))
                    }
                    throw failure
                }
            }
        } catch (failure: Exception) {
            throw IllegalStateException("Koleksi offline gagal diperbarui: " + (failure.message ?: "kesalahan file"), failure)
        }

        return OfflineImportResult(added, duplicates, rejected)
    }

    @Synchronized
    fun remove(trackId: String): Boolean {
        val current = load()
        val track = current.firstOrNull { it.id == trackId } ?: return false
        val source = resolveManagedPath(track.relativePath)
        val tombstone = source.resolveSibling(source.fileName.toString() + ".remove")
        val hadFile = Files.exists(source)
        if (hadFile) moveReplace(source, tombstone)

        try {
            save(current.filterNot { it.id == trackId })
        } catch (failure: Exception) {
            if (hadFile && Files.exists(tombstone)) moveReplace(tombstone, source)
            throw failure
        }
        Files.deleteIfExists(tombstone)
        return true
    }

    fun fileFor(track: OfflineTrack): Path {
        val target = resolveManagedPath(track.relativePath)
        require(target.startsWith(root)) { "Lokasi file offline tidak aman." }
        require(!Files.isSymbolicLink(target) && Files.isRegularFile(target) && Files.isReadable(target)) {
            "File offline tidak ditemukan. File mungkin telah dihapus dari folder aplikasi."
        }
        return target
    }

    fun summary(): OfflineStorageSummary {
        val tracks = load()
        return OfflineStorageSummary(
            trackCount = tracks.size,
            totalBytes = tracks.sumOf { track ->
                val file = resolveManagedPath(track.relativePath)
                if (Files.isRegularFile(file)) Files.size(file) else 0L
            },
        )
    }

    private fun save(tracks: List<OfflineTrack>) {
        require(tracks.map { it.id }.distinct().size == tracks.size)
        require(tracks.map { it.relativePath }.distinct().size == tracks.size)
        val document = buildJsonObject {
            put("schemaVersion", JsonPrimitive(SCHEMA_VERSION))
            put(
                "tracks",
                buildJsonArray {
                    tracks.forEach { track ->
                        add(
                            buildJsonObject {
                                put("id", JsonPrimitive(track.id))
                                put("relativePath", JsonPrimitive(track.relativePath))
                                put("title", JsonPrimitive(track.title))
                                put("artist", JsonPrimitive(track.artist))
                                put("sizeBytes", JsonPrimitive(track.sizeBytes))
                                put("sha256", JsonPrimitive(track.sha256))
                                put("importedAtEpochMillis", JsonPrimitive(track.importedAtEpochMillis))
                            },
                        )
                    }
                },
            )
        }
        Files.createDirectories(root)
        val temporary = root.resolve(INDEX_FILE + ".tmp")
        Files.writeString(
            temporary,
            json.encodeToString(JsonObject.serializer(), document),
        )
        try {
            moveReplace(temporary, metadataFile)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun resolveManagedPath(relativePath: String): Path {
        val relative = Path.of(relativePath)
        require(
            !relative.isAbsolute &&
                relativePath.isNotBlank() &&
                relative.nameCount == 1 &&
                relative.fileName.toString() == relativePath,
        ) {
            "Lokasi file offline harus berupa nama file langsung di folder aplikasi."
        }
        val resolved = root.resolve(relative).normalize()
        require(resolved.startsWith(root) && resolved != root) {
            "Lokasi file offline keluar dari folder aplikasi."
        }
        require(!Files.isSymbolicLink(resolved)) {
            "File koleksi offline tidak boleh berupa symbolic link."
        }
        return resolved
    }

    private fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun moveReplace(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val INDEX_FILE = "offline-library.json"
        private const val MAX_INDEX_BYTES = 8L * 1024L * 1024L
        private const val MAX_TRACK_BYTES = 1L * 1024L * 1024L * 1024L
        private val SHA256_PATTERN = Regex("[0-9a-f]{64}")
        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "wma",
            "aiff", "aif", "ape", "alac", "ac3", "mka",
        )

        fun defaultStorageDirectory(): Path =
            DesktopLibraryRepository.defaultStorageFile().parent.resolve("OfflineMusic")
    }
}

private fun JsonObject.requiredString(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        ?: error("Field '" + key + "' tidak valid di koleksi offline.")

private fun JsonObject.requiredLong(key: String): Long =
    this[key]?.jsonPrimitive?.longOrNull
        ?: error("Field '" + key + "' tidak valid di koleksi offline.")
