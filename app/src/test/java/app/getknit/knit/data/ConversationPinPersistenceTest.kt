package app.getknit.knit.data

import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies Item 8: once a user manually unpins "nearby" (Community), restarting the app
 * (creating a brand-new ConversationPinStore backed by the same persisted storage) MUST keep
 * "nearby" unpinned rather than re-pinning it automatically.
 */
class ConversationPinPersistenceTest {
    private fun fakePrefs(backing: MutableMap<String, Boolean>): SharedPreferences {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putBoolean(any(), any()) } answers {
            backing[firstArg()] = secondArg()
            editor
        }
        every { editor.commit() } returns true

        val prefs = mockk<SharedPreferences>(relaxed = true)
        every { prefs.contains(any()) } answers { backing.containsKey(firstArg()) }
        every { prefs.getBoolean(any(), any()) } answers { backing[firstArg()] ?: secondArg() }
        every { prefs.edit() } returns editor
        return prefs
    }

    @Test
    fun nearbyDefaultsToPinnedUntilUserUnpins_andStaysUnpinnedAfterColdRestart() {
        val persistedDisk = mutableMapOf<String, Boolean>()

        // Session 1: fresh install — "nearby" defaults to pinned
        val session1 = ConversationPinStore(fakePrefs(persistedDisk))
        assertTrue(session1.isPinned("nearby", defaultPinned = true))

        // User explicitly unpins "nearby"
        session1.setPinned("nearby", false)
        assertFalse(session1.isPinned("nearby", defaultPinned = true))

        // Session 2: full app kill & cold restart — brand new store reading same persisted disk
        val session2 = ConversationPinStore(fakePrefs(persistedDisk))
        assertFalse(
            "Community ('nearby') must remain unpinned after full app restart!",
            session2.isPinned("nearby", defaultPinned = true),
        )

        // User can still re-pin manually later and it persists too
        session2.setPinned("nearby", true)
        val session3 = ConversationPinStore(fakePrefs(persistedDisk))
        assertTrue(session3.isPinned("nearby", defaultPinned = true))
    }
}
