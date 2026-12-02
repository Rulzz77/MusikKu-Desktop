package id.musikku.desktop.party

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.client.j2se.MatrixToImageWriter
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DesktopPartyInviteTest {
    @Test
    fun defaultServerUsesAndroidPublicInviteUrl() {
        val url = DesktopPartyInvite.createUrl(
            "ab12cd",
            DesktopPartyClient.DEFAULT_SERVER_URL,
        )
        assertEquals(
            "https://bitchord.kushagrasingh.in/invite/AB12CD",
            url,
        )
        val parsed = DesktopPartyInvite.parse(url)
        assertEquals("AB12CD", parsed.code)
        assertEquals(
            PartyServerUrl.normalize(DesktopPartyClient.DEFAULT_SERVER_URL),
            parsed.serverUrl,
        )
    }

    @Test
    fun customServerInviteRoundTrips() {
        val url = DesktopPartyInvite.createUrl(
            "xy98zt",
            "https://party.example.com",
        )
        assertEquals("https://party.example.com/invite/XY98ZT", url)
        val parsed = DesktopPartyInvite.parse(url)
        assertEquals("XY98ZT", parsed.code)
        assertEquals("https://party.example.com", parsed.serverUrl)
    }

    @Test
    fun localHttpServerInviteIsAllowedForDevelopment() {
        val parsed = DesktopPartyInvite.parse(
            "http://localhost:8080/invite/ABC123",
        )
        assertEquals("ABC123", parsed.code)
        assertEquals("http://localhost:8080", parsed.serverUrl)
    }

    @Test
    fun rejectsMalformedOrUntrustedInviteUrls() {
        assertFailsWith<IllegalArgumentException> {
            DesktopPartyInvite.parse("ABC123")
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopPartyInvite.parse("https://example.com/not-an-invite/ABC123")
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopPartyInvite.parse("https://user@example.com/invite/ABC123")
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopPartyInvite.parse("https://example.com/invite/ABC123?server=https://evil.test")
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopPartyInvite.parse("http://example.com/invite/ABC123")
        }
    }

    @Test
    fun readsAndroidCompatibleInviteFromPngQr() {
        val content = "https://bitchord.kushagrasingh.in/invite/QR12AB"
        val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, 420, 420)
        val file = Files.createTempFile("musikku-party-invite", ".png")
        try {
            MatrixToImageWriter.writeToPath(matrix, "PNG", file)
            val parsed = DesktopPartyInvite.readFromImage(file.toFile())
            assertEquals("QR12AB", parsed.code)
            assertEquals(
                PartyServerUrl.normalize(DesktopPartyClient.DEFAULT_SERVER_URL),
                parsed.serverUrl,
            )
        } finally {
            Files.deleteIfExists(file)
        }
    }
}
