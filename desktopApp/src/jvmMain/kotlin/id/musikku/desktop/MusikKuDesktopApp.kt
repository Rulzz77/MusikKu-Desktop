package id.musikku.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.isLoadingOrBuffering
import org.openani.mediamp.isMediaLoaded
import id.musikku.desktop.search.MusicBrowseType
import id.musikku.desktop.search.MusicMoodGenre
import id.musikku.desktop.search.MusicSearchEntry
import id.musikku.desktop.search.MusicMoodGenreSection
import id.musikku.desktop.search.MusicHomeSection
import id.musikku.desktop.search.MusicSearchFilter
import id.musikku.desktop.search.YouTubeMusicSearchRepository
import id.musikku.desktop.playback.YouTubeMusicStreamResolver
import id.musikku.desktop.playback.PlaybackQueueController
import id.musikku.desktop.playback.PlaybackQueueItem
import id.musikku.desktop.playback.PlaybackQueueSnapshot
import id.musikku.desktop.playback.PlaybackRepeatMode
import id.musikku.desktop.playback.PlaybackSource
import id.musikku.desktop.playback.DesktopAutoMixMath
import id.musikku.desktop.playback.SleepTimerController
import id.musikku.desktop.playback.toPlaybackQueueItem
import id.musikku.desktop.library.DesktopLibraryRepository
import id.musikku.desktop.library.DesktopPlaylist
import id.musikku.desktop.library.DesktopSavedTrack
import id.musikku.desktop.backup.DesktopBackupRepository
import id.musikku.desktop.download.OfflineLibraryRepository
import id.musikku.desktop.download.OfflineTrack
import id.musikku.desktop.lyrics.DesktopLyricsRepository
import id.musikku.desktop.lyrics.DesktopLyricsTranslation
import id.musikku.desktop.lyrics.LyricsPage
import id.musikku.desktop.spotify.SpotifyImportPage
import id.musikku.desktop.spotify.SpotifyPlaylistImporter
import id.musikku.desktop.settings.DesktopSettings
import id.musikku.desktop.settings.DesktopSettingsRepository
import id.musikku.desktop.canvas.DesktopCanvasArtworkPlayer
import id.musikku.desktop.party.DesktopPartyClient
import id.musikku.desktop.party.DesktopPartyState
import id.musikku.desktop.party.PartyTrack
import id.musikku.desktop.canvas.DesktopCanvasRepository
import java.util.UUID
import kotlin.math.roundToInt
import java.awt.Desktop
import java.net.URI
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private fun parsePartyDurationMs(value: String?): Long? {
    val parts = value?.split(':') ?: return null
    if (parts.isEmpty() || parts.size > 3 || parts.any { it.toLongOrNull() == null }) return null
    return parts.fold(0L) { total, part ->
        val number = part.toLongOrNull() ?: return null
        if (total > (Long.MAX_VALUE - number) / 60L) return null
        total * 60L + number
    } * 1_000L
}

private fun MusicSearchEntry.Track.toPartyTrack(): PartyTrack = PartyTrack(
    videoId = videoId,
    title = title,
    artist = artist,
    thumbnailUrl = null,
    durationMs = parsePartyDurationMs(durationText),
)

private fun DesktopSavedTrack.toPartyTrackOrNull(): PartyTrack? {
    val id = videoId?.takeIf(String::isNotBlank) ?: return null
    return PartyTrack(
        videoId = id,
        title = title,
        artist = artist,
        durationMs = parsePartyDurationMs(durationText),
    )
}

private fun PartyTrack.toPlaybackQueueItem(): PlaybackQueueItem = PlaybackQueueItem(
    id = "party:$videoId",
    title = title,
    artist = artist,
    durationText = durationMs?.let { duration ->
        val totalSeconds = (duration.coerceAtLeast(0L) / 1_000L)
        val minutes = (totalSeconds / 60L).toString()
        val seconds = (totalSeconds % 60L).toString().padStart(2, '0')
        "$minutes:$seconds"
    },
    source = PlaybackSource.YOUTUBE_MUSIC,
    sourceId = videoId,
)

private data class MusikKuPalette(
    val windowInk: Color,
    val sidebarColor: Color,
    val mainSurface: Color,
    val raisedSurface: Color,
    val elevatedSurface: Color,
    val primaryText: Color,
    val mutedText: Color,
    val accentPink: Color,
    val accentLilac: Color,
    val colorScheme: ColorScheme,
)

private val DarkPalette = MusikKuPalette(
    windowInk = Color(0xFF090A0F),
    sidebarColor = Color(0xFF10121A),
    mainSurface = Color(0xFF12151E),
    raisedSurface = Color(0xFF1A1E29),
    elevatedSurface = Color(0xFF222735),
    primaryText = Color(0xFFF6F2F7),
    mutedText = Color(0xFFA5A6B3),
    accentPink = Color(0xFFF0B8D2),
    accentLilac = Color(0xFFCDBBEE),
    colorScheme = darkColorScheme(
        primary = Color(0xFFF0B8D2),
        onPrimary = Color(0xFF090A0F),
        secondary = Color(0xFFCDBBEE),
        background = Color(0xFF090A0F),
        onBackground = Color(0xFFF6F2F7),
        surface = Color(0xFF12151E),
        onSurface = Color(0xFFF6F2F7),
        surfaceVariant = Color(0xFF222735),
        onSurfaceVariant = Color(0xFFA5A6B3),
    ),
)

private val LightPalette = MusikKuPalette(
    windowInk = Color(0xFFF4F0F6),
    sidebarColor = Color(0xFFEAE3EE),
    mainSurface = Color(0xFFFFFFFF),
    raisedSurface = Color(0xFFF7F3F9),
    elevatedSurface = Color(0xFFEDE7F1),
    primaryText = Color(0xFF29232F),
    mutedText = Color(0xFF716978),
    accentPink = Color(0xFFB63875),
    accentLilac = Color(0xFF7252A5),
    colorScheme = lightColorScheme(
        primary = Color(0xFFB63875),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF7252A5),
        background = Color(0xFFF4F0F6),
        onBackground = Color(0xFF29232F),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF29232F),
        surfaceVariant = Color(0xFFEDE7F1),
        onSurfaceVariant = Color(0xFF716978),
    ),
)

private val LocalMusikKuPalette = staticCompositionLocalOf { DarkPalette }

private val WindowInk: Color
    @Composable get() = LocalMusikKuPalette.current.windowInk
private val SidebarColor: Color
    @Composable get() = LocalMusikKuPalette.current.sidebarColor
private val MainSurface: Color
    @Composable get() = LocalMusikKuPalette.current.mainSurface
private val RaisedSurface: Color
    @Composable get() = LocalMusikKuPalette.current.raisedSurface
private val ElevatedSurface: Color
    @Composable get() = LocalMusikKuPalette.current.elevatedSurface
private val PrimaryText: Color
    @Composable get() = LocalMusikKuPalette.current.primaryText
private val MutedText: Color
    @Composable get() = LocalMusikKuPalette.current.mutedText
private val AccentPink: Color
    @Composable get() = LocalMusikKuPalette.current.accentPink
private val AccentLilac: Color
    @Composable get() = LocalMusikKuPalette.current.accentLilac

private enum class Destination(val label: String, val icon: ImageVector, val eyebrow: String) {
    Home("Home", Icons.Default.Home, "OVERVIEW"),
    Explore("Explore", Icons.Default.Explore, "DISCOVER"),
    Search("Search", Icons.Default.Search, "FIND YOUR SOUND"),
    Lyrics("Lyrics", Icons.Default.MusicNote, "SYNCED LYRICS"),
    Spotify("Spotify Import", Icons.Default.PlaylistAdd, "PUBLIC PLAYLIST"),
    Library("Library", Icons.Default.Album, "YOUR COLLECTION"),
    Offline("Offline", Icons.Default.FolderOpen, "LOCAL AUDIO"),
    ListenTogether("Listen Together", Icons.Default.Groups, "LISTEN WITH FRIENDS"),
    Settings("Settings", Icons.Default.Settings, "PREFERENCES"),
}

@Composable
fun MusikKuDesktopApp() {
    val partyClient = remember { DesktopPartyClient() }
    val partyState by partyClient.state.collectAsState()

    DisposableEffect(partyClient) {
        onDispose { partyClient.close() }
    }

    DisposableEffect(Unit) {
        onDispose {
            YouTubeMusicSearchRepository.close()
            YouTubeMusicStreamResolver.close()
            SpotifyPlaylistImporter.close()
            DesktopLyricsRepository.close()
            DesktopLyricsTranslation.close()
            DesktopCanvasRepository.close()
        }
    }

    val settingsRepository = remember { DesktopSettingsRepository() }
    val initialSettings = remember { runCatching { settingsRepository.load() } }
    var appSettings by remember { mutableStateOf(initialSettings.getOrDefault(DesktopSettings())) }
    var settingsNotice by remember {
        mutableStateOf(initialSettings.exceptionOrNull()?.let { "Pengaturan gagal dimuat: ${it.message ?: "file tidak valid"}" })
    }
    var selected by rememberSaveable { mutableStateOf(appSettings.startDestination) }
    var searchQuery by rememberSaveable { mutableStateOf("") } 
    var searchRequestRevision by rememberSaveable { mutableStateOf(0) }
    var browseStack by remember { mutableStateOf<List<MusicSearchEntry.Browse>>(emptyList()) }
    var currentFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var localPlaybackOverride by remember { mutableStateOf(false) }
    var loadedQueueItemId by remember { mutableStateOf<String?>(null) }
    var playbackNotice by rememberSaveable { mutableStateOf<String?>(null) }
    val audioEngine = rememberDesktopAudioEngine()
    val scope = rememberCoroutineScope()
    val queueController = remember { PlaybackQueueController() }
    val partyPlaybackSync = remember(partyClient, audioEngine, queueController, scope) {
        DesktopPartyPlaybackSynchronizer(
            scope = scope,
            partyClient = partyClient,
            audioEngine = audioEngine,
            currentLocalTrack = {
                queueController.snapshot().current?.takeIf {
                    it.id == loadedQueueItemId && it.source == PlaybackSource.YOUTUBE_MUSIC
                }
            },
            isLocalFileOverride = { localPlaybackOverride },
            onNotice = { message ->
                if (!message.isNullOrBlank()) playbackNotice = message
            },
        )
    }
    DisposableEffect(partyPlaybackSync) {
        onDispose { partyPlaybackSync.close() }
    }
    var lastPartyDisplayTrack by remember { mutableStateOf<PlaybackQueueItem?>(null) }
    var queueRevision by remember { mutableStateOf(0) }
    var showQueueDialog by rememberSaveable { mutableStateOf(false) }
    var seededPartyCode by remember { mutableStateOf<String?>(null) }
    val queueSnapshot = remember(queueRevision) { queueController.snapshot() }
    val activePartyTrack = partyState.playback.track?.toPlaybackQueueItem()
    val displayedTrack = when {
        localPlaybackOverride -> queueSnapshot.current
        partyState.inParty -> activePartyTrack ?: lastPartyDisplayTrack ?: queueSnapshot.current
        else -> lastPartyDisplayTrack ?: queueSnapshot.current
    }
    LaunchedEffect(
        partyState.code,
        partyState.playback.track?.videoId,
        partyState.playback.queueIndex,
        partyState.playback.startedBy,
    ) {
        if (partyState.inParty && !localPlaybackOverride) {
            partyState.playback.track?.let { lastPartyDisplayTrack = it.toPlaybackQueueItem() }
        }
    }
    val lyricsPositionMs by audioEngine.player.currentPositionMillis.collectAsState()
    LaunchedEffect(
        partyState.code,
        partyState.playback.track?.videoId,
        partyState.controlsLocked,
        localPlaybackOverride,
        loadedQueueItemId,
        queueSnapshot.current?.id,
    ) {
        val code = partyState.code
        if (code == null) {
            seededPartyCode = null
        } else if (partyState.playback.track != null) {
            seededPartyCode = code
        } else if (localPlaybackOverride) {
            seededPartyCode = code
        } else if (seededPartyCode != code && !partyState.controlsLocked) {
            val localTrack = queueSnapshot.current?.takeIf {
                it.source == PlaybackSource.YOUTUBE_MUSIC && it.id == loadedQueueItemId
            }
            if (localTrack != null) {
                seededPartyCode = code
                partyClient.setTrack(
                    track = PartyTrack(
                        videoId = localTrack.sourceId,
                        title = localTrack.title,
                        artist = localTrack.artist,
                    ),
                    positionMs = audioEngine.player.currentPositionMillis.value.coerceAtLeast(0L),
                    isPlaying = audioEngine.player.state.value.isPlaying,
                )
            } else if (queueSnapshot.current?.source == PlaybackSource.LOCAL_FILE &&
                queueSnapshot.current?.id == loadedQueueItemId
            ) {
                // A local file has no portable catalogue ID. Keep it playing as
                // a private override while the shared room remains independent.
                localPlaybackOverride = true
                seededPartyCode = code
            } else if (queueSnapshot.current == null) {
                seededPartyCode = code
            }
        }
    }
    val sleepTimer = remember { SleepTimerController() }
    var sleepTimerRevision by remember { mutableStateOf(0) }
    var sleepTimerLabel by remember { mutableStateOf<String?>(null) }
    var showSleepTimerDialog by rememberSaveable { mutableStateOf(false) }
    var userVolume by remember(audioEngine) {
        mutableStateOf(appSettings.preferredVolume)
    }
    var sleepFadeMultiplier by remember { mutableStateOf(1f) }

    val libraryRepository = remember { DesktopLibraryRepository() }
    val initialLibrary = remember { runCatching { libraryRepository.load() } }
    var playlists by remember { mutableStateOf(initialLibrary.getOrDefault(emptyList())) }
    var libraryError by remember {
        mutableStateOf(initialLibrary.exceptionOrNull()?.let { "Library lokal tidak dapat dibaca: ${it.message ?: "file tidak valid"}" })
    }
    val offlineRepository = remember { OfflineLibraryRepository() }
    val initialOffline = remember { runCatching { offlineRepository.load() } }
    var offlineTracks by remember { mutableStateOf(initialOffline.getOrDefault(emptyList())) }
    var offlineNotice by remember {
        mutableStateOf(initialOffline.exceptionOrNull()?.let { "Koleksi offline tidak dapat dibaca: ${it.message ?: "file tidak valid"}" })
    }
    var offlineStorageBytes by remember {
        mutableStateOf(runCatching { offlineRepository.summary().totalBytes }.getOrDefault(0L))
    }
    var libraryNotice by remember { mutableStateOf<String?>(null) }
    var backupNotice by remember { mutableStateOf<String?>(null) }
    var restoreCandidate by remember { mutableStateOf<File?>(null) }
    val backupRepository = remember { DesktopBackupRepository() }
    var trackToAddToPlaylist by remember { mutableStateOf<MusicSearchEntry.Track?>(null) }
    var showCreatePlaylist by rememberSaveable { mutableStateOf(false) }

    fun updateSettings(updated: DesktopSettings, showFeedback: Boolean = true): Boolean {
        return runCatching {
            settingsRepository.save(updated)
        }.onSuccess {
            appSettings = updated
            if (showFeedback) settingsNotice = "Pengaturan berhasil disimpan."
        }.onFailure { failure ->
            settingsNotice = "Pengaturan gagal disimpan: " + (failure.message ?: "kesalahan file")
        }.isSuccess
    }

    // Restore a saved MPV output endpoint at startup. If a DAC was unplugged
    // or its Windows device ID changed, return to the system default safely.
    LaunchedEffect(audioEngine) {
        val equalizerRestore = runCatching {
            withContext(Dispatchers.IO) {
                audioEngine.setEqualizer(appSettings.equalizerEnabled, appSettings.equalizerBands)
            }
        }
        if (equalizerRestore.isFailure) {
            updateSettings(
                appSettings.copy(
                    equalizerEnabled = false,
                    equalizerBands = DesktopEqualizer.FLAT_GAINS,
                ),
                showFeedback = false,
            )
            playbackNotice = "Equalizer tersimpan tidak dapat diterapkan. Equalizer dinonaktifkan."
        }

        val savedDevice = appSettings.audioOutputDevice
        if (savedDevice != DesktopAudioOutputDevice.DEFAULT_ID) {
            val restored = runCatching {
                withContext(Dispatchers.IO) {
                    audioEngine.setAudioOutputDevice(savedDevice)
                }
            }
            if (restored.isFailure) {
                val defaultApplied = runCatching {
                    withContext(Dispatchers.IO) {
                        audioEngine.setAudioOutputDevice(DesktopAudioOutputDevice.DEFAULT_ID)
                    }
                }.isSuccess
                if (defaultApplied) {
                    updateSettings(
                        appSettings.copy(audioOutputDevice = DesktopAudioOutputDevice.DEFAULT_ID),
                        showFeedback = false,
                    )
                    playbackNotice = "Perangkat audio tersimpan tidak tersedia. Output sistem digunakan kembali."
                } else {
                    playbackNotice = "Perangkat audio tersimpan tidak tersedia dan output sistem gagal diaktifkan."
                }
            }
        }
    }

    fun persistLibrary(updated: List<DesktopPlaylist>): String? {
        return runCatching {
            libraryRepository.save(updated)
            playlists = updated
            libraryError = null
            null
        }.getOrElse { error ->
            val message = "Library tidak bisa disimpan: ${error.message ?: "kesalahan penyimpanan"}"
            libraryError = message
            message
        }
    }

    fun createLibraryBackup() {
        val selectedFile = chooseBackupSaveFile() ?: return
        val target = if (selectedFile.name.endsWith(".zip", ignoreCase = true)) {
            selectedFile
        } else {
            File(selectedFile.parentFile, selectedFile.name + ".musikku.zip")
        }
        runCatching { backupRepository.createBackup(target.toPath()) }
            .onSuccess { summary ->
                backupNotice = "Backup berhasil: " + summary.playlistCount + " playlist, " +
                    summary.trackCount + " lagu, " + summary.manualCorrectionCount +
                    " koreksi Spotify, " + summary.offlineTrackCount + " file offline (" +
                    formatStorageSize(summary.offlineBytes) + "). File: " + target.name
            }
            .onFailure { failure ->
                backupNotice = "Backup gagal: " + (failure.message ?: "kesalahan file")
            }
    }

    fun selectLibraryBackupToRestore() {
        restoreCandidate = chooseBackupFile()
    }

    fun restoreSelectedBackup() {
        val selectedFile = restoreCandidate ?: return
        runCatching {
            val summary = backupRepository.restoreBackup(selectedFile.toPath())
            playlists = libraryRepository.load()
            libraryError = null
            offlineTracks = offlineRepository.load()
            offlineStorageBytes = offlineRepository.summary().totalBytes
            offlineNotice = null
            SpotifyPlaylistImporter.reloadManualMatches()
            libraryNotice = "Restore berhasil: " + summary.playlistCount + " playlist dan " +
                summary.trackCount + " lagu dipulihkan."
            backupNotice = "Data lokal sudah dipulihkan dari " + selectedFile.name + "."
        }.onFailure { failure ->
            backupNotice = "Restore gagal: " + (failure.message ?: "kesalahan file")
        }
        restoreCandidate = null
    }

    fun addTrackToPlaylist(playlistId: String, track: MusicSearchEntry.Track): String? {
        val playlist = playlists.firstOrNull { it.id == playlistId }
            ?: return "Playlist sudah tidak tersedia."
        if (playlist.tracks.any { it.videoId == track.videoId }) {
            return "${track.title} sudah ada di playlist \"${playlist.name}\"."
        }
        val savedTrack = DesktopSavedTrack(
            videoId = track.videoId,
            title = track.title,
            artist = track.artist,
            durationText = track.durationText,
            addedAtEpochMillis = System.currentTimeMillis(),
        )
        val updated = playlists.map { current ->
            if (current.id == playlistId) current.copy(tracks = current.tracks + savedTrack) else current
        }
        return persistLibrary(updated)
    }

    fun addLocalFilesToPlaylist(playlistId: String) {
        val playlist = playlists.firstOrNull { it.id == playlistId } ?: run {
            libraryNotice = "Playlist sudah tidak tersedia."
            return
        }
        val selectedFiles = chooseAudioFiles()
        if (selectedFiles.isEmpty()) return

        val knownIds = playlist.tracks.mapTo(mutableSetOf()) { it.stableId }
        val newTracks = selectedFiles.mapNotNull { file ->
            if (!file.isFile || !file.canRead()) return@mapNotNull null
            val normalizedPath = runCatching { file.canonicalFile.absolutePath }
                .getOrElse { file.toPath().toAbsolutePath().normalize().toString() }
            val saved = DesktopSavedTrack(
                localPath = normalizedPath,
                title = file.nameWithoutExtension.ifBlank { file.name },
                artist = "File lokal",
                durationText = null,
                addedAtEpochMillis = System.currentTimeMillis(),
            )
            saved.takeIf { knownIds.add(it.stableId) }
        }

        if (newTracks.isEmpty()) {
            libraryNotice = "File yang dipilih sudah ada atau tidak dapat dibaca."
            return
        }

        val updated = playlists.map { current ->
            if (current.id == playlistId) current.copy(tracks = current.tracks + newTracks) else current
        }
        val error = persistLibrary(updated)
        libraryNotice = error ?: "${newTracks.size} file lokal ditambahkan. File tetap berada di folder aslinya."
    }

    fun refreshOfflineLibrary() {
        runCatching {
            offlineTracks = offlineRepository.load()
            offlineStorageBytes = offlineRepository.summary().totalBytes
            offlineNotice = null
        }.onFailure { failure ->
            offlineNotice = "Koleksi offline gagal dimuat: " + (failure.message ?: "kesalahan file")
        }
    }

    fun importOfflineAudio() {
        val selectedFiles = chooseAudioFiles()
        if (selectedFiles.isEmpty()) return
        runCatching {
            offlineRepository.importFiles(selectedFiles.map { it.toPath() })
        }.onSuccess { result ->
            refreshOfflineLibrary()
            offlineNotice = result.added.size.toString() + " file disalin ke koleksi offline, " +
                result.duplicatesSkipped + " duplikat dilewati, " + result.rejected + " file ditolak."
        }.onFailure { failure ->
            offlineNotice = "Impor offline gagal: " + (failure.message ?: "kesalahan file")
        }
    }

    fun removeOfflineAudio(track: OfflineTrack) {
        runCatching { offlineRepository.remove(track.id) }
            .onSuccess {
                refreshOfflineLibrary()
                offlineNotice = "File " + track.title + " dihapus dari koleksi offline."
            }
            .onFailure { failure ->
                offlineNotice = "File tidak dapat dihapus: " + (failure.message ?: "kesalahan file")
            }
    }

    fun createPlaylist(name: String, firstTrack: MusicSearchEntry.Track?): String? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return "Masukkan nama playlist."
        if (playlists.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return "Nama playlist tersebut sudah digunakan."
        }
        val newPlaylist = DesktopPlaylist(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            createdAtEpochMillis = System.currentTimeMillis(),
            tracks = firstTrack?.let { track ->
                listOf(
                    DesktopSavedTrack(
                        videoId = track.videoId,
                        title = track.title,
                        artist = track.artist,
                        durationText = track.durationText,
                        addedAtEpochMillis = System.currentTimeMillis(),
                    ),
                )
            } ?: emptyList(),
        )
        return persistLibrary(playlists + newPlaylist)
    }

    fun saveImportedPlaylist(name: String, tracks: List<MusicSearchEntry.Track>): String? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return "Masukkan nama playlist."
        if (tracks.isEmpty()) return "Tidak ada lagu cocok yang dapat disimpan."
        if (playlists.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return "Nama playlist tersebut sudah digunakan."
        }
        val uniqueTracks = tracks.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }
        if (uniqueTracks.isEmpty()) return "Tidak ada lagu dengan ID YouTube Music yang valid."
        val now = System.currentTimeMillis()
        val importedPlaylist = DesktopPlaylist(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            createdAtEpochMillis = now,
            tracks = uniqueTracks.map { track ->
                DesktopSavedTrack(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    durationText = track.durationText,
                    addedAtEpochMillis = now,
                )
            },
        )
        return persistLibrary(playlists + importedPlaylist)
    }

    fun refreshQueue() {
        queueRevision += 1
    }

    fun playQueueItem(item: PlaybackQueueItem) {
        // The personal queue is isolated from the shared room while it is being
        // used as a local override, regardless of the selected source type.
        localPlaybackOverride = partyState.inParty
        loadedQueueItemId = null
        currentFileName = item.title
        when (item.source) {
            PlaybackSource.YOUTUBE_MUSIC -> {
                playbackNotice = "Mengambil stream YouTube..."
                scope.launch {
                    try {
                        var lastError: Exception? = null
                        for (attempt in 0..1) {
                            var streamResolved = false
                            try {
                                val stream = YouTubeMusicStreamResolver.resolve(item.sourceId)
                                streamResolved = true
                                audioEngine.openRemoteStream(stream.url, stream.headers)
                                loadedQueueItemId = item.id
                                currentFileName = item.title
                                playbackNotice = stream.bitrate
                                    ?.takeIf { it > 0 }
                                    ?.let { "YouTube Music · ${it / 1000} kbps" }
                                    ?: "YouTube Music"
                                lastError = null
                                break
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                lastError = error
                                // A resolver failure cannot be fixed by extracting the
                                // exact same URL again. Retry only when MPV rejected a URL
                                // that was successfully resolved and cached.
                                if (!streamResolved || attempt == 1) throw error
                                YouTubeMusicStreamResolver.invalidate(item.sourceId)
                                playbackNotice = "Pemutar menolak link stream. Mengambil link baru..."
                            }
                        }
                        lastError?.let { throw it }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        playbackNotice = error.message ?: "Lagu tidak dapat diputar dari YouTube Music."
                    }
                }
            }
            PlaybackSource.LOCAL_FILE -> {
                val file = File(item.sourceId)
                playbackNotice = "Membuka ${file.name}..."
                scope.launch {
                    try {
                        audioEngine.openLocalFile(file)
                        loadedQueueItemId = item.id
                        currentFileName = audioEngine.player.mediaProperties.value?.title
                            ?.takeIf { it.isNotBlank() }
                            ?: file.nameWithoutExtension
                        playbackNotice = null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        playbackNotice = error.message ?: "Tidak dapat memutar file audio ini."
                    }
                }
            }
        }
    }

    fun playOfflineAudio(track: OfflineTrack) {
        if (partyState.inParty && !localPlaybackOverride) {
            playbackNotice = "File offline hanya dapat diputar di luar Listen Together."
            return
        }
        lastPartyDisplayTrack = null
        runCatching {
            offlineRepository.fileFor(track).toFile().toPlaybackQueueItem().copy(
                title = track.title,
                artist = track.artist,
                durationText = null,
            )
        }.onSuccess { item ->
            val selectedTrack = queueController.play(item)
            refreshQueue()
            playQueueItem(selectedTrack)
        }.onFailure { failure ->
            offlineNotice = failure.message ?: "File offline tidak dapat diputar."
        }
    }

    val playTrack: (MusicSearchEntry.Track) -> Unit = { track ->
        if (partyState.inParty) {
            if (partyState.controlsLocked) {
                playbackNotice = "Kontrol pemutaran sedang dipegang host room."
            } else {
                localPlaybackOverride = false
                partyClient.setTrack(track.toPartyTrack(), positionMs = 0L, isPlaying = true)
                playbackNotice = "Meminta room memutar ${track.title}..."
            }
        } else {
            lastPartyDisplayTrack = null
            val selectedTrack = queueController.play(track.toPlaybackQueueItem())
            refreshQueue()
            playQueueItem(selectedTrack)
        }
    }

    val playSavedTrack: (DesktopSavedTrack) -> Unit = { track ->
        if (partyState.inParty) {
            val sharedTrack = track.toPartyTrackOrNull()
            when {
                partyState.controlsLocked ->
                    playbackNotice = "Kontrol pemutaran sedang dipegang host room."
                sharedTrack == null && localPlaybackOverride && !track.localPath.isNullOrBlank() -> {
                    val selectedTrack = queueController.play(track.toPlaybackQueueItem())
                    refreshQueue()
                    playQueueItem(selectedTrack)
                }
                sharedTrack == null ->
                    playbackNotice = "File lokal tidak dapat dibagikan ke room. Putar di luar Listen Together."
                else -> {
                    localPlaybackOverride = false
                    partyClient.setTrack(sharedTrack, positionMs = 0L, isPlaying = true)
                    playbackNotice = "Meminta room memutar ${track.title}..."
                }
            }
        } else {
            lastPartyDisplayTrack = null
            val selectedTrack = queueController.play(track.toPlaybackQueueItem())
            refreshQueue()
            playQueueItem(selectedTrack)
        }
    }

    val enqueueTrack: (MusicSearchEntry.Track) -> Unit = { track ->
        if (partyState.inParty) {
            if (partyState.controlsLocked) {
                playbackNotice = "Kontrol antrean sedang dipegang host room."
            } else {
                partyClient.queueAdd(listOf(track.toPartyTrack()))
                playbackNotice = "${track.title} ditambahkan ke antrean room."
            }
        } else {
            val added = queueController.enqueue(track.toPlaybackQueueItem())
            if (added) {
                refreshQueue()
                playbackNotice = "${track.title} ditambahkan ke antrian."
            } else {
                playbackNotice = "${track.title} sudah ada di antrian."
            }
        }
    }

    val playPrevious: () -> Unit = {
        if (partyState.inParty && !localPlaybackOverride) {
            if (partyState.controlsLocked) {
                playbackNotice = "Kontrol pemutaran sedang dipegang host room."
            } else {
                partyClient.previous()
            }
        } else {
            val previous = queueController.previous()
            if (previous != null) {
                refreshQueue()
                lastPartyDisplayTrack = null
                playQueueItem(previous)
            } else {
                playbackNotice = "Belum ada lagu sebelumnya di riwayat."
            }
        }
    }

    val playNext: () -> Unit = {
        if (partyState.inParty && !localPlaybackOverride) {
            if (partyState.controlsLocked) {
                playbackNotice = "Kontrol pemutaran sedang dipegang host room."
            } else {
                partyClient.next()
            }
        } else {
            val next = queueController.next(autoAdvance = false)
            if (next != null) {
                refreshQueue()
                lastPartyDisplayTrack = null
                playQueueItem(next)
            } else {
                playbackNotice = "Tidak ada lagu berikutnya di antrian."
            }
        }
    }

    val togglePlayback: () -> Unit = {
        if (partyState.inParty && !localPlaybackOverride) {
            if (partyState.controlsLocked) {
                playbackNotice = "Kontrol pemutaran sedang dipegang host room."
            } else {
                val position = audioEngine.player.currentPositionMillis.value.coerceAtLeast(0L)
                if (partyState.playback.isPlaying) partyClient.pause(position) else partyClient.play(position)
            }
        } else {
            lastPartyDisplayTrack = null
            audioEngine.togglePlayback()
        }
    }

    val seekPlayback: (Long) -> Unit = { positionMs ->
        if (partyState.inParty && !localPlaybackOverride) {
            if (partyState.controlsLocked) {
                playbackNotice = "Kontrol pemutaran sedang dipegang host room."
            } else {
                partyClient.seek(positionMs)
            }
        } else {
            audioEngine.seekTo(positionMs)
        }
    }

    val toggleShuffle: () -> Unit = {
        queueController.toggleShuffle()
        refreshQueue()
    }

    val cycleRepeat: () -> Unit = {
        queueController.cycleRepeatMode()
        refreshQueue()
    }

    val openLocalFile: () -> Unit = {
        if (partyState.inParty && !localPlaybackOverride) {
            playbackNotice = "File lokal hanya dapat diputar di luar Listen Together."
        } else {
            val file = chooseAudioFile()
            if (file != null) {
                lastPartyDisplayTrack = null
                val selectedTrack = queueController.play(file.toPlaybackQueueItem())
                refreshQueue()
                playQueueItem(selectedTrack)
            }
        }
    }

    LaunchedEffect(sleepTimerRevision, userVolume) {
        val snapshot = sleepTimer.snapshot()
        if (!snapshot.isRunning) {
            sleepTimerLabel = null
            sleepFadeMultiplier = 1f
            audioEngine.setVolume(userVolume)
            return@LaunchedEffect
        }

        if (snapshot.afterTrack) {
            sleepTimerLabel = "Setelah lagu"
            sleepFadeMultiplier = 1f
            audioEngine.setVolume(userVolume)
            return@LaunchedEffect
        }

        while (true) {
            val remaining = sleepTimer.remainingMs() ?: break
            if (remaining <= 0L) {
                sleepFadeMultiplier = 0f
                audioEngine.setVolume(0f)
                audioEngine.stop()
                sleepTimer.cancel()
                sleepTimerRevision += 1
                sleepFadeMultiplier = 1f
                audioEngine.setVolume(userVolume)
                sleepTimerLabel = null
                playbackNotice = "Sleep timer selesai. Pemutaran dihentikan."
                break
            }

            val multiplier = SleepTimerController.calculateFadeVolume(remaining)
            sleepFadeMultiplier = multiplier
            audioEngine.setVolume((userVolume * multiplier))
            sleepTimerLabel = formatSleepTimerLabel(remaining)
            delay(if (remaining <= SleepTimerController.FADE_OUT_DURATION_MS) 250L else 1_000L)
        }
    }

    val rootPlayerState by audioEngine.player.state.collectAsState()

    LaunchedEffect(
        appSettings.autoMixEnabled,
        appSettings.autoPlayNext,
        appSettings.crossfadeSeconds,
        queueRevision,
        queueSnapshot.current?.id,
        loadedQueueItemId,
        sleepTimerRevision,
        partyState.inParty,
    ) {
        val currentTrack = queueSnapshot.current
        if (
            partyState.inParty ||
            !appSettings.autoMixEnabled ||
            !appSettings.autoPlayNext ||
            currentTrack == null ||
            loadedQueueItemId != currentTrack.id ||
            sleepTimer.snapshot().afterTrack ||
            !audioEngine.canCrossfade
        ) {
            audioEngine.cancelPreparedStandby()
            return@LaunchedEffect
        }

        val preparedTrack = queueController.nextForCrossfadePreview() ?: run {
            audioEngine.cancelPreparedStandby()
            return@LaunchedEffect
        }
        val originalCurrentId = currentTrack.id
        var promoted = false

        try {
            var durationMillis: Long? = null
            var waitedForDuration = 0
            while (durationMillis == null && waitedForDuration < 200) {
                if (queueController.snapshot().currentId != originalCurrentId) {
                    return@LaunchedEffect
                }
                val activeState = audioEngine.player.state.value
                if (
                    activeState.mediaStatus is MediaStatus.Error ||
                    activeState.mediaStatus == MediaStatus.Idle ||
                    activeState.mediaStatus == MediaStatus.Released
                ) {
                    return@LaunchedEffect
                }
                durationMillis = audioEngine.player.mediaProperties.value?.durationMillis
                if (durationMillis == null) {
                    delay(100L)
                    waitedForDuration++
                }
            }

            val totalDuration = durationMillis ?: return@LaunchedEffect
            val fadeDuration = appSettings.crossfadeSeconds * 1_000L
            if (DesktopAutoMixMath.startPositionMillis(totalDuration, appSettings.crossfadeSeconds) == null) {
                return@LaunchedEffect
            }

            when (preparedTrack.source) {
                PlaybackSource.YOUTUBE_MUSIC -> {
                    val stream = YouTubeMusicStreamResolver.resolve(preparedTrack.sourceId)
                    audioEngine.prepareStandbyRemoteStream(stream.url, stream.headers)
                }
                PlaybackSource.LOCAL_FILE -> {
                    audioEngine.prepareStandbyLocalFile(File(preparedTrack.sourceId))
                }
            }

            val preparedDuration = audioEngine.standbyDurationMillis
            if (
                audioEngine.standbyFailed ||
                !audioEngine.standbyReady ||
                preparedDuration == null ||
                preparedDuration <= fadeDuration ||
                queueController.snapshot().currentId != originalCurrentId
            ) {
                return@LaunchedEffect
            }

            // Wait for the exact crossfade window. If the current track ends first,
            // the ordinary auto-next handler remains responsible for the transition.
            while (true) {
                if (queueController.snapshot().currentId != originalCurrentId || audioEngine.standbyFailed) {
                    return@LaunchedEffect
                }
                val activeState = audioEngine.player.state.value
                if (
                    activeState.mediaStatus == MediaStatus.Ended ||
                    activeState.mediaStatus is MediaStatus.Error ||
                    activeState.mediaStatus == MediaStatus.Idle
                ) {
                    return@LaunchedEffect
                }
                val remaining = totalDuration - audioEngine.player.currentPositionMillis.value
                if (remaining <= fadeDuration) break
                delay(100L)
            }

            if (!audioEngine.beginCrossfade()) return@LaunchedEffect

            while (true) {
                if (
                    queueController.snapshot().currentId != originalCurrentId ||
                    audioEngine.standbyFailed ||
                    !audioEngine.standbyReady
                ) {
                    return@LaunchedEffect
                }
                val activeState = audioEngine.player.state.value
                if (
                    activeState.mediaStatus is MediaStatus.Error ||
                    activeState.mediaStatus == MediaStatus.Idle ||
                    activeState.mediaStatus == MediaStatus.Released
                ) {
                    return@LaunchedEffect
                }

                val progress = if (activeState.mediaStatus == MediaStatus.Ended) {
                    1f
                } else {
                    DesktopAutoMixMath.progress(
                        positionMillis = audioEngine.player.currentPositionMillis.value,
                        durationMillis = totalDuration,
                        crossfadeSeconds = appSettings.crossfadeSeconds,
                    )
                }
                audioEngine.updateCrossfade(progress)
                audioEngine.setCrossfadePlayback(
                    activeState.isPlaying || activeState.mediaStatus == MediaStatus.Ended,
                )
                if (progress >= 1f) break
                delay(50L)
            }

            val advancedTrack = queueController.advanceToCrossfadeItem(preparedTrack.id)
                ?: return@LaunchedEffect
            if (audioEngine.completeCrossfade()) {
                promoted = true
                loadedQueueItemId = advancedTrack.id
                currentFileName = advancedTrack.title
                playbackNotice = null
                refreshQueue()
            } else {
                // Keep queue and playback in sync if a backend cannot promote a prepared player.
                promoted = true
                refreshQueue()
                playQueueItem(advancedTrack)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // AutoMix is optional. Stream lookup or standby decoding failure falls back
            // to the existing end-of-track auto-next path without interrupting current audio.
        } finally {
            if (!promoted) {
                // Reset the prepared player only. The single end-state effect below
                // owns fallback advancement after an aborted/failed crossfade.
                audioEngine.abortCrossfade()
            }
        }
    }

    LaunchedEffect(
        rootPlayerState.mediaStatus,
        audioEngine.isCrossfading,
        sleepTimerRevision,
        appSettings.autoPlayNext,
        loadedQueueItemId,
        partyState.code,
        partyState.playback.autoplayEnabled,
        partyState.you?.isHost,
        localPlaybackOverride,
    ) {
        if (rootPlayerState.mediaStatus == MediaStatus.Ended && partyState.inParty && !localPlaybackOverride) {
            if (sleepTimer.snapshot().afterTrack) {
                sleepTimer.cancel()
                sleepTimerRevision += 1
                audioEngine.stop()
                audioEngine.setVolume(userVolume)
                playbackNotice = "Sleep timer selesai setelah lagu berakhir."
            } else if (partyState.playback.autoplayEnabled && partyState.you?.isHost == true) {
                // Only the host advances automatically. Followers wait for the
                // shared state so a slower local decoder cannot move the room back.
                partyClient.next()
            }
        } else if (
            rootPlayerState.mediaStatus == MediaStatus.Ended &&
            loadedQueueItemId == queueController.snapshot().currentId
        ) {
            if (audioEngine.isCrossfading) {
                // The prepared player is finishing the equal-power transition.
            } else if (sleepTimer.snapshot().afterTrack) {
                sleepTimer.cancel()
                sleepTimerRevision += 1
                audioEngine.stop()
                audioEngine.setVolume(userVolume)
                playbackNotice = "Sleep timer selesai setelah lagu berakhir."
            } else if (!appSettings.autoPlayNext) {
                playbackNotice = "Lagu selesai. Auto-next sedang dimatikan."
            } else {
                val next = queueController.next(autoAdvance = true)
                refreshQueue()
                if (next != null) {
                    playQueueItem(next)
                } else {
                    playbackNotice = "Antrian selesai."
                }
            }
        }
    }

    val destination = Destination.valueOf(selected)
    val activePalette = remember(appSettings.theme) {
        if (appSettings.theme == DesktopSettings.LIGHT_THEME) LightPalette else DarkPalette
    }

    CompositionLocalProvider(
        LocalMusikKuPalette provides activePalette,
        LocalDesktopLanguage provides DesktopLanguage.fromStoredValue(appSettings.language),
        LocalDesktopReduceMotion provides appSettings.reduceMotion,
    ) {
        MaterialTheme(colorScheme = activePalette.colorScheme) {
            Row(
            modifier = Modifier
                .fillMaxSize()
                .background(WindowInk)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Sidebar(
                selected = destination,
                onSelect = {
                    browseStack = emptyList()
                    selected = it.name
                },
                modifier = Modifier.width(224.dp).fillMaxHeight(),
            )

            Surface(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                color = MainSurface,
                shape = RoundedCornerShape(26.dp),
            ) {
                Column(Modifier.fillMaxSize()) {
                    TopBar(
                        destination = destination,
                        query = searchQuery,
                        onQueryChange = {
                            browseStack = emptyList()
                            searchQuery = it
                            selected = Destination.Search.name
                        },
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 30.dp),
                    ) {
                        if (browseStack.isNotEmpty()) {
                            MusicBrowseDetailPage(
                                browse = browseStack.last(),
                                onBack = { browseStack = browseStack.dropLast(1) },
                                onOpenBrowse = { browseStack = browseStack + it },
                                onPlayTrack = playTrack,
                                onEnqueueTrack = enqueueTrack,
                                onAddTrackToPlaylist = { track -> trackToAddToPlaylist = track },
                            )
                        } else {
                        when (destination) {
                            Destination.Home -> HomePage(
                                onSearch = { selected = Destination.Search.name },
                                onSearchQuery = { query ->
                                    searchQuery = query
                                    searchRequestRevision += 1
                                    selected = Destination.Search.name
                                },
                                onLibrary = { selected = Destination.Library.name },
                                onOffline = { selected = Destination.Offline.name },
                                onSpotifyImport = { selected = Destination.Spotify.name },
                                onPlayTrack = playTrack,
                                onEnqueueTrack = enqueueTrack,
                                onAddTrackToPlaylist = { track -> trackToAddToPlaylist = track },
                                onOpenBrowse = { browseStack = browseStack + it },
                                onOpenFile = openLocalFile,
                                playlistCount = playlists.size,
                                savedTrackCount = playlists.sumOf { it.tracks.size },
                                offlineCount = offlineTracks.size,
                            )
                            Destination.Explore -> ExplorePage(
                                onSearchQuery = { query ->
                                    searchQuery = query
                                    searchRequestRevision += 1
                                    selected = Destination.Search.name
                                },
                                onSpotifyImport = { selected = Destination.Spotify.name },
                                onPlayTrack = playTrack,
                                onEnqueueTrack = enqueueTrack,
                                onAddTrackToPlaylist = { track -> trackToAddToPlaylist = track },
                                onOpenBrowse = { browseStack = browseStack + it },
                            )
                            Destination.Search -> SearchPage(
                                query = searchQuery,
                                searchRequestRevision = searchRequestRevision,
                                onQueryChange = { searchQuery = it },
                                onPlayTrack = playTrack,
                                onEnqueueTrack = enqueueTrack,
                                onAddTrackToPlaylist = { track -> trackToAddToPlaylist = track },
                                onOpenBrowse = { browseStack = browseStack + it },
                            )
                            Destination.Lyrics -> LyricsPage(
                                track = displayedTrack,
                                positionMs = lyricsPositionMs,
                                onSeek = seekPlayback,
                            )
                            Destination.Spotify -> SpotifyImportPage(
                                onSavePlaylist = ::saveImportedPlaylist,
                                onPlayTrack = playTrack,
                                onEnqueueTrack = enqueueTrack,
                            )
                            Destination.Library -> LibraryPage(
                                playlists = playlists,
                                libraryError = libraryError,
                                libraryNotice = libraryNotice,
                                onSearch = { selected = Destination.Search.name },
                                onCreatePlaylist = { showCreatePlaylist = true },
                                onAddLocalFiles = ::addLocalFilesToPlaylist,
                                onDeletePlaylist = { playlistId ->
                                    persistLibrary(playlists.filterNot { it.id == playlistId })
                                },
                                onRemoveTrack = { playlistId, videoId ->
                                    val updated = playlists.map { playlist ->
                                        if (playlist.id == playlistId) {
                                            playlist.copy(tracks = playlist.tracks.filterNot { it.stableId == videoId })
                                        } else {
                                            playlist
                                        }
                                    }
                                    persistLibrary(updated)
                                },
                                onPlayTrack = playSavedTrack,
                            )
                            Destination.Offline -> OfflineLibraryPage(
                                tracks = offlineTracks,
                                storageBytes = offlineStorageBytes,
                                notice = offlineNotice,
                                onImportFiles = ::importOfflineAudio,
                                onPlayTrack = ::playOfflineAudio,
                                onRemoveTrack = ::removeOfflineAudio,
                            )
                            Destination.ListenTogether -> ListenTogetherPage(
                                client = partyClient,
                                state = partyState,
                            )
                            Destination.Settings -> SettingsPage(
                                preferences = appSettings,
                                audioEngine = audioEngine,
                                preferencesNotice = settingsNotice,
                                backupNotice = backupNotice,
                                onPreferencesChanged = { updated ->
                                    updateSettings(updated)
                                    userVolume = updated.preferredVolume
                                    audioEngine.setVolume(updated.preferredVolume * sleepFadeMultiplier)
                                },
                                onAudioOutputDeviceChanged = { deviceId ->
                                    updateSettings(appSettings.copy(audioOutputDevice = deviceId))
                                },
                                onEqualizerSettingsChanged = { enabled, bands ->
                                    updateSettings(
                                        appSettings.copy(
                                            equalizerEnabled = enabled,
                                            equalizerBands = bands,
                                        ),
                                    )
                                },
                                onReduceMotionChanged = { enabled ->
                                    updateSettings(appSettings.copy(reduceMotion = enabled))
                                },
                                onCreateBackup = ::createLibraryBackup,
                                onRestoreBackup = ::selectLibraryBackupToRestore,
                            )
                        }
                        }
                    }

                    PlayerDock(
                        engine = audioEngine,
                        currentTrack = displayedTrack,
                        fallbackTitle = when {
                            localPlaybackOverride -> currentFileName
                            partyState.inParty -> partyState.playback.track?.title ?: currentFileName
                            else -> lastPartyDisplayTrack?.title ?: currentFileName
                        },
                        notice = playbackNotice,
                        queueCount = if (partyState.inParty && !localPlaybackOverride) partyState.queue.items.size else queueSnapshot.queue.size,
                        shuffleEnabled = queueSnapshot.shuffleEnabled,
                        repeatMode = queueSnapshot.repeatMode,
                        canPrevious = if (partyState.inParty && !localPlaybackOverride) {
                            !partyState.controlsLocked && partyState.playback.queueIndex > 0
                        } else {
                            queueSnapshot.history.isNotEmpty()
                        },
                        canNext = if (partyState.inParty && !localPlaybackOverride) {
                            !partyState.controlsLocked && partyState.queue.items.isNotEmpty() &&
                                (partyState.playback.queueIndex < 0 || partyState.playback.queueIndex < partyState.queue.items.lastIndex)
                        } else {
                            queueSnapshot.canPlayNext
                        },
                        partyActive = partyState.inParty && !localPlaybackOverride,
                        controlsLocked = partyState.controlsLocked && !localPlaybackOverride,
                        onPrevious = playPrevious,
                        onNext = playNext,
                        onTogglePlayback = togglePlayback,
                        onSeekTo = seekPlayback,
                        onToggleShuffle = toggleShuffle,
                        onCycleRepeat = cycleRepeat,
                        onOpenQueue = { showQueueDialog = true },
                        onOpenLyrics = { selected = Destination.Lyrics.name },
                        sleepTimerLabel = sleepTimerLabel,
                        onOpenSleepTimer = { showSleepTimerDialog = true },
                        volume = userVolume,
                        onVolumeChanged = { requested ->
                            userVolume = requested
                            updateSettings(appSettings.copy(preferredVolume = requested), showFeedback = false)
                            audioEngine.setVolume(requested * sleepFadeMultiplier)
                        },
                        onOpenFile = openLocalFile,
                    )
                }
            }
        }

        trackToAddToPlaylist?.let { track ->
            PlaylistPickerDialog(
                track = track,
                playlists = playlists,
                onDismiss = { if (!showCreatePlaylist) trackToAddToPlaylist = null },
                onCreatePlaylist = { showCreatePlaylist = true },
                onAddToPlaylist = { playlistId -> addTrackToPlaylist(playlistId, track) },
            )
        }

        if (showSleepTimerDialog) {
            val timerSnapshot = sleepTimer.snapshot()
            SleepTimerDialog(
                currentMinutes = timerSnapshot.minutes,
                afterTrack = timerSnapshot.afterTrack,
                onDismiss = { showSleepTimerDialog = false },
                onStart = { minutes ->
                    sleepTimer.start(minutes)
                    sleepTimerRevision += 1
                    showSleepTimerDialog = false
                },
                onAfterTrack = {
                    sleepTimer.startAfterTrack()
                    sleepTimerRevision += 1
                    showSleepTimerDialog = false
                },
                onCancel = {
                    sleepTimer.cancel()
                    sleepTimerRevision += 1
                    showSleepTimerDialog = false
                },
            )
        }

        restoreCandidate?.let { backupFile ->
            AlertDialog(
                onDismissRequest = { restoreCandidate = null },
                title = { Text("Pulihkan backup?") },
                text = {
                    Text(
                        "Library dan koreksi manual Spotify saat ini akan diganti dengan data dari " +
                            backupFile.name + ". File musik asli tidak disalin; file lokal tetap memakai lokasi lamanya.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                },
                confirmButton = {
                    Button(onClick = ::restoreSelectedBackup) { Text("Pulihkan data") }
                },
                dismissButton = {
                    TextButton(onClick = { restoreCandidate = null }) { Text("Batal") }
                },
            )
        }

        if (showQueueDialog) {
            if (partyState.inParty && !localPlaybackOverride) {
                PartyQueueDialog(
                    items = partyState.queue.items,
                    currentIndex = partyState.playback.queueIndex,
                    controlsLocked = partyState.controlsLocked,
                    onSelect = { track ->
                        if (partyState.controlsLocked) {
                            playbackNotice = "Kontrol pemutaran sedang dipegang host room."
                        } else {
                            partyClient.setTrack(track, positionMs = 0L, isPlaying = true)
                            showQueueDialog = false
                        }
                    },
                    onDismiss = { showQueueDialog = false },
                )
            } else {
                PlaybackQueueDialog(
                    snapshot = queueSnapshot,
                    onDismiss = { showQueueDialog = false },
                    onPlayAt = { index ->
                        val selectedTrack = queueController.playAt(index)
                        if (selectedTrack != null) {
                            refreshQueue()
                            playQueueItem(selectedTrack)
                            showQueueDialog = false
                        }
                    },
                    onRemove = { itemId ->
                        if (queueController.removeUpcoming(itemId)) refreshQueue()
                    },
                    onClearUpcoming = {
                        queueController.clearUpcoming()
                        refreshQueue()
                    },
                )
            }
        }

        if (showCreatePlaylist) {
            CreatePlaylistDialog(
                onDismiss = {
                    showCreatePlaylist = false
                    trackToAddToPlaylist = null
                },
                onCreate = { name ->
                    val error = createPlaylist(name, trackToAddToPlaylist)
                    if (error == null) {
                        showCreatePlaylist = false
                        trackToAddToPlaylist = null
                    }
                    error
                },
            )
        }
    }
    }
}

@Composable
private fun Sidebar(
    selected: Destination,
    onSelect: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = SidebarColor,
        shape = RoundedCornerShape(26.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 22.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Brush.linearGradient(listOf(AccentPink, AccentLilac))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = WindowInk, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("MusikKu", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = PrimaryText)
                    Text("DESKTOP", color = MutedText, fontSize = 9.sp, letterSpacing = 2.2.sp)
                }
            }

            Spacer(Modifier.height(38.dp))
            Text(
                "WORKSPACE",
                color = MutedText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                modifier = Modifier.padding(start = 11.dp, bottom = 11.dp),
            )

            Destination.entries.forEach { item ->
                SidebarItem(
                    destination = item,
                    selected = selected == item,
                    onClick = { onSelect(item) },
                )
            }

            Spacer(Modifier.weight(1f))
            Surface(
                color = RaisedSurface,
                shape = RoundedCornerShape(19.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text("DESKTOP EDITION", color = AccentPink, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Text("Dibangun untuk layar yang lebih luas.", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text("Tahap 5 · YouTube Music", color = MutedText, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun SidebarItem(
    destination: Destination,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container = if (selected) Color(0xFF322633) else Color.Transparent
    val content = if (selected) AccentPink else MutedText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(destination.icon, contentDescription = null, tint = content, modifier = Modifier.size(19.dp))
        Text(
            destination.label,
            color = if (selected) PrimaryText else MutedText,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 13.sp,
        )
        Spacer(Modifier.weight(1f))
        if (selected) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(AccentPink))
        }
    }
}

@Composable
private fun TopBar(
    destination: Destination,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(destination.eyebrow, color = AccentPink, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
            Text(destination.label, color = PrimaryText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.width(340.dp),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = PrimaryText, fontSize = 12.sp),
            placeholder = { Text("Cari lagu, album, atau artis...", color = MutedText, fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MutedText, modifier = Modifier.size(18.dp)) },
            shape = RoundedCornerShape(15.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = RaisedSurface,
                unfocusedContainerColor = RaisedSurface,
                focusedBorderColor = AccentPink.copy(alpha = 0.55f),
                unfocusedBorderColor = Color.Transparent,
                cursorColor = AccentPink,
            ),
        )
    }
}

@Composable
private fun HomePage(
    onSearch: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onLibrary: () -> Unit,
    onOffline: () -> Unit,
    onSpotifyImport: () -> Unit,
    onPlayTrack: (MusicSearchEntry.Track) -> Unit,
    onEnqueueTrack: (MusicSearchEntry.Track) -> Unit,
    onAddTrackToPlaylist: (MusicSearchEntry.Track) -> Unit,
    onOpenBrowse: (MusicSearchEntry.Browse) -> Unit,
    onOpenFile: () -> Unit,
    playlistCount: Int,
    savedTrackCount: Int,
    offlineCount: Int,
) {
    var discoveryRevision by rememberSaveable { mutableStateOf(0) }
    var discoverySections by remember { mutableStateOf<List<MusicHomeSection>>(emptyList()) }
    var discoveryLoading by remember { mutableStateOf(true) }
    var discoveryError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(discoveryRevision) {
        discoveryLoading = true
        discoveryError = null
        try {
            discoverySections = YouTubeMusicSearchRepository.homeDiscoveryShelves(
                forceRefresh = discoveryRevision > 0,
            )
            if (discoverySections.isEmpty()) {
                discoveryError = "Katalog musik belum mengirim rak publik. Coba muat ulang atau cari musik secara manual."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            discoverySections = emptyList()
            discoveryError = "Rak musik gagal dimuat. Periksa koneksi lalu coba lagi."
        } finally {
            discoveryLoading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF55384F), Color(0xFF302B49), Color(0xFF20283A)),
                    ),
                )
                .padding(horizontal = 34.dp, vertical = 32.dp),
        ) {
            Column(
                modifier = Modifier.width(560.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Surface(color = Color.White.copy(alpha = 0.12f), shape = CircleShape) {
                    Text(
                        "YOUR MUSIC, YOUR SPACE",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        color = Color(0xFFFFDDEB),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                    )
                }
                Text(
                    "Semua musikmu.\nSatu tempat.",
                    color = Color.White,
                    fontSize = 35.sp,
                    lineHeight = 41.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Cari dan putar musik dari YouTube Music tanpa login. Simpan lagu ke playlist lokal, lalu lanjutkan ke lirik, antrian, dan Listen Together.",
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Button(
                        onClick = onSearch,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPink, contentColor = WindowInk),
                        shape = RoundedCornerShape(13.dp),
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cari musik", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onOpenFile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.13f),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(13.dp),
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buka file lokal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 26.dp)
                    .size(174.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(AccentPink.copy(alpha = 0.38f), AccentLilac.copy(alpha = 0.12f), Color.Transparent),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.76f), modifier = Modifier.size(76.dp))
            }
        }

        ExploreCategorySection(
            title = "Cari cepat berdasarkan genre",
            categories = DesktopExploreCatalog.genres.take(6),
            onSearch = onSearchQuery,
        )

        HomeDiscoveryShelfSection(
            sections = discoverySections,
            isLoading = discoveryLoading,
            error = discoveryError,
            onRefresh = { discoveryRevision += 1 },
            onPlayTrack = onPlayTrack,
            onEnqueueTrack = onEnqueueTrack,
            onAddTrackToPlaylist = onAddTrackToPlaylist,
            onOpenBrowse = onOpenBrowse,
            onSearch = onSearch,
        )

        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text("Koleksi di perangkat ini", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeMetricCard("Playlist lokal", playlistCount.toString(), Modifier.weight(1f))
                HomeMetricCard("Lagu tersimpan", savedTrackCount.toString(), Modifier.weight(1f))
                HomeMetricCard("File offline", offlineCount.toString(), Modifier.weight(1f))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FeatureCard(
                title = "Koleksi pribadi",
                description = "Buka playlist lokal dan lanjutkan musik yang sudah kamu simpan.",
                icon = Icons.Default.Album,
                action = "Buka Library",
                onClick = onLibrary,
                modifier = Modifier.weight(1f),
            )
            FeatureCard(
                title = "Koleksi offline",
                description = "Kelola salinan file audio yang disimpan di folder MusikKu.",
                icon = Icons.Default.FolderOpen,
                action = "Lihat koleksi offline",
                onClick = onOffline,
                modifier = Modifier.weight(1f),
            )
        }

        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Punya playlist Spotify publik?", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text("Impor lagu yang cocok ke playlist lokal tanpa login Spotify.", color = MutedText, fontSize = 10.sp)
                }
                TextButton(onClick = onSpotifyImport) {
                    Text("Impor Spotify", color = AccentPink, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun HomeDiscoveryShelfSection(
    sections: List<MusicHomeSection>,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onPlayTrack: (MusicSearchEntry.Track) -> Unit,
    onEnqueueTrack: (MusicSearchEntry.Track) -> Unit,
    onAddTrackToPlaylist: (MusicSearchEntry.Track) -> Unit,
    onOpenBrowse: (MusicSearchEntry.Browse) -> Unit,
    onSearch: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Rekomendasi dari YouTube Music", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Katalog publik · tanpa login", color = MutedText, fontSize = 10.sp)
            }
            TextButton(onClick = onRefresh, enabled = !isLoading) {
                Text("Muat ulang", color = AccentPink, fontSize = 10.sp)
            }
        }

        if (isLoading && sections.isEmpty()) {
            Surface(color = RaisedSurface, shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentPink, strokeWidth = 2.dp)
                    Text("Memuat pilihan musik...", color = MutedText, fontSize = 11.sp)
                }
            }
        }

        error?.let { message ->
            Surface(color = RaisedSurface, shape = RoundedCornerShape(15.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(message, modifier = Modifier.weight(1f), color = MutedText, fontSize = 10.sp, lineHeight = 16.sp)
                    TextButton(onClick = onSearch) {
                        Text("Cari musik", color = AccentPink, fontSize = 10.sp)
                    }
                }
            }
        }

        sections.forEach { section ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(section.title, color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                section.entries.forEach { entry ->
                    when (entry) {
                        is MusicSearchEntry.Track -> SearchResultRow(
                            title = entry.title,
                            subtitle = listOf(entry.artist, entry.durationText).filterNotNull().joinToString(" • "),
                            type = "LAGU",
                            icon = Icons.Default.MusicNote,
                            onPlay = { onPlayTrack(entry) },
                            onEnqueue = { onEnqueueTrack(entry) },
                            onAddToPlaylist = { onAddTrackToPlaylist(entry) },
                            onOpen = { openExternalUrl("https://music.youtube.com/watch?v=${entry.videoId}") },
                        )
                        is MusicSearchEntry.Browse -> SearchResultRow(
                            title = entry.title,
                            subtitle = entry.subtitle,
                            type = when (entry.type) {
                                MusicBrowseType.ALBUM -> "ALBUM"
                                MusicBrowseType.ARTIST -> "ARTIS"
                                MusicBrowseType.PLAYLIST -> "PLAYLIST"
                                MusicBrowseType.OTHER -> "MUSIK"
                            },
                            icon = when (entry.type) {
                                MusicBrowseType.ALBUM -> Icons.Default.Album
                                MusicBrowseType.ARTIST -> Icons.Default.Groups
                                MusicBrowseType.PLAYLIST -> Icons.Default.QueueMusic
                                MusicBrowseType.OTHER -> Icons.Default.MusicNote
                            },
                            onOpen = { onOpenBrowse(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = RaisedSurface, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, color = PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(label, color = MutedText, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ExploreCategorySection(
    title: String,
    categories: List<ExploreCategory>,
    onSearch: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        categories.chunked(3).forEach { rowCategories ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowCategories.forEach { category ->
                    FilterChip(
                        selected = false,
                        onClick = { onSearch(category.searchQuery) },
                        label = { Text(category.label, fontSize = 10.sp) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureCard(
    title: String,
    description: String,
    icon: ImageVector,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = RaisedSurface,
        shape = RoundedCornerShape(21.dp),
    ) {
        Column(
            modifier = Modifier.padding(19.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF342B3B)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = AccentPink, modifier = Modifier.size(19.dp))
            }
            Text(title, color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = MutedText, fontSize = 11.sp, lineHeight = 17.sp, minLines = 2)
            Text(
                action + "  →",
                color = AccentPink,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SmallStatusCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = RaisedSurface, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            Text(subtitle, color = MutedText, fontSize = 10.sp)
            Text("DALAM RENCANA", color = AccentLilac, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun ExplorePage(
    onSearchQuery: (String) -> Unit,
    onSpotifyImport: () -> Unit,
    onPlayTrack: (MusicSearchEntry.Track) -> Unit,
    onEnqueueTrack: (MusicSearchEntry.Track) -> Unit,
    onAddTrackToPlaylist: (MusicSearchEntry.Track) -> Unit,
    onOpenBrowse: (MusicSearchEntry.Browse) -> Unit,
) {
    var reloadRevision by remember { mutableStateOf(0) }
    var categories by remember { mutableStateOf<List<MusicMoodGenreSection>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<MusicMoodGenre?>(null) }
    var categoryReloadRevision by remember { mutableStateOf(0) }
    var categoryEntries by remember { mutableStateOf<List<MusicSearchEntry>>(emptyList()) }
    var categoryIsLoading by remember { mutableStateOf(false) }
    var categoryLoadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadRevision) {
        isLoading = true
        loadError = null
        try {
            categories = YouTubeMusicSearchRepository.moodAndGenres()
            if (categories.isEmpty()) {
                loadError = "YouTube Music belum mengirim kategori Explore."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            categories = emptyList()
            loadError = "Kategori YouTube Music gagal dimuat. Coba lagi atau gunakan pintasan pencarian."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(selectedCategory?.browseId, selectedCategory?.params, categoryReloadRevision) {
        val category = selectedCategory
        if (category == null) {
            categoryEntries = emptyList()
            categoryLoadError = null
            categoryIsLoading = false
            return@LaunchedEffect
        }

        categoryIsLoading = true
        categoryLoadError = null
        categoryEntries = emptyList()
        try {
            val page = YouTubeMusicSearchRepository.browseCategory(category.browseId, category.params)
            categoryEntries = page.entries
            if (page.entries.isEmpty()) {
                categoryLoadError = "Kategori ini belum mengirim daftar lagu atau playlist."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            categoryEntries = emptyList()
            categoryLoadError = "Isi kategori gagal dimuat. Periksa koneksi lalu coba lagi."
        } finally {
            categoryIsLoading = false
        }
    }


    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Jelajahi musik", color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Kategori genre dan suasana diambil langsung dari katalog YouTube Music dalam mode guest. Tidak perlu login.",
                    color = MutedText,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
            }
            TextButton(onClick = { reloadRevision += 1 }, enabled = !isLoading) {
                Text("Muat ulang", color = AccentPink, fontSize = 10.sp)
            }
        }

        Surface(color = Color(0xFF24332F), shape = RoundedCornerShape(15.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF9FE0C8), modifier = Modifier.size(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("YouTube Music · Guest", color = Color(0xFFB7E8D6), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Pilih kategori untuk langsung mencari lagu yang sesuai.", color = Color(0xFFD3E9E1), fontSize = 10.sp)
                }
            }
        }

        if (isLoading && categories.isEmpty()) {
            Surface(color = RaisedSurface, shape = RoundedCornerShape(17.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentPink, strokeWidth = 2.dp)
                    Text("Memuat kategori musik dari YouTube Music...", color = MutedText, fontSize = 11.sp)
                }
            }
        }

        loadError?.let { message ->
            Surface(color = Color(0xFF3A252D), shape = RoundedCornerShape(14.dp)) {
                Text(
                    message,
                    color = Color(0xFFFFC5D0),
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                )
            }
        }

        val activeCategory = selectedCategory
        if (activeCategory == null) {
            if (categories.isNotEmpty()) {
                categories.forEach { section ->
                    ExploreServerCategorySection(
                        title = section.title,
                        categories = section.items,
                        onCategoryClick = { selectedCategory = it },
                    )
                }
            } else if (!isLoading) {
                Text("PINTASAN PENCARIAN", color = MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                ExploreCategorySection("GENRE", DesktopExploreCatalog.genres, onSearchQuery)
                ExploreCategorySection("SUASANA", DesktopExploreCatalog.moods, onSearchQuery)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { selectedCategory = null }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Kembali", tint = PrimaryText)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(activeCategory.title, color = PrimaryText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("Dari katalog YouTube Music", color = MutedText, fontSize = 10.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onSearchQuery(activeCategory.title) }) {
                        Text("Cari kategori", color = AccentPink, fontSize = 10.sp)
                    }
                    TextButton(onClick = { categoryReloadRevision += 1 }, enabled = !categoryIsLoading) {
                        Text("Muat ulang", color = AccentPink, fontSize = 10.sp)
                    }
                }
            }

            if (categoryIsLoading && categoryEntries.isEmpty()) {
                Surface(color = RaisedSurface, shape = RoundedCornerShape(17.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentPink, strokeWidth = 2.dp)
                        Text("Memuat isi kategori...", color = MutedText, fontSize = 11.sp)
                    }
                }
            }

            categoryLoadError?.let { message ->
                Surface(color = Color(0xFF3A252D), shape = RoundedCornerShape(14.dp)) {
                    Text(
                        message,
                        color = Color(0xFFFFC5D0),
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                    )
                }
            }

            categoryEntries.forEach { entry ->
                when (entry) {
                    is MusicSearchEntry.Track -> SearchResultRow(
                        title = entry.title,
                        subtitle = listOf(entry.artist, entry.durationText).filterNotNull().joinToString(" • "),
                        type = "LAGU",
                        icon = Icons.Default.MusicNote,
                        onPlay = { onPlayTrack(entry) },
                        onEnqueue = { onEnqueueTrack(entry) },
                        onAddToPlaylist = { onAddTrackToPlaylist(entry) },
                        onOpen = {
                            openExternalUrl("https://music.youtube.com/watch?v=${entry.videoId}")
                                ?.let { categoryLoadError = it }
                        },
                    )
                    is MusicSearchEntry.Browse -> SearchResultRow(
                        title = entry.title,
                        subtitle = entry.subtitle,
                        type = when (entry.type) {
                            MusicBrowseType.ALBUM -> "ALBUM"
                            MusicBrowseType.ARTIST -> "ARTIS"
                            MusicBrowseType.PLAYLIST -> "PLAYLIST"
                            MusicBrowseType.OTHER -> "MUSIK"
                        },
                        icon = when (entry.type) {
                            MusicBrowseType.ALBUM -> Icons.Default.Album
                            MusicBrowseType.ARTIST -> Icons.Default.Groups
                            MusicBrowseType.PLAYLIST -> Icons.Default.QueueMusic
                            MusicBrowseType.OTHER -> Icons.Default.MusicNote
                        },
                        onOpen = { onOpenBrowse(entry) },
                    )
                }
            }
        }

        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Impor playlist publik Spotify", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("Pindahkan lagu yang cocok ke playlist lokal MusikKu.", color = MutedText, fontSize = 10.sp)
                }
                Button(
                    onClick = onSpotifyImport,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink, contentColor = WindowInk),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Buka impor", fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun ExploreServerCategorySection(
    title: String,
    categories: List<MusicMoodGenre>,
    onCategoryClick: (MusicMoodGenre) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        categories.chunked(3).forEach { rowCategories ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowCategories.forEach { category ->
                    FilterChip(
                        selected = false,
                        onClick = { onCategoryClick(category) },
                        label = { Text(category.title, fontSize = 10.sp) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
                repeat(3 - rowCategories.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SearchPage(
    query: String,
    searchRequestRevision: Int,
    onQueryChange: (String) -> Unit,
    onPlayTrack: (MusicSearchEntry.Track) -> Unit,
    onEnqueueTrack: (MusicSearchEntry.Track) -> Unit,
    onAddTrackToPlaylist: (MusicSearchEntry.Track) -> Unit,
    onOpenBrowse: (MusicSearchEntry.Browse) -> Unit,
) {
    var selectedFilterName by rememberSaveable { mutableStateOf(MusicSearchFilter.SONGS.name) }
    val selectedFilter = MusicSearchFilter.valueOf(selectedFilterName)
    var entries by remember { mutableStateOf<List<MusicSearchEntry>>(emptyList()) }
    var continuation by remember { mutableStateOf<String?>(null) }
    var searchedQuery by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun search(filter: MusicSearchFilter, append: Boolean = false) {
        val term = if (append) searchedQuery else query.trim()
        if (term.isBlank()) {
            errorMessage = "Masukkan judul lagu atau nama artis terlebih dahulu."
            return
        }
        if (append && continuation.isNullOrBlank()) return

        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                val page = if (append) {
                    YouTubeMusicSearchRepository.nextPage(continuation.orEmpty(), filter)
                } else {
                    YouTubeMusicSearchRepository.search(term, filter)
                }
                entries = if (append) {
                    (entries + page.entries).distinctBy { entry ->
                        when (entry) {
                            is MusicSearchEntry.Track -> "track:${entry.videoId}"
                            is MusicSearchEntry.Browse -> "browse:${entry.browseId}"
                        }
                    }
                } else {
                    page.entries
                }
                continuation = page.continuation
                searchedQuery = term
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errorMessage = error.message ?: "Pencarian YouTube Music gagal."
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(searchRequestRevision) {
        if (searchRequestRevision > 0 && query.isNotBlank()) {
            selectedFilterName = MusicSearchFilter.SONGS.name
            search(MusicSearchFilter.SONGS)
        }
    }

    fun openResult(url: String) {
        val failure = openExternalUrl(url)
        if (failure != null) errorMessage = failure
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Temukan musik", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 25.sp)
                Text("Cari lagu, album, artis, dan playlist dari YouTube Music.", color = MutedText, fontSize = 11.sp)
            }
            Surface(color = Color(0xFF24332F), shape = CircleShape) {
                Text(
                    "GUEST · TANPA LOGIN",
                    color = Color(0xFF9FE0C8),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Nama lagu, album, atau artis...", color = MutedText, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MutedText) },
                shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = RaisedSurface,
                    unfocusedContainerColor = RaisedSurface,
                    focusedBorderColor = AccentPink.copy(alpha = 0.55f),
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = AccentPink,
                ),
            )
            Button(
                onClick = { search(selectedFilter) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = AccentPink, contentColor = WindowInk),
                shape = RoundedCornerShape(13.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        color = WindowInk,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Cari", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            MusicSearchFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilterName = filter.name },
                    label = {
                        Text(
                            when (filter) {
                                MusicSearchFilter.ALL -> "All"
                                MusicSearchFilter.SONGS -> "Songs"
                                MusicSearchFilter.ALBUMS -> "Albums"
                                MusicSearchFilter.ARTISTS -> "Artists"
                                MusicSearchFilter.PLAYLISTS -> "Playlists"
                            },
                            fontSize = 10.sp,
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }

        if (errorMessage != null) {
            Surface(color = Color(0xFF3A252D), shape = RoundedCornerShape(14.dp)) {
                Text(
                    errorMessage.orEmpty(),
                    color = Color(0xFFFFC5D0),
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                )
            }
        }

        if (searchedQuery.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Hasil untuk “$searchedQuery”", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text("${entries.size} hasil ditemukan", color = MutedText, fontSize = 10.sp)
                }
                Text("YOUTUBE MUSIC", color = AccentLilac, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }

            if (entries.isEmpty() && !isLoading && errorMessage == null) {
                EmptySearchState()
            }

            entries.forEach { entry ->
                when (entry) {
                    is MusicSearchEntry.Track -> SearchResultRow(
                        title = entry.title,
                        subtitle = listOf(entry.artist, entry.durationText).filterNotNull().joinToString(" • "),
                        type = "SONG",
                        icon = Icons.Default.MusicNote,
                        onPlay = { onPlayTrack(entry) },
                        onEnqueue = { onEnqueueTrack(entry) },
                        onAddToPlaylist = { onAddTrackToPlaylist(entry) },
                        onOpen = { openResult("https://music.youtube.com/watch?v=${entry.videoId}") },
                    )
                    is MusicSearchEntry.Browse -> SearchResultRow(
                        title = entry.title,
                        subtitle = entry.subtitle,
                        type = when (entry.type) {
                            MusicBrowseType.ALBUM -> "ALBUM"
                            MusicBrowseType.ARTIST -> "ARTIST"
                            MusicBrowseType.PLAYLIST -> "PLAYLIST"
                            MusicBrowseType.OTHER -> "MUSIC"
                        },
                        icon = Icons.Default.Album,
                        onOpen = { onOpenBrowse(entry) },
                    )
                }
            }

            if (continuation != null) {
                Button(
                    onClick = { search(selectedFilter, append = true) },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = RaisedSurface, contentColor = PrimaryText),
                    shape = RoundedCornerShape(13.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = AccentPink, strokeWidth = 2.dp)
                    } else {
                        Text("Muat lagi", fontSize = 11.sp)
                    }
                }
            }
        } else {
            EmptySearchState()
        }
    }
}

@Composable
private fun MusicBrowseDetailPage(
    browse: MusicSearchEntry.Browse,
    onBack: () -> Unit,
    onOpenBrowse: (MusicSearchEntry.Browse) -> Unit,
    onPlayTrack: (MusicSearchEntry.Track) -> Unit,
    onEnqueueTrack: (MusicSearchEntry.Track) -> Unit,
    onAddTrackToPlaylist: (MusicSearchEntry.Track) -> Unit,
) {
    var reloadRevision by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf<List<MusicSearchEntry>>(emptyList()) }
    var continuation by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    var loadMoreJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(browse.browseId, reloadRevision) {
        loadMoreJob?.cancel()
        loadMoreJob = null
        continuation = null
        loadMoreError = null
        isLoadingMore = false
        isLoading = true
        errorMessage = null
        entries = emptyList()
        try {
            val page = YouTubeMusicSearchRepository.browseCategory(browse.browseId, null)
            entries = page.entries
            continuation = page.continuation
            if (page.entries.isEmpty()) {
                errorMessage = "Halaman ini belum mengirim daftar lagu musik."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            errorMessage = "Gagal memuat halaman musik. Periksa koneksi lalu coba lagi."
        } finally {
            isLoading = false
        }
    }

    fun loadMore() {
        val token = continuation ?: return
        if (isLoadingMore) return
        loadMoreJob?.cancel()
        loadMoreJob = scope.launch {
            isLoadingMore = true
            loadMoreError = null
            try {
                val page = YouTubeMusicSearchRepository.nextBrowsePage(token)
                val seen = entries.map { entry ->
                    when (entry) {
                        is MusicSearchEntry.Track -> "track:${entry.videoId}"
                        is MusicSearchEntry.Browse -> "browse:${entry.browseId}"
                    }
                }.toMutableSet()
                val newEntries = page.entries.filter { entry ->
                    val id = when (entry) {
                        is MusicSearchEntry.Track -> "track:${entry.videoId}"
                        is MusicSearchEntry.Browse -> "browse:${entry.browseId}"
                    }
                    seen.add(id)
                }
                entries = entries + newEntries
                continuation = page.continuation
                if (newEntries.isEmpty() && page.continuation == token) {
                    continuation = null
                    loadMoreError = "Tidak ada hasil baru dari katalog."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadMoreError = "Gagal memuat lanjutan katalog. Coba lagi."
            } finally {
                isLoadingMore = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Kembali", tint = AccentLilac)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        browse.title,
                        color = PrimaryText,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when (browse.type) {
                            MusicBrowseType.ALBUM -> "ALBUM"
                            MusicBrowseType.ARTIST -> "ARTIS"
                            MusicBrowseType.PLAYLIST -> "PLAYLIST"
                            MusicBrowseType.OTHER -> "MUSIK"
                        },
                        color = AccentLilac,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                    )
                }
            }
            TextButton(
                onClick = {
                    openExternalUrl("https://music.youtube.com/browse/${browse.browseId}")
                        ?.let { errorMessage = it }
                },
            ) {
                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = AccentPink, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("YouTube Music", color = AccentPink, fontSize = 10.sp)
            }
        }

        if (browse.subtitle.isNotBlank()) {
            Text(browse.subtitle, color = MutedText, fontSize = 11.sp, lineHeight = 17.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Isi katalog", color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { reloadRevision += 1 }, enabled = !isLoading) {
                Text("Muat ulang", color = AccentPink, fontSize = 10.sp)
            }
        }

        if (isLoading && entries.isEmpty()) {
            Surface(color = RaisedSurface, shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentPink, strokeWidth = 2.dp)
                    Text("Memuat halaman musik...", color = MutedText, fontSize = 11.sp)
                }
            }
        }

        errorMessage?.let { message ->
            Surface(color = RaisedSurface, shape = RoundedCornerShape(14.dp)) {
                Text(
                    message,
                    color = MutedText,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                )
            }
        }

        entries.forEach { entry ->
            when (entry) {
                is MusicSearchEntry.Track -> SearchResultRow(
                    title = entry.title,
                    subtitle = listOf(entry.artist, entry.durationText).filterNotNull().joinToString(" • "),
                    type = "LAGU",
                    icon = Icons.Default.MusicNote,
                    onPlay = { onPlayTrack(entry) },
                    onEnqueue = { onEnqueueTrack(entry) },
                    onAddToPlaylist = { onAddTrackToPlaylist(entry) },
                    onOpen = {
                        openExternalUrl("https://music.youtube.com/watch?v=${entry.videoId}")
                            ?.let { errorMessage = it }
                    },
                )
                is MusicSearchEntry.Browse -> SearchResultRow(
                    title = entry.title,
                    subtitle = entry.subtitle,
                    type = when (entry.type) {
                        MusicBrowseType.ALBUM -> "ALBUM"
                        MusicBrowseType.ARTIST -> "ARTIS"
                        MusicBrowseType.PLAYLIST -> "PLAYLIST"
                        MusicBrowseType.OTHER -> "MUSIK"
                    },
                    icon = when (entry.type) {
                        MusicBrowseType.ALBUM -> Icons.Default.Album
                        MusicBrowseType.ARTIST -> Icons.Default.Groups
                        MusicBrowseType.PLAYLIST -> Icons.Default.QueueMusic
                        MusicBrowseType.OTHER -> Icons.Default.MusicNote
                    },
                    onOpen = { onOpenBrowse(entry) },
                )
            }
        }
        loadMoreError?.let { message ->
            Surface(color = RaisedSurface, shape = RoundedCornerShape(14.dp)) {
                Text(
                    message,
                    color = MutedText,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }

        if (continuation != null) {
            Button(
                onClick = ::loadMore,
                enabled = !isLoadingMore,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = RaisedSurface, contentColor = PrimaryText),
                shape = RoundedCornerShape(13.dp),
            ) {
                if (isLoadingMore) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = AccentPink, strokeWidth = 2.dp)
                } else {
                    Text("Muat lagi isi katalog", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptySearchState() {
    Surface(color = RaisedSurface, shape = RoundedCornerShape(20.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = AccentLilac, modifier = Modifier.size(30.dp))
            Text("Siap mencari musik", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Masukkan kata kunci lalu tekan Cari. Hasil lagu hanya menampilkan audio musik, bukan video atau episode podcast.",
                color = MutedText,
                fontSize = 11.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun SearchResultRow(
    title: String,
    subtitle: String,
    type: String,
    icon: ImageVector,
    onPlay: (() -> Unit)? = null,
    onEnqueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpen: () -> Unit,
) {
    Surface(color = RaisedSurface, shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF342B3B)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = AccentPink, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    color = PrimaryText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle.ifBlank { "YouTube Music" },
                    color = MutedText,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(type, color = AccentLilac, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            if (onPlay != null) {
                IconButton(onClick = onPlay) {
                    Icon(Icons.Default.PlayArrow, contentDescription = translateDesktopText("Putar di MusikKu", LocalDesktopLanguage.current), tint = AccentPink)
                }
            }
            if (onEnqueue != null) {
                IconButton(onClick = onEnqueue) {
                    Icon(Icons.Default.QueueMusic, contentDescription = translateDesktopText("Tambahkan ke antrian", LocalDesktopLanguage.current), tint = AccentLilac)
                }
            }
            if (onAddToPlaylist != null) {
                IconButton(onClick = onAddToPlaylist) {
                    Icon(Icons.Default.PlaylistAdd, contentDescription = translateDesktopText("Tambahkan ke playlist", LocalDesktopLanguage.current), tint = AccentLilac)
                }
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.Default.OpenInNew, contentDescription = translateDesktopText("Buka di YouTube Music", LocalDesktopLanguage.current), tint = MutedText)
            }
        }
    }
}

private fun openExternalUrl(url: String): String? = runCatching {
    check(Desktop.isDesktopSupported()) { "Browser eksternal tidak tersedia di komputer ini." }
    Desktop.getDesktop().browse(URI(url))
}.exceptionOrNull()?.message

@Composable
private fun LibraryPage(
    playlists: List<DesktopPlaylist>,
    libraryError: String?,
    libraryNotice: String?,
    onSearch: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onAddLocalFiles: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrack: (String, String) -> Unit,
    onPlayTrack: (DesktopSavedTrack) -> Unit,
) {
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Perpustakaan musikmu", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 25.sp)
                Text(
                    "${playlists.size} playlist · ${playlists.sumOf { it.tracks.size }} lagu tersimpan di komputer ini",
                    color = MutedText,
                    fontSize = 11.sp,
                )
            }
            TextButton(onClick = onCreatePlaylist) {
                Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = AccentPink)
                Spacer(Modifier.width(5.dp))
                Text("Playlist baru", color = AccentPink, fontSize = 11.sp)
            }
        }

        if (libraryError != null) {
            Surface(color = Color(0xFF3A252D), shape = RoundedCornerShape(13.dp)) {
                Text(
                    libraryError,
                    color = Color(0xFFFFC5D0),
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.fillMaxWidth().padding(13.dp),
                )
            }
        }

        if (libraryNotice != null) {
            Surface(color = Color(0xFF24332F), shape = RoundedCornerShape(13.dp)) {
                Text(
                    libraryNotice,
                    color = Color(0xFF9FE0C8),
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }

        if (selectedPlaylist != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                IconButton(onClick = { selectedPlaylistId = null }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = translateDesktopText("Kembali ke playlist", LocalDesktopLanguage.current), tint = AccentLilac)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(selectedPlaylist.name, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text("${selectedPlaylist.tracks.size} lagu", color = MutedText, fontSize = 10.sp)
                }
                IconButton(onClick = {
                    onDeletePlaylist(selectedPlaylist.id)
                    selectedPlaylistId = null
                }) {
                    Icon(Icons.Default.Delete, contentDescription = translateDesktopText("Hapus playlist", LocalDesktopLanguage.current), tint = MutedText)
                }
            }

            TextButton(onClick = { onAddLocalFiles(selectedPlaylist.id) }) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = AccentPink)
                Spacer(Modifier.width(6.dp))
                Text("Tambah file lokal", color = AccentPink, fontSize = 11.sp)
            }

            if (selectedPlaylist.tracks.isEmpty()) {
                Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(25.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = AccentLilac, modifier = Modifier.size(26.dp))
                        Text("Playlist ini masih kosong", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Tambahkan file audio dari komputer atau cari lagu YouTube Music.", color = MutedText, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onAddLocalFiles(selectedPlaylist.id) }) { Text("Pilih file", color = AccentPink) }
                            TextButton(onClick = onSearch) { Text("Cari musik", color = AccentLilac) }
                        }
                    }
                }
            } else {
                selectedPlaylist.tracks.forEach { track ->
                    Surface(color = RaisedSurface, shape = RoundedCornerShape(14.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF342B3B)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = AccentPink, modifier = Modifier.size(18.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(track.title, color = PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOf(track.artist, track.durationText).filterNotNull().filter(String::isNotBlank).joinToString(" · "),
                                    color = MutedText,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onPlayTrack(track) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = translateDesktopText("Putar lagu", LocalDesktopLanguage.current), tint = AccentPink)
                            }
                            track.videoId?.let { videoId ->
                                IconButton(onClick = onOpenTrackInBrowser(videoId)) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = translateDesktopText("Buka di YouTube Music", LocalDesktopLanguage.current), tint = MutedText)
                                }
                            }
                            IconButton(onClick = { onRemoveTrack(selectedPlaylist.id, track.stableId) }) {
                                Icon(Icons.Default.Delete, contentDescription = translateDesktopText("Hapus lagu dari playlist", LocalDesktopLanguage.current), tint = MutedText)
                            }
                        }
                    }
                }
            }
        } else if (playlists.isEmpty()) {
            Surface(color = RaisedSurface, shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 38.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF342B3B)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Album, contentDescription = null, tint = AccentPink, modifier = Modifier.size(28.dp))
                    }
                    Text("Belum ada playlist", color = PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Buat playlist lokal untuk file audio komputer atau lagu YouTube Music. Koleksi ini tetap tersimpan tanpa login.", color = MutedText, fontSize = 11.sp, lineHeight = 18.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onCreatePlaylist, colors = ButtonDefaults.buttonColors(containerColor = AccentPink, contentColor = WindowInk)) {
                            Text("Buat playlist", fontSize = 11.sp)
                        }
                        TextButton(onClick = onSearch) { Text("Cari musik", color = AccentLilac, fontSize = 11.sp) }
                    }
                }
            }
        } else {
            playlists.forEach { playlist ->
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { selectedPlaylistId = playlist.id },
                    color = RaisedSurface,
                    shape = RoundedCornerShape(17.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF342B3B)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Album, contentDescription = null, tint = AccentPink, modifier = Modifier.size(23.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(playlist.name, color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.tracks.size} lagu · playlist lokal", color = MutedText, fontSize = 10.sp)
                        }
                        Icon(Icons.Default.OpenInNew, contentDescription = translateDesktopText("Buka playlist", LocalDesktopLanguage.current), tint = MutedText, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}

private fun onOpenTrackInBrowser(videoId: String): () -> Unit = {
    openExternalUrl("https://music.youtube.com/watch?v=$videoId")
}

@Composable
private fun PlaylistPickerDialog(
    track: MusicSearchEntry.Track,
    playlists: List<DesktopPlaylist>,
    onDismiss: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onAddToPlaylist: (String) -> String?,
) {
    var notice by remember(track.videoId) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simpan ke playlist", color = PrimaryText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("${track.title} · ${track.artist}", color = MutedText, fontSize = 11.sp)
                if (playlists.isEmpty()) {
                    Text("Belum ada playlist. Buat playlist baru untuk menyimpan lagu ini.", color = MutedText, fontSize = 11.sp)
                } else {
                    playlists.forEach { playlist ->
                        TextButton(
                            onClick = {
                                val error = onAddToPlaylist(playlist.id)
                                if (error == null) onDismiss() else notice = error
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Album, contentDescription = null, tint = AccentLilac)
                                Spacer(Modifier.width(9.dp))
                                Text(playlist.name, color = PrimaryText, modifier = Modifier.weight(1f))
                                Text("${playlist.tracks.size}", color = MutedText, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (notice != null) {
                    Text(notice.orEmpty(), color = Color(0xFFFFC5D0), fontSize = 10.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onCreatePlaylist()
                onDismiss()
            }) {
                Text("Buat playlist baru", color = AccentPink)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = MutedText) } },
    )
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> String?,
) {
    var name by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playlist baru", color = PrimaryText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Playlist disimpan di komputer ini dan tidak memerlukan login.", color = MutedText, fontSize = 11.sp)
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        notice = null
                    },
                    singleLine = true,
                    label = { Text("Nama playlist") },
                    placeholder = { Text("Contoh: Favorit") },
                )
                if (notice != null) Text(notice.orEmpty(), color = Color(0xFFFFC5D0), fontSize = 10.sp)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { notice = onCreate(name) },
                enabled = name.trim().isNotEmpty(),
            ) {
                Text("Simpan", color = AccentPink)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = MutedText) } },
    )
}

@Composable
private fun PlaybackQueueDialog(
    snapshot: PlaybackQueueSnapshot,
    onDismiss: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemove: (String) -> Unit,
    onClearUpcoming: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Antrian pemutaran", color = PrimaryText) },
        text = {
            Column(
                modifier = Modifier.width(440.dp).heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text(
                    if (snapshot.upcoming.isEmpty()) "Tidak ada lagu berikutnya" else "${snapshot.upcoming.size} lagu berikutnya",
                    color = MutedText,
                    fontSize = 10.sp,
                )

                snapshot.current?.let { current ->
                    Text("SEDANG DIPUTAR", color = AccentPink, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    PlaybackQueueRow(
                        track = current,
                        position = "▶",
                        isCurrent = true,
                        onPlay = { onPlayAt(0) },
                        onRemove = null,
                    )
                }

                if (snapshot.upcoming.isNotEmpty()) {
                    Text("BERIKUTNYA", color = AccentLilac, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    snapshot.upcoming.forEachIndexed { index, track ->
                        val queueIndex = snapshot.queue.indexOfFirst { it.id == track.id }
                        PlaybackQueueRow(
                            track = track,
                            position = (index + 1).toString(),
                            isCurrent = false,
                            onPlay = { onPlayAt(queueIndex) },
                            onRemove = { onRemove(track.id) },
                        )
                    }
                } else if (snapshot.current == null) {
                    Text("Antrian masih kosong. Tambahkan lagu dari hasil pencarian.", color = MutedText, fontSize = 11.sp)
                }

                if (snapshot.history.isNotEmpty()) {
                    Text("RIWAYAT TERAKHIR", color = MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    snapshot.history.asReversed().take(8).forEachIndexed { index, track ->
                        PlaybackQueueRow(
                            track = track,
                            position = (index + 1).toString(),
                            isCurrent = false,
                            onPlay = null,
                            onRemove = null,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Selesai", color = AccentPink) }
        },
        dismissButton = {
            TextButton(
                onClick = onClearUpcoming,
                enabled = snapshot.upcoming.isNotEmpty(),
            ) { Text("Bersihkan berikutnya", color = MutedText) }
        },
    )
}

@Composable
private fun PlaybackQueueRow(
    track: PlaybackQueueItem,
    position: String,
    isCurrent: Boolean,
    onPlay: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    Surface(
        color = if (isCurrent) Color(0xFF342B3B) else RaisedSurface,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Text(position, color = if (isCurrent) AccentPink else MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    track.title,
                    color = PrimaryText,
                    fontSize = 10.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(track.artist, track.durationText).filterNotNull().filter(String::isNotBlank).joinToString(" · "),
                    color = MutedText,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            onPlay?.let { play ->
                IconButton(onClick = play) {
                    Icon(Icons.Default.PlayArrow, contentDescription = translateDesktopText("Putar lagu ini", LocalDesktopLanguage.current), tint = AccentPink)
                }
            }
            onRemove?.let { remove ->
                IconButton(onClick = remove) {
                    Icon(Icons.Default.Delete, contentDescription = translateDesktopText("Hapus dari antrian", LocalDesktopLanguage.current), tint = MutedText)
                }
            }
        }
    }
}

@Composable
private fun OfflineLibraryPage(
    tracks: List<OfflineTrack>,
    storageBytes: Long,
    notice: String?,
    onImportFiles: () -> Unit,
    onPlayTrack: (OfflineTrack) -> Unit,
    onRemoveTrack: (OfflineTrack) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Koleksi Offline", color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(
                "Salin file audio dari komputer ke folder MusikKu agar tetap tersedia meski folder sumber dipindahkan.",
                color = MutedText,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }

        Surface(color = RaisedSurface, shape = RoundedCornerShape(17.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(17.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(tracks.size.toString(), color = PrimaryText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("File audio", color = MutedText, fontSize = 9.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(formatStorageSize(storageBytes), color = PrimaryText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Penyimpanan dipakai", color = MutedText, fontSize = 9.sp)
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onImportFiles) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Impor audio", fontSize = 10.sp)
                }
            }
        }

        notice?.let {
            Surface(color = ElevatedSurface, shape = RoundedCornerShape(12.dp)) {
                Text(
                    it,
                    color = PrimaryText,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }

        if (tracks.isEmpty()) {
            Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = AccentLilac, modifier = Modifier.size(28.dp))
                    Text("Belum ada file offline", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        "Impor MP3, FLAC, WAV, AAC, dan format audio lain dari komputer.",
                        color = MutedText,
                        fontSize = 10.sp,
                        lineHeight = 16.sp,
                    )
                    TextButton(onClick = onImportFiles) { Text("Pilih file audio", fontSize = 10.sp) }
                }
            }
        } else {
            tracks.forEach { track ->
                Surface(color = RaisedSurface, shape = RoundedCornerShape(13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Surface(color = ElevatedSurface, shape = RoundedCornerShape(10.dp)) {
                            Icon(
                                Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = AccentLilac,
                                modifier = Modifier.padding(9.dp).size(18.dp),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                track.title,
                                color = PrimaryText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                formatStorageSize(track.sizeBytes) + " · " + track.relativePath,
                                color = MutedText,
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onPlayTrack(track) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = translateDesktopText("Putar ", LocalDesktopLanguage.current) + track.title, tint = AccentPink)
                        }
                        IconButton(onClick = { onRemoveTrack(track) }) {
                            Icon(Icons.Default.Delete, contentDescription = translateDesktopText("Hapus ", LocalDesktopLanguage.current) + track.title, tint = MutedText)
                        }
                    }
                }
            }
        }

        Text(
            "File yang diimpor disalin ke folder OfflineMusic milik MusikKu. Menghapus item di sini hanya menghapus salinan yang dikelola aplikasi, bukan file sumber di komputer.",
            color = MutedText,
            fontSize = 9.sp,
            lineHeight = 15.sp,
        )
    }
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes < 1_024L) return bytes.toString() + " B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1_024.0 && unit < units.lastIndex) {
        value /= 1_024.0
        unit++
    }
    return String.format(java.util.Locale.ROOT, "%.1f %s", value, units[unit])
}

@Composable
private fun SettingsPage(
    preferences: DesktopSettings,
    audioEngine: DesktopAudioEngine,
    preferencesNotice: String?,
    backupNotice: String?,
    onPreferencesChanged: (DesktopSettings) -> Unit,
    onAudioOutputDeviceChanged: (String) -> Boolean,
    onEqualizerSettingsChanged: (Boolean, List<Float>) -> Boolean,
    onReduceMotionChanged: (Boolean) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Atur pengalaman Desktop", color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Pengaturan akan disimpan secara terpisah dari aplikasi Android.", color = MutedText, fontSize = 11.sp)
        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Bahasa antarmuka", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(
                    "Pilih bahasa yang digunakan di seluruh tampilan aplikasi.",
                    color = MutedText,
                    fontSize = 10.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = preferences.language == DesktopSettings.INDONESIAN_LANGUAGE,
                        onClick = {
                            onPreferencesChanged(
                                preferences.copy(language = DesktopSettings.INDONESIAN_LANGUAGE),
                            )
                        },
                        label = { Text("Indonesia", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = preferences.language == DesktopSettings.ENGLISH_LANGUAGE,
                        onClick = {
                            onPreferencesChanged(
                                preferences.copy(language = DesktopSettings.ENGLISH_LANGUAGE),
                            )
                        },
                        label = { Text("English", fontSize = 10.sp) },
                    )
                }
            }
        }
        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Kurangi animasi", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(
                        "Gunakan artwork statis dan hentikan scroll lirik yang halus. Crossfade audio tetap berjalan.",
                        color = MutedText,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
                Switch(
                    checked = preferences.reduceMotion,
                    onCheckedChange = onReduceMotionChanged,
                )
            }
        }
        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Tema aplikasi", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Tema diterapkan langsung ke seluruh tampilan MusikKu Desktop.", color = MutedText, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = preferences.theme == DesktopSettings.DARK_THEME,
                        onClick = {
                            onPreferencesChanged(preferences.copy(theme = DesktopSettings.DARK_THEME))
                        },
                        label = { Text("Dark", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = preferences.theme == DesktopSettings.LIGHT_THEME,
                        onClick = {
                            onPreferencesChanged(preferences.copy(theme = DesktopSettings.LIGHT_THEME))
                        },
                        label = { Text("Light", fontSize = 10.sp) },
                    )
                }
            }
        }
        AudioOutputSettingsCard(
            engine = audioEngine,
            selectedDeviceId = preferences.audioOutputDevice,
            onDeviceSelected = onAudioOutputDeviceChanged,
        )
        AudioEqualizerSettingsCard(
            engine = audioEngine,
            enabled = preferences.equalizerEnabled,
            gains = preferences.equalizerBands,
            onSettingsChanged = onEqualizerSettingsChanged,
        )
        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Preferensi pemutaran", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Halaman awal", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("Home", "Search", "Library").forEach { destination ->
                        FilterChip(
                            selected = preferences.startDestination == destination,
                            onClick = {
                                onPreferencesChanged(preferences.copy(startDestination = destination))
                            },
                            label = { Text(destination, fontSize = 9.sp) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Volume awal", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                        Text(
                            (preferences.preferredVolume * 100f).toInt().toString() + "%",
                            color = MutedText,
                            fontSize = 10.sp,
                        )
                    }
                }
                Slider(
                    value = preferences.preferredVolume,
                    onValueChange = { value ->
                        onPreferencesChanged(preferences.copy(preferredVolume = value.coerceIn(0f, 1f)))
                    },
                    valueRange = 0f..1f,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Auto-next", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                        Text(
                            "Putar lagu berikutnya otomatis saat lagu selesai.",
                            color = MutedText,
                            fontSize = 10.sp,
                        )
                    }
                    Switch(
                        checked = preferences.autoPlayNext,
                        onCheckedChange = { enabled ->
                            onPreferencesChanged(preferences.copy(autoPlayNext = enabled))
                        },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("AutoMix (crossfade)", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                        Text(
                            "Campur lagu berikutnya secara halus sebelum lagu saat ini selesai.",
                            color = MutedText,
                            fontSize = 10.sp,
                        )
                    }
                    Switch(
                        checked = preferences.autoMixEnabled,
                        enabled = preferences.autoPlayNext,
                        onCheckedChange = { enabled ->
                            onPreferencesChanged(preferences.copy(autoMixEnabled = enabled))
                        },
                    )
                }
                if (preferences.autoMixEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Durasi crossfade",
                            color = PrimaryText,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            preferences.crossfadeSeconds.toString() + "s",
                            color = MutedText,
                            fontSize = 10.sp,
                        )
                    }
                    Slider(
                        value = preferences.crossfadeSeconds.toFloat(),
                        onValueChange = { seconds ->
                            onPreferencesChanged(
                                preferences.copy(crossfadeSeconds = seconds.roundToInt().coerceIn(3, 12)),
                            )
                        },
                        valueRange = 3f..12f,
                        steps = 8,
                    )
                    Text(
                        "Crossfade hanya digunakan jika durasi kedua lagu diketahui dan lagu berikutnya sudah siap.",
                        color = MutedText,
                        fontSize = 9.sp,
                        lineHeight = 14.sp,
                    )
                }
                preferencesNotice?.let { notice ->
                    Text(notice, color = if (notice.startsWith("Pengaturan gagal")) AccentPink else MutedText, fontSize = 10.sp)
                }
            }
        }
        SettingsGroup(
            title = "Data & penyimpanan",
            rows = listOf(
                "Lokasi musik" to "Folder lokal dan koleksi offline",
                "Download" to "Antrian dan pengelolaan file",
            ),
        )
        Surface(color = RaisedSurface, shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Backup & Restore", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(
                    "Cadangkan playlist, referensi file lokal, koreksi manual Spotify, dan seluruh salinan audio di OfflineMusic. Arsip dapat berukuran besar; pastikan ruang penyimpanan cukup.",
                    color = MutedText,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCreateBackup) {
                        Text("Buat backup", fontSize = 10.sp)
                    }
                    TextButton(onClick = onRestoreBackup) {
                        Text("Pulihkan backup", fontSize = 10.sp)
                    }
                }
                backupNotice?.let { notice ->
                    Text(notice, color = PrimaryText, fontSize = 10.sp, lineHeight = 16.sp)
                }
            }
        }

        SettingsGroup(
            title = "Lisensi & legal",
            rows = listOf(
                "Lisensi source code" to "Kode asli MusikKu Desktop menggunakan GNU GPL versi 3.0 saja (GPL-3.0-only).",
                "Hak pengguna" to "Kamu boleh menjalankan, mempelajari, membagikan, dan memodifikasi aplikasi sesuai GPL-3.0.",
                "Tanpa garansi" to "Aplikasi disediakan apa adanya, tanpa garansi sejauh diizinkan hukum.",
            ),
        )
        Text(
            "Buka salinan lisensi lengkap (LICENSE)",
            color = AccentPink,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable {
                runCatching {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().browse(URI("https://github.com/Rulzz77/MusikKu-Desktop/blob/main/LICENSE"))
                    }
                }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    rows: List<Pair<String, String>>,
) {
    Surface(color = RaisedSurface, shape = RoundedCornerShape(19.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Text(title, color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            rows.forEachIndexed { index, item ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(item.first, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text(item.second, color = MutedText, fontSize = 10.sp)
                    if (index != rows.lastIndex) {
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerDock(
    engine: DesktopAudioEngine,
    currentTrack: PlaybackQueueItem?,
    fallbackTitle: String?,
    notice: String?,
    queueCount: Int,
    shuffleEnabled: Boolean,
    repeatMode: PlaybackRepeatMode,
    canPrevious: Boolean,
    canNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekTo: (Long) -> Unit,
    partyActive: Boolean,
    controlsLocked: Boolean,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    sleepTimerLabel: String?,
    onOpenSleepTimer: () -> Unit,
    volume: Float,
    onVolumeChanged: (Float) -> Unit,
    onOpenFile: () -> Unit,
) {
    val playerState by engine.player.state.collectAsState()
    val currentPosition by engine.player.currentPositionMillis.collectAsState()
    val mediaProperties by engine.player.mediaProperties.collectAsState()
    val audioLevel = engine.audioLevel
    var seekPreview by remember(engine) { mutableStateOf<Float?>(null) }

    val duration = mediaProperties?.durationMillis
    val progress = if (duration != null && duration > 0L) {
        (currentPosition.toDouble() / duration.toDouble()).toFloat()
    } else {
        0f
    }
    val title = mediaProperties?.title?.takeIf { it.isNotBlank() }
        ?: fallbackTitle
        ?: "Belum ada lagu diputar"
    val errorMessage = (playerState.mediaStatus as? MediaStatus.Error)?.error?.message
    val subtitle = notice ?: errorMessage ?: when {
        playerState.isLoadingOrBuffering -> "Menyiapkan audio..."
        playerState.isPlaying -> "Sedang diputar"
        playerState.mediaStatus == MediaStatus.Ended -> "Pemutaran selesai"
        playerState.isMediaLoaded -> "Dijeda"
        else -> "Buka file audio dari komputer"
    }

    Surface(
        color = Color(0xFF0E1118),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    formatPlaybackTime(currentPosition),
                    color = MutedText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                )
                Slider(
                    value = seekPreview ?: progress,
                    onValueChange = { seekPreview = it },
                    onValueChangeFinished = {
                        val requested = seekPreview
                        val total = duration
                        if (requested != null && total != null && playerState.isMediaLoaded) {
                            onSeekTo((requested * total.toFloat()).toLong())
                        }
                        seekPreview = null
                    },
                    enabled = playerState.isMediaLoaded && duration != null && duration > 0L && !controlsLocked,
                    modifier = Modifier.weight(1f).height(20.dp),
                )
                Text(
                    duration?.let(::formatPlaybackTime) ?: "--:--",
                    color = MutedText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                DesktopCanvasArtworkPlayer(
                    trackKey = currentTrack
                        ?.takeIf { it.source == PlaybackSource.YOUTUBE_MUSIC }
                        ?.sourceId,
                    title = currentTrack?.title,
                    artist = currentTrack?.artist,
                    isPlaying = playerState.isPlaying,
                    fallbackImageUrl = currentTrack?.artworkUrl,
                    modifier = Modifier.size(54.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        title,
                        color = PrimaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        color = if (errorMessage != null || notice != null) AccentPink else MutedText,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = onOpenFile, enabled = !partyActive) {
                    Icon(Icons.Default.FolderOpen, contentDescription = translateDesktopText("Buka file audio", LocalDesktopLanguage.current), tint = AccentLilac)
                }
                IconButton(onClick = onPrevious, enabled = canPrevious) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = translateDesktopText("Lagu sebelumnya", LocalDesktopLanguage.current), tint = if (canPrevious) AccentLilac else MutedText)
                }
                IconButton(onClick = onTogglePlayback, enabled = playerState.isMediaLoaded && !controlsLocked) {
                    Icon(
                        if (playerState.playWhenReady) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playerState.playWhenReady) "Pause" else "Play",
                        tint = if (playerState.isMediaLoaded) AccentPink else MutedText,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = onNext, enabled = canNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = translateDesktopText("Lagu berikutnya", LocalDesktopLanguage.current), tint = if (canNext) AccentLilac else MutedText)
                }
                IconButton(onClick = onToggleShuffle, enabled = !partyActive) {
                    Icon(Icons.Default.Shuffle, contentDescription = translateDesktopText("Acak antrian", LocalDesktopLanguage.current), tint = if (shuffleEnabled) AccentPink else MutedText)
                }
                IconButton(onClick = onCycleRepeat, enabled = !partyActive) {
                    val repeatIcon = if (repeatMode == PlaybackRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
                    val repeatLabel = when (repeatMode) {
                        PlaybackRepeatMode.OFF -> "Ulangi mati"
                        PlaybackRepeatMode.ALL -> "Ulangi antrian"
                        PlaybackRepeatMode.ONE -> "Ulangi satu lagu"
                    }
                    Icon(repeatIcon, contentDescription = translateDesktopText(repeatLabel, LocalDesktopLanguage.current), tint = if (repeatMode == PlaybackRepeatMode.OFF) MutedText else AccentPink)
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(Icons.Default.QueueMusic, contentDescription = translateDesktopText("Buka antrian, ${queueCount} lagu", LocalDesktopLanguage.current), tint = AccentLilac)
                }
                IconButton(onClick = onOpenLyrics) {
                    Icon(Icons.Default.MusicNote, contentDescription = translateDesktopText("Buka lirik", LocalDesktopLanguage.current), tint = AccentLilac)
                }
                if (sleepTimerLabel != null) {
                    Text(sleepTimerLabel, color = AccentPink, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onOpenSleepTimer) {
                    Icon(
                        Icons.Default.Timer,
                        contentDescription = sleepTimerLabel?.let { translateDesktopText("Sleep timer aktif: " + it, LocalDesktopLanguage.current) }
                            ?: translateDesktopText("Atur sleep timer", LocalDesktopLanguage.current),
                        tint = if (sleepTimerLabel != null) AccentPink else AccentLilac,
                    )
                }
                if (audioLevel != null) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null, tint = MutedText, modifier = Modifier.size(17.dp))
                    Slider(
                        value = volume.coerceIn(0f, audioLevel.maxVolume),
                        onValueChange = onVolumeChanged,
                        valueRange = 0f..audioLevel.maxVolume,
                        modifier = Modifier.width(94.dp),
                    )
                }
            }
        }
    }
}

private fun formatSleepTimerLabel(remainingMs: Long): String {
    val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1_000L)
    val minutes = (totalSeconds / 60L).toString().padStart(2, '0')
    val seconds = (totalSeconds % 60L).toString().padStart(2, '0')
    return "Sleep " + minutes + ":" + seconds
}

private fun chooseBackupSaveFile(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Simpan backup MusikKu"
        dialogType = JFileChooser.SAVE_DIALOG
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter("Backup MusikKu (*.zip)", "zip")
        selectedFile = File("MusikKu-Backup.musikku.zip")
    }
    return if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun chooseBackupFile(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Pilih file backup MusikKu"
        dialogType = JFileChooser.OPEN_DIALOG
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter("Backup MusikKu (*.zip)", "zip")
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun chooseAudioFile(): File? {
    val chooser = audioFileChooser("Pilih file audio")
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun chooseAudioFiles(): List<File> {
    val chooser = audioFileChooser("Tambahkan file audio ke playlist").apply {
        isMultiSelectionEnabled = true
    }
    if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return emptyList()
    return (chooser.selectedFiles.takeIf { it.isNotEmpty() } ?: arrayOf(chooser.selectedFile))
        .filter { it.isFile && it.canRead() }
        .toList()
}

private fun audioFileChooser(title: String): JFileChooser = JFileChooser().apply {
    dialogTitle = title
    isAcceptAllFileFilterUsed = true
    fileFilter = FileNameExtensionFilter(
        "File audio",
        "mp3", "flac", "wav", "aac", "m4a", "ogg", "opus",
        "wma", "aiff", "aif", "ape", "alac", "ac3", "mka",
    )
}
