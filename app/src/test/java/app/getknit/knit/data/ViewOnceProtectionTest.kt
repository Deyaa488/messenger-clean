package app.getknit.knit.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewOnceProtectionTest {
    private class FakeWindowController : SecureWindowController {
        var secureEnabled: Boolean = false
        val transitions = mutableListOf<Boolean>()

        override fun setSecure(enabled: Boolean) {
            secureEnabled = enabled
            transitions.add(enabled)
        }
    }

    private class FakeBlobStore(
        initial: Map<String, ByteArray> = emptyMap(),
    ) : ViewOnceBlobStore {
        private val store = initial.mapValues { it.value.copyOf() }.toMutableMap()
        val purgedHashes = mutableListOf<String>()

        override suspend fun readBytes(hash: String): ByteArray? = store[hash]?.copyOf()

        override suspend fun purge(hash: String) {
            store.remove(hash)?.fill(0)
            purgedHashes.add(hash)
        }

        override suspend fun exists(hash: String): Boolean = store.containsKey(hash)
    }

    private class FakeConsumedStore : ViewOnceConsumedStore {
        private val consumed = mutableSetOf<String>()

        override fun isConsumed(messageId: String): Boolean = consumed.contains(messageId)

        override fun markConsumed(messageId: String) {
            consumed.add(messageId)
        }
    }

    @Test
    fun openingViewOnceImage_enablesFlagSecure_andClosingPurgesMemoryStorageAndClearsFlagSecure() =
        runTest {
            val window = FakeWindowController()
            val secretImage = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x11, 0x22, 0x33)
            val blobStore = FakeBlobStore(mapOf("hash_vo_1" to secretImage))
            val consumedStore = FakeConsumedStore()
            var uiCacheClearedCount = 0

            val manager =
                ViewOnceProtectionManager(
                    windowController = window,
                    blobStore = blobStore,
                    consumedStore = consumedStore,
                    onClearUiCache = { uiCacheClearedCount++ },
                )

            // Before open: FLAG_SECURE is off and blob exists.
            assertFalse(window.secureEnabled)
            assertTrue(blobStore.exists("hash_vo_1"))

            // Step 1: Open View-Once image -> FLAG_SECURE turns ON and image bytes are returned.
            val result = manager.open(messageId = "msg_1", blobHash = "hash_vo_1")
            assertTrue(result is ViewOnceProtectionManager.OpenResult.Ready)
            assertArrayEquals(secretImage, (result as ViewOnceProtectionManager.OpenResult.Ready).bytes)
            assertTrue(window.secureEnabled)
            assertTrue(manager.isViewerActive())
            assertTrue(manager.hasInMemoryCache())

            // Step 2: Close viewer -> memory cache wiped, blob purged from storage, UI cache cleared, FLAG_SECURE OFF.
            manager.closeAndPurge(messageId = "msg_1")

            assertFalse("FLAG_SECURE must be cleared immediately after closing viewer", window.secureEnabled)
            assertFalse("Viewer must no longer be active", manager.isViewerActive())
            assertFalse("In-memory cache must be wiped", manager.hasInMemoryCache())
            assertFalse("Blob must not remain in persistent storage", blobStore.exists("hash_vo_1"))
            assertNull("Reading purged blob must return null", blobStore.readBytes("hash_vo_1"))
            assertTrue("Message must be recorded as consumed", consumedStore.isConsumed("msg_1"))
            assertEquals("UI/WebView cache clear must be invoked", 1, uiCacheClearedCount)
            assertEquals(listOf(true, false), window.transitions)

            // Step 3: Attempting to reopen the same View-Once image must fail and NOT re-enable FLAG_SECURE.
            val secondOpen = manager.open(messageId = "msg_1", blobHash = "hash_vo_1")
            assertEquals(ViewOnceProtectionManager.OpenResult.AlreadyViewed, secondOpen)
            assertFalse("FLAG_SECURE must stay off on rejected reopen", window.secureEnabled)
        }

    @Test
    fun backgroundPurge_keepsFlagSecureForRecentsSnapshot_andClearsOnResume() =
        runTest {
            val window = FakeWindowController()
            val blobStore = FakeBlobStore(mapOf("hash_vo_2" to byteArrayOf(1, 2, 3, 4)))
            val consumedStore = FakeConsumedStore()

            val manager =
                ViewOnceProtectionManager(
                    windowController = window,
                    blobStore = blobStore,
                    consumedStore = consumedStore,
                )

            val opened = manager.open(messageId = "msg_2", blobHash = "hash_vo_2")
            assertTrue(opened is ViewOnceProtectionManager.OpenResult.Ready)
            assertTrue(window.secureEnabled)

            // Simulate app going to background (ON_STOP): purge storage & memory immediately,
            // keep FLAG_SECURE set so Android Recents renders a black preview.
            manager.closeAndPurge(clearSecureFlag = false)
            assertFalse("Blob must be purged immediately on background", blobStore.exists("hash_vo_2"))
            assertFalse("In-memory buffer must be wiped", manager.hasInMemoryCache())
            assertTrue("FLAG_SECURE stays set for Recents blackout", window.secureEnabled)

            // Simulate returning to app (ON_RESUME): FLAG_SECURE clears because viewer is idle.
            manager.clearSecureFlagIfIdle()
            assertFalse("FLAG_SECURE must be cleared when returning to normal app screens", window.secureEnabled)
        }
}
