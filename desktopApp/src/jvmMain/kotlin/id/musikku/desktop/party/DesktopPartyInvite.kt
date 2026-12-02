package id.musikku.desktop.party

import com.google.zxing.BinaryBitmap
import com.google.zxing.client.j2se.BufferedImageLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import java.net.URI
import javax.imageio.ImageIO

/**
 * Android-compatible invitation URLs for the existing Listen Together server.
 *
 * The public web invite is intentionally different from the API origin: the
 * Android app handles this URL and hands the six-character code to its party
 * client. Custom server invites keep the custom server as their URL origin.
 */
internal data class DesktopPartyInvite(
    val code: String,
    val serverUrl: String,
) {
    companion object {
        const val PUBLIC_INVITE_ORIGIN = "https://bitchord.kushagrasingh.in"
        private const val MAX_INVITE_LENGTH = 4_096
        private const val MAX_IMAGE_BYTES = 20L * 1024L * 1024L
        private const val MAX_IMAGE_DIMENSION = 8_192
        private const val MAX_IMAGE_PIXELS = 32_000_000L
        private val INVITE_PATH = Regex("""^/invite/([A-Za-z0-9]{6})$""")

        fun createUrl(code: String, serverUrl: String): String {
            val normalizedCode = normalizePartyCode(code)
            val normalizedServer = PartyServerUrl.normalize(serverUrl)
            val defaultServer = PartyServerUrl.normalize(DesktopPartyClient.DEFAULT_SERVER_URL)
            val origin = if (normalizedServer == defaultServer) {
                PUBLIC_INVITE_ORIGIN
            } else {
                normalizedServer
            }
            return "$origin/invite/$normalizedCode"
        }

        /**
         * Accepts only the same /invite/{six-character-code} shape that the
         * Android client understands. Arbitrary QR text and URLs with user-info,
         * query strings, or fragments are rejected before they can select a
         * server or cause a network request.
         */
        fun parse(raw: String?): DesktopPartyInvite {
            val value = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_INVITE_LENGTH }
                ?: throw IllegalArgumentException("QR tidak berisi tautan undangan Listen Together yang valid.")
            val uri = runCatching { URI(value) }
                .getOrElse { throw IllegalArgumentException("Format tautan undangan QR tidak valid.") }

            require(uri.rawUserInfo == null) {
                "Tautan undangan QR tidak boleh menyertakan username atau password."
            }
            require(uri.rawQuery.isNullOrEmpty() && uri.rawFragment.isNullOrEmpty()) {
                "Tautan undangan QR tidak boleh berisi parameter tambahan."
            }

            val scheme = uri.scheme?.lowercase().orEmpty()
            require(scheme == "https" || scheme == "http") {
                "Tautan undangan QR harus menggunakan HTTPS."
            }

            val host = uri.host?.lowercase()?.trimEnd('.')
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("Server pada tautan undangan QR tidak valid.")
            val match = INVITE_PATH.matchEntire(uri.rawPath.orEmpty())
                ?: throw IllegalArgumentException("QR bukan undangan Listen Together yang dikenali.")
            val code = normalizePartyCode(match.groupValues[1])

            if (
                scheme == "https" &&
                host == PUBLIC_HOST &&
                (uri.port == -1 || uri.port == 443)
            ) {
                return DesktopPartyInvite(
                    code = code,
                    serverUrl = PartyServerUrl.normalize(DesktopPartyClient.DEFAULT_SERVER_URL),
                )
            }

            val authority = uri.rawAuthority
                ?: throw IllegalArgumentException("Alamat server pada QR tidak valid.")
            val server = PartyServerUrl.normalize("$scheme://$authority")
            return DesktopPartyInvite(code = code, serverUrl = server)
        }

        /**
         * Decodes a QR image chosen by the user. Large or unsupported images
         * are refused before decoding to avoid unnecessary memory pressure.
         */
        fun readFromImage(file: File): DesktopPartyInvite {
            require(file.isFile && file.canRead()) {
                "File gambar QR tidak dapat dibaca."
            }
            require(file.length() in 1..MAX_IMAGE_BYTES) {
                "Ukuran gambar QR tidak valid atau terlalu besar (maksimal 20 MB)."
            }

            val image = runCatching {
                ImageIO.createImageInputStream(file)?.use { input ->
                    val readers = ImageIO.getImageReaders(input)
                    require(readers.hasNext()) { "File bukan gambar QR yang didukung." }
                    val reader = readers.next()
                    try {
                        reader.setInput(input, true, true)
                        val width = reader.getWidth(0)
                        val height = reader.getHeight(0)
                        require(
                            width in 1..MAX_IMAGE_DIMENSION &&
                                height in 1..MAX_IMAGE_DIMENSION &&
                                width.toLong() * height.toLong() <= MAX_IMAGE_PIXELS
                        ) {
                            "Resolusi gambar QR terlalu besar."
                        }
                        reader.read(0)
                    } finally {
                        reader.dispose()
                    }
                }
            }.getOrNull() ?: throw IllegalArgumentException("File bukan gambar QR yang didukung.")

            val decoded = runCatching {
                val bitmap = BinaryBitmap(HybridBinarizer(BufferedImageLuminanceSource(image)))
                QRCodeReader().decode(bitmap).text
            }.getOrElse {
                throw IllegalArgumentException("QR tidak ditemukan atau gambarnya terlalu buram.")
            }
            return parse(decoded)
        }

        private const val PUBLIC_HOST = "bitchord.kushagrasingh.in"
    }
}
