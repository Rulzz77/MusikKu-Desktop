package id.musikku.desktop.spotify

import id.musikku.desktop.Text

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.musikku.desktop.search.MusicSearchEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SpotifyImportPage(
    onSavePlaylist: (String, List<MusicSearchEntry.Track>) -> String?,
    onPlayTrack: (MusicSearchEntry.Track) -> Unit,
    onEnqueueTrack: (MusicSearchEntry.Track) -> Unit,
) {
    var link by remember { mutableStateOf("") }
    var playlistName by remember { mutableStateOf("") }
    var imported by remember { mutableStateOf<SpotifyPlaylistImport?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0 to 0) }
    var activeManualKey by remember { mutableStateOf<String?>(null) }
    var manualCandidates by remember { mutableStateOf<List<MusicSearchEntry.Track>>(emptyList()) }
    var isSearchingManual by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeIsError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun showNotice(message: String, error: Boolean = false) {
        notice = message
        noticeIsError = error
    }

    fun runImport() {
        if (link.isBlank()) {
            showNotice("Tempel link playlist Spotify terlebih dahulu.", true)
            return
        }
        scope.launch {
            isImporting = true
            progress = 0 to 0
            imported = null
            activeManualKey = null
            manualCandidates = emptyList()
            showNotice("Membaca playlist publik Spotify...")
            try {
                val result = SpotifyPlaylistImporter.importPlaylist(link) { done, total ->
                    progress = done to total
                }
                imported = result
                if (playlistName.isBlank()) playlistName = result.title
                showNotice("Playlist berhasil dibaca. Periksa hasil pencocokan sebelum menyimpan.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showNotice(error.message ?: "Playlist Spotify gagal diimpor.", true)
            } finally {
                isImporting = false
            }
        }
    }

    fun searchManual(source: SpotifySourceTrack) {
        activeManualKey = source.cacheKey
        manualCandidates = emptyList()
        scope.launch {
            isSearchingManual = true
            showNotice("Mencari pilihan pengganti untuk " + source.title + "...")
            try {
                manualCandidates = SpotifyPlaylistImporter.searchReplacementCandidates(source)
                showNotice(
                    if (manualCandidates.isEmpty()) "Tidak ada kandidat lagu yang ditemukan."
                    else manualCandidates.size.toString() + " kandidat ditemukan. Pilih versi yang benar.",
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showNotice(error.message ?: "Pencarian kandidat gagal.", true)
            } finally {
                isSearchingManual = false
            }
        }
    }

    fun chooseManual(source: SpotifySourceTrack, candidate: MusicSearchEntry.Track) {
        val result = imported ?: return
        val alreadyUsed = result.items.any {
            it.source.cacheKey != source.cacheKey && it.matchedTrack?.videoId == candidate.videoId
        }
        if (alreadyUsed) {
            showNotice("Lagu ini sudah dipasangkan dengan baris Spotify lain.", true)
            return
        }
        try {
            SpotifyPlaylistImporter.rememberManualMatch(source, candidate)
            imported = result.copy(
                items = result.items.map { item ->
                    if (item.source.cacheKey == source.cacheKey) {
                        item.copy(
                            matchedTrack = candidate,
                            manualMatch = true,
                            lookupFailed = false,
                            duplicateMatch = false,
                        )
                    } else item
                },
            )
            activeManualKey = null
            manualCandidates = emptyList()
            showNotice("Koreksi disimpan untuk impor playlist berikutnya.")
        } catch (error: Exception) {
            showNotice(error.message ?: "Koreksi manual tidak dapat disimpan.", true)
        }
    }

    val result = imported
    val matchedTracks = result?.items.orEmpty().mapNotNull { it.matchedTrack }
    val unmatchedItems = result?.items.orEmpty().filter { it.matchedTrack == null }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                "Impor Spotify",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Ubah playlist Spotify publik menjadi playlist lokal MusikKu. Tidak perlu login Spotify.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(17.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Link playlist publik", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://open.spotify.com/playlist/...", fontSize = 11.sp) },
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = ::runImport,
                        enabled = !isImporting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        if (isImporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(7.dp))
                            Text("Mengimpor", fontSize = 11.sp)
                        } else {
                            Text("Baca playlist", fontSize = 11.sp)
                        }
                    }
                    if (isImporting && progress.second > 0) {
                        Text(
                            progress.first.toString() + " / " + progress.second + " lagu",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                        )
                    }
                }
            }
        }

        if (notice != null) {
            Surface(
                color = if (noticeIsError) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    notice.orEmpty(),
                    color = if (noticeIsError) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        if (result != null) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(result.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (result.description.isNotBlank()) {
                        Text(
                            result.description,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        SummaryMetric("Cocok", result.matchedCount.toString())
                        SummaryMetric("Belum cocok", result.unmatchedCount.toString())
                        SummaryMetric("Total", result.items.size.toString())
                    }
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Nama playlist lokal") },
                    )
                    Button(
                        onClick = {
                            val error = onSavePlaylist(playlistName, matchedTracks)
                            if (error == null) showNotice("Playlist lokal berhasil disimpan.")
                            else showNotice(error, true)
                        },
                        enabled = matchedTracks.isNotEmpty() && playlistName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text("Simpan " + matchedTracks.size + " lagu ke Library", fontSize = 11.sp)
                    }
                }
            }

            Text(
                "LAGU YANG COCOK",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            result.items.filter { it.matchedTrack != null }.forEach { item ->
                val track = item.matchedTrack ?: return@forEach
                ImportedTrackRow(
                    title = item.source.title,
                    subtitle = item.source.artist,
                    trailing = if (item.manualMatch) "DIPILIH MANUAL" else "COCOK",
                    detail = track.title + " · " + track.artist,
                    onPlay = { onPlayTrack(track) },
                    onEnqueue = { onEnqueueTrack(track) },
                )
            }

            if (unmatchedItems.isNotEmpty()) {
                Text(
                    "PERLU DICEK (" + unmatchedItems.size + ")",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                unmatchedItems.forEach { item ->
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Text(item.source.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Text(item.source.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                            Text(
                                when {
                                    item.duplicateMatch -> "Hasil sama sudah digunakan baris Spotify lain"
                                    item.lookupFailed -> "Pencarian gagal sementara; coba cari pengganti"
                                    else -> "Belum ditemukan pasangan yang cukup meyakinkan"
                                },
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 9.sp,
                            )
                            TextButton(
                                onClick = { searchManual(item.source) },
                                enabled = !isSearchingManual,
                            ) {
                                Text(
                                    if (activeManualKey == item.source.cacheKey && isSearchingManual)
                                        "Mencari..."
                                    else "Cari pengganti manual",
                                    fontSize = 10.sp,
                                )
                            }
                            if (activeManualKey == item.source.cacheKey) {
                                manualCandidates.forEach { candidate ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                                RoundedCornerShape(9.dp),
                                            )
                                            .clickable { chooseManual(item.source, candidate) }
                                            .padding(9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(candidate.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            Text(candidate.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
                                        }
                                        Text("Pilih", color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
    }
}

@Composable
private fun ImportedTrackRow(
    title: String,
    subtitle: String,
    trailing: String,
    detail: String,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(trailing, color = MaterialTheme.colorScheme.primary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("YouTube Music: " + detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onPlay) { Text("Putar", fontSize = 9.sp) }
                TextButton(onClick = onEnqueue) { Text("Tambah ke antrian", fontSize = 9.sp) }
            }
        }
    }
}
