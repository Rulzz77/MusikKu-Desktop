package id.musikku.desktop.party

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
}
