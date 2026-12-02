package id.musikku.desktop.party

import kotlin.test.Test
import kotlin.test.assertEquals
import java.net.InetAddress
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PartyServerUrlTest {
    @Test
    fun addsHttpsToBarePublicHostAndNormalizesCase() {
        assertEquals(
            "https://jam.example.com",
            PartyServerUrl.normalize(" Jam.Example.com "),
        )
    }

    @Test
    fun permitsLocalHttpOnlyForDevelopment() {
        assertEquals(
            "http://localhost:8000",
            PartyServerUrl.normalize("http://localhost:8000"),
        )
        assertEquals(
            "http://127.0.0.1:8000",
            PartyServerUrl.normalize("http://127.0.0.1:8000"),
        )
    }

    @Test
    fun rejectsCleartextPublicServersAndCredentials() {
        assertFailsWith<IllegalArgumentException> {
            PartyServerUrl.normalize("http://jam.example.com")
        }
        assertFailsWith<IllegalArgumentException> {
            PartyServerUrl.normalize("https://user:password@jam.example.com")
        }
    }

    @Test
    fun rejectsPathsQueriesAndInvalidPorts() {
        listOf(
            "https://jam.example.com/api",
            "https://jam.example.com?token=secret",
            "https://jam.example.com:70000",
        ).forEach { raw ->
            assertFailsWith<IllegalArgumentException> {
                PartyServerUrl.normalize(raw)
            }
        }
    }

    @Test
    fun normalizesPartyCodeAndValidatesLength() {
        assertEquals("ABC123", normalizePartyCode(" ab-c 123 "))
        assertFailsWith<IllegalArgumentException> {
            normalizePartyCode("ABC12")
        }
    }
    @Test
    fun rejectsPrivateAndSpecialHttpsServerOrigins() {
        listOf(
            "https://localhost",
            "https://127.0.0.1",
            "https://10.0.0.8",
            "https://192.168.1.10",
            "https://169.254.169.254",
            "https://jam.local",
            "https://jam.internal",
        ).forEach { raw ->
            assertFailsWith<IllegalArgumentException>(raw) {
                PartyServerUrl.normalize(raw)
            }
        }
    }

    @Test
    fun blocksDnsAnswersThatResolvePublicNamesToPrivateNetworks() {
        val privateAddress = InetAddress.getByName("192.168.1.12")
        val publicAddress = InetAddress.getByName("8.8.8.8")
        val loopbackAddress = InetAddress.getByName("127.0.0.1")

        assertTrue(
            PartyServerUrl.isAllowedServerResolution(
                "jam.example.com",
                listOf(publicAddress),
                allowLocal = false,
            ),
        )
        assertFalse(
            PartyServerUrl.isAllowedServerResolution(
                "jam.example.com",
                listOf(publicAddress, privateAddress),
                allowLocal = false,
            ),
        )
        assertFalse(
            PartyServerUrl.isAllowedServerResolution(
                "localhost",
                listOf(publicAddress),
                allowLocal = true,
            ),
        )
        assertTrue(
            PartyServerUrl.isAllowedServerResolution(
                "localhost",
                listOf(loopbackAddress),
                allowLocal = true,
            ),
        )
    }

    @Test
    fun detectsNumericAndSpecialUseHostnames() {
        assertTrue(PartyServerUrl.isPrivateOrSpecialHostname("192.168.0.1"))
        assertTrue(PartyServerUrl.isPrivateOrSpecialHostname("127.0.0.1"))
        assertTrue(PartyServerUrl.isPrivateOrSpecialHostname("10.0.0.1"))
        assertTrue(PartyServerUrl.isPrivateOrSpecialHostname("jam.local"))
        assertFalse(PartyServerUrl.isPrivateOrSpecialHostname("jam.example.com"))
    }

}
