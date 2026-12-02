package id.musikku.desktop.lyrics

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.musikku.desktop.LocalDesktopReduceMotion
import id.musikku.desktop.playback.PlaybackQueueItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun LyricsPage(
    track: PlaybackQueueItem?,
    positionMs: Long,
    onSeek: (Long) -> Unit,
) {
    var lyrics by remember(track?.id) { mutableStateOf<DesktopLyricsResult?>(null) }
    var isLoading by remember(track?.id) { mutableStateOf(false) }
    var error by remember(track?.id) { mutableStateOf<String?>(null) }
    var targetLanguage by remember(track?.id) { mutableStateOf("id") }
    var translations by remember(track?.id) { mutableStateOf<List<String>?>(null) }
    var isTranslating by remember(track?.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(track?.id) {
        lyrics = null
        translations = null
        error = null
        if (track == null) {
            isLoading = false
        } else {
            isLoading = true
            try {
                lyrics = DesktopLyricsRepository.fetch(track)
                if (lyrics == null) error = "Lirik tersinkron tidak ditemukan untuk lagu ini."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Lirik gagal dimuat."
            } finally {
                isLoading = false
            }
        }
    }

    val lines = lyrics?.lines.orEmpty()
    val activeIndex = lines.indexOfLast { it.timeMs <= positionMs }
    val reduceMotion = LocalDesktopReduceMotion.current
    LaunchedEffect(activeIndex, lines.size, reduceMotion) {
        if (activeIndex >= 0 && lines.isNotEmpty()) {
            runCatching {
                if (reduceMotion) {
                    listState.scrollToItem(activeIndex)
                } else {
                    listState.animateScrollToItem(activeIndex)
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Lirik", color = MaterialTheme.colorScheme.onSurface, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text(
                    track?.title ?: "Belum ada lagu diputar",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                track?.let {
                    Text(
                        it.artist,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            lyrics?.let {
                Text(it.source, color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (lyrics != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Terjemahan", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                FilterChip(
                    selected = targetLanguage == "id",
                    enabled = !isTranslating,
                    onClick = { targetLanguage = "id"; translations = null },
                    label = { Text("Indonesia", fontSize = 9.sp) },
                )
                FilterChip(
                    selected = targetLanguage == "en",
                    enabled = !isTranslating,
                    onClick = { targetLanguage = "en"; translations = null },
                    label = { Text("English", fontSize = 9.sp) },
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    enabled = !isTranslating,
                    onClick = {
                        val source = lines
                        scope.launch {
                            isTranslating = true
                            try {
                                translations = DesktopLyricsTranslation.translate(source, targetLanguage)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = failure.message ?: "Terjemahan tidak tersedia."
                            } finally {
                                isTranslating = false
                            }
                        }
                    },
                ) {
                    if (isTranslating) {
                        CircularProgressIndicator(Modifier.height(14.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (translations == null) "Terjemahkan" else "Ulangi", fontSize = 9.sp)
                    }
                }
            }
        }

        when {
            track == null -> EmptyLyricsState(Modifier.weight(1f), "Putar lagu untuk melihat lirik tersinkron.")
            isLoading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            lines.isEmpty() -> EmptyLyricsState(Modifier.weight(1f), error ?: "Lirik belum tersedia.")
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                itemsIndexed(lines) { index, line ->
                    val active = index == activeIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            line.text,
                            color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                            fontSize = if (active) 17.sp else 14.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            lineHeight = if (active) 25.sp else 21.sp,
                            textAlign = TextAlign.Start,
                        )
                        translations?.getOrNull(index)?.takeIf(String::isNotBlank)?.let { translated ->
                            Text(
                                translated,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLyricsState(modifier: Modifier = Modifier, message: String) {
    Box(
        modifier.fillMaxWidth().background(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
            RoundedCornerShape(18.dp),
        ).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
            lineHeight = 19.sp,
        )
    }
}
