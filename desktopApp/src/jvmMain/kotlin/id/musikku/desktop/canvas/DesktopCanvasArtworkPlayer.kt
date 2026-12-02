package id.musikku.desktop.canvas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.awt.LocalAwtWindow
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.isMediaLoaded
import org.openani.mediamp.mpv.MpvMediampPlayerFactory
import org.openani.mediamp.source.UriMediaData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import id.musikku.desktop.LocalDesktopReduceMotion

/**
 * A separate, silent MPV instance for motion artwork. It never takes over the
 * main audio player and never fetches or decodes a Canvas soundtrack.
 */
@Composable
internal fun DesktopCanvasArtworkPlayer(
    trackKey: String?,
    title: String?,
    artist: String?,
    isPlaying: Boolean,
    fallbackImageUrl: String? = null,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalDesktopReduceMotion.current
    val validTrack = !trackKey.isNullOrBlank() && !title.isNullOrBlank() && !artist.isNullOrBlank()
    var artwork by remember(trackKey, title, artist, reduceMotion) { mutableStateOf<DesktopCanvasArtwork?>(null) }
    var fallbackImage by remember(fallbackImageUrl) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }

    LaunchedEffect(fallbackImageUrl) {
        fallbackImage = null
        val url = fallbackImageUrl?.takeIf(::isSafeArtworkImageUrl) ?: return@LaunchedEffect
        val bytes = DesktopCanvasRepository.fetchArtworkImageBytes(url) ?: return@LaunchedEffect
        fallbackImage = withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
        }
    }

    LaunchedEffect(trackKey, title, artist, reduceMotion) {
        artwork = null
        // Reduced motion intentionally skips video artwork lookup and decoder
        // creation; the static YouTube thumbnail remains visible instead.
        if (validTrack && !reduceMotion) {
            artwork = DesktopCanvasRepository.canvasFor(
                trackKey = requireNotNull(trackKey),
                title = requireNotNull(title),
                artist = requireNotNull(artist),
            )
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (fallbackImage != null) {
            Image(
                bitmap = requireNotNull(fallbackImage),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.fillMaxSize(0.42f),
            )
        }
        artwork?.let { resolved ->
            SilentCanvasVideoSurface(
                artwork = resolved,
                isPlaying = isPlaying,
                onFailed = { artwork = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SilentCanvasVideoSurface(
    artwork: DesktopCanvasArtwork,
    isPlaying: Boolean,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val window = LocalAwtWindow.current ?: return
    val scope = rememberCoroutineScope()
    val player = remember(window) {
        MpvMediampPlayerFactory().create(
            context = window,
            parentCoroutineContext = scope.coroutineContext,
            configureOptions = { handle ->
                handle.option("audio", "no")
                handle.option("loop-file", "inf")
                handle.option("osc", "no")
                handle.option("sub-auto", "no")
            },
        )
    }

    DisposableEffect(player) {
        onDispose { player.close() }
    }

    LaunchedEffect(artwork.url, artwork.fallbackUrl) {
        var opened = false
        for (url in listOfNotNull(artwork.url, artwork.fallbackUrl).distinct()) {
            try {
                player.setMediaData(
                    UriMediaData(url, artwork.requestHeaders),
                    playWhenReady = isPlaying,
                )
                opened = true
                break
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A catalogue clip is optional; try its alternate rendition once.
            }
        }
        if (!opened) onFailed()
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) player.play() else player.pause()
    }

    val playerState by player.state.collectAsState()
    val properties by player.mediaProperties.collectAsState()
    val hasVideoFrameSize = playerState.isMediaLoaded &&
        (properties?.videoWidth ?: 0) > 0 &&
        (properties?.videoHeight ?: 0) > 0
    val surfaceAlpha by animateFloatAsState(
        targetValue = if (hasVideoFrameSize) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "canvas-surface-alpha",
    )

    // Keep the surface attached while a clip loads. On Windows MPV restores its
    // deferred video output when the Compose/Skia render surface becomes ready.
    MediampPlayerSurface(
        mediampPlayer = player,
        modifier = modifier.alpha(surfaceAlpha),
    )
}
