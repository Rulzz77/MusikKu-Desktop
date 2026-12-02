package id.musikku.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.github.eduramiba.webcamcapture.drivers.NativeDriver
import com.github.sarxos.webcam.Webcam
import com.google.zxing.BinaryBitmap
import com.google.zxing.client.j2se.BufferedImageLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import id.musikku.desktop.party.DesktopPartyInvite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.awt.image.BufferedImage
import java.util.concurrent.TimeoutException

/**
 * Camera adapter for the Desktop Listen Together QR dialog.
 *
 * The native driver uses Media Foundation on Windows and includes its native
 * libraries in the dependency JAR. The camera is opened only after an explicit
 * user action and is always closed when scanning returns or is cancelled.
 */
internal object DesktopPartyCameraScanner {
    private const val DISCOVERY_TIMEOUT_MS = 6_000L
    private const val FRAME_INTERVAL_MS = 160L
    private const val PREVIEW_INTERVAL_MS = 220L
    private const val MAX_PREVIEW_WIDTH = 640
    private const val MAX_PREVIEW_HEIGHT = 480

    @Volatile
    private var driverConfigured = false

    /**
     * The Webcam API's driver is process-global and setDriver is not thread-safe.
     * Discovery is intentionally serialized and the native driver is installed
     * once before the first enumeration.
     */
    @Synchronized
    fun discoverDevices(): List<Webcam> {
        if (!driverConfigured) {
            Webcam.setDriver(NativeDriver())
            driverConfigured = true
        }
        return try {
            Webcam.getWebcams(DISCOVERY_TIMEOUT_MS)
        } catch (timeout: TimeoutException) {
            throw IllegalStateException(
                "Pencarian kamera melewati batas waktu. Periksa sambungan webcam lalu coba lagi.",
                timeout,
            )
        }
    }

    /**
     * Opens a selected webcam and checks frames until a valid MusikKu invite is
     * found or the calling coroutine is cancelled. The frame preview is sampled
     * at a lower rate than QR decoding to keep the UI responsive on low-end PCs.
     */
    suspend fun scan(
        camera: Webcam,
        onPreview: suspend (ImageBitmap) -> Unit,
    ): DesktopPartyInvite = withContext(Dispatchers.IO) {
        require(!camera.isOpen) { "Kamera sedang digunakan oleh proses lain." }

        val dimensions = camera.getViewSizes().orEmpty()
        val selectedSize = dimensions
            .filter { it.width > 0 && it.height > 0 }
            .minByOrNull { size ->
                kotlin.math.abs(size.width - MAX_PREVIEW_WIDTH) +
                    kotlin.math.abs(size.height - MAX_PREVIEW_HEIGHT)
            }
        if (selectedSize != null) {
            camera.setViewSize(selectedSize)
        }

        check(camera.open(true)) {
            "Webcam tidak dapat dibuka. Tutup aplikasi lain yang sedang memakai kamera."
        }

        var lastPreviewAt = 0L
        try {
            while (currentCoroutineContext().isActive) {
                val frame = camera.image
                if (frame == null) {
                    delay(FRAME_INTERVAL_MS)
                    continue
                }

                val decoded = withContext(Dispatchers.Default) {
                    decodeQrFrame(frame)
                }
                if (!decoded.isNullOrBlank()) {
                    return@withContext DesktopPartyInvite.parse(decoded)
                }

                val now = System.nanoTime() / 1_000_000L
                if (now - lastPreviewAt >= PREVIEW_INTERVAL_MS) {
                    val preview = withContext(Dispatchers.Default) {
                        frame.toComposeImageBitmap()
                    }
                    onPreview(preview)
                    lastPreviewAt = now
                }
                delay(FRAME_INTERVAL_MS)
            }
            throw kotlinx.coroutines.CancellationException("Pemindaian QR dibatalkan.")
        } finally {
            runCatching { camera.close() }
        }
    }

    /** QR-only decoder shared with deterministic JVM tests. */
    internal fun decodeQrFrame(image: BufferedImage): String? =
        runCatching {
            val bitmap = BinaryBitmap(HybridBinarizer(BufferedImageLuminanceSource(image)))
            QRCodeReader().decode(bitmap).text
        }.getOrNull()
}
