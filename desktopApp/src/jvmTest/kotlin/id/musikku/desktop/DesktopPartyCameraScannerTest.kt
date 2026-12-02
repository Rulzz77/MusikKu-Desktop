package id.musikku.desktop

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.client.j2se.MatrixToImageWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopPartyCameraScannerTest {
    @Test
    fun decodesAnAndroidCompatibleInviteFromCameraFrame() {
        val inviteUrl = "https://bitchord.kushagrasingh.in/invite/CAM123"
        val matrix = MultiFormatWriter().encode(
            inviteUrl,
            BarcodeFormat.QR_CODE,
            480,
            480,
        )
        val decoded = DesktopPartyCameraScanner.decodeQrFrame(
            MatrixToImageWriter.toBufferedImage(matrix),
        )
        assertEquals(inviteUrl, decoded)
    }

    @Test
    fun ignoresCameraFramesWithoutAReadableQr() {
        val blank = java.awt.image.BufferedImage(
            320,
            240,
            java.awt.image.BufferedImage.TYPE_INT_RGB,
        )
        assertNull(DesktopPartyCameraScanner.decodeQrFrame(blank))
    }
}
