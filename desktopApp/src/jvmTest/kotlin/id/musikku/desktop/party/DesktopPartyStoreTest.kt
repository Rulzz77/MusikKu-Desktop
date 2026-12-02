package id.musikku.desktop.party

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DesktopPartyStoreTest {
    @Test
    fun createsAndPersistsStableAnonymousDeviceIdentity() {
        val directory = Files.createTempDirectory("musikKu-party-store")
        val file = directory.resolve("party.json")
        try {
            val store = DesktopPartyStore(file)
            val first = store.load()
            val second = DesktopPartyStore(file).load()

            assertEquals(first.deviceId, second.deviceId)
            assertEquals(36, first.deviceId.length)
            assertTrue(Files.exists(file))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun savesNicknameAndServerWithoutPersistingMembershipCredentials() {
        val directory = Files.createTempDirectory("musikKu-party-store")
        val file = directory.resolve("party.json")
        try {
            val store = DesktopPartyStore(file)
            val initial = store.load()
            val updated = initial.copy(
                nickname = "  Listener One  ".trim(),
                customServerUrl = "https://jam.example.com",
            )
            store.save(updated)

            val restored = DesktopPartyStore(file).load()
            val persisted = Files.readString(file)
            assertEquals(updated.deviceId, restored.deviceId)
            assertEquals("Listener One", restored.nickname)
            assertEquals("https://jam.example.com", restored.customServerUrl)
            assertFalse(persisted.contains("token", ignoreCase = true))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsMalformedDeviceIdentity() {
        val directory = Files.createTempDirectory("musikKu-party-store")
        val file = directory.resolve("party.json")
        try {
            val store = DesktopPartyStore(file)
            val initial = store.load()
            kotlin.test.assertFailsWith<IllegalArgumentException> {
                store.save(initial.copy(deviceId = "not-a-uuid"))
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
