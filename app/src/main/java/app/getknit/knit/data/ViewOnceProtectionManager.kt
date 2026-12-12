package app.getknit.knit.data

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Invisible wire-compatible marker prepended to View-Once image messages so both sender and receiver
 * recognize View-Once protection without altering the Room database schema or mesh frame protocol.
 */
const val VIEW_ONCE_MARKER = "\u2063VIEWONCE\u2063"

/** Controls `WindowManager.LayoutParams.FLAG_SECURE` on the host window. */
interface SecureWindowController {
    fun setSecure(enabled: Boolean)
}

/** Abstracts persistent blob read/purge operations for View-Once images. */
interface ViewOnceBlobStore {
    suspend fun readBytes(hash: String): ByteArray?

    suspend fun purge(hash: String)

    suspend fun exists(hash: String): Boolean
}

/** Abstracts persistent tracking of already-viewed View-Once message IDs. */
interface ViewOnceConsumedStore {
    fun isConsumed(messageId: String): Boolean

    fun markConsumed(messageId: String)
}

/**
 * Manages the full lifecycle of View-Once protected images:
 * 1. Enables `FLAG_SECURE` before exposing decrypted image bytes.
 * 2. Allows viewing strictly once per message.
 * 3. Immediately wipes in-memory bytes, purges persistent blob storage, clears UI cache,
 *    and disables `FLAG_SECURE` as soon as the viewer closes (or on lifecycle exit).
 */
class ViewOnceProtectionManager(
    private val windowController: SecureWindowController,
    private val blobStore: ViewOnceBlobStore,
    private val consumedStore: ViewOnceConsumedStore,
    private val onClearUiCache: () -> Unit = {},
) {
    sealed class OpenResult {
        data class Ready(
            val bytes: ByteArray,
        ) : OpenResult()

        data object AlreadyViewed : OpenResult()

        data object Unavailable : OpenResult()
    }

    private val lock = ReentrantLock()
    private var activeMessageId: String? = null
    private var activeBlobHash: String? = null
    private var activeBuffer: ByteArray? = null
    private var secureFlagActive: Boolean = false

    fun isConsumed(messageId: String): Boolean = consumedStore.isConsumed(messageId)

    fun isViewerActive(): Boolean = lock.withLock { activeMessageId != null }

    fun isSecureFlagActive(): Boolean = lock.withLock { secureFlagActive }

    fun hasInMemoryCache(): Boolean = lock.withLock { activeBuffer != null }

    /**
     * Opens a View-Once image for its single allowed viewing session.
     * Enables `FLAG_SECURE` before decrypting or returning any image bytes.
     */
    suspend fun open(
        messageId: String,
        blobHash: String?,
        decrypt: (ByteArray) -> ByteArray? = { it },
    ): OpenResult {
        if (messageId.isBlank() || consumedStore.isConsumed(messageId)) {
            return OpenResult.AlreadyViewed
        }
        if (blobHash.isNullOrBlank()) {
            consumedStore.markConsumed(messageId)
            return OpenResult.AlreadyViewed
        }

        // Enable FLAG_SECURE before reading or exposing any image data.
        setSecureInternal(true)

        val raw = blobStore.readBytes(blobHash)
        if (raw == null) {
            consumedStore.markConsumed(messageId)
            setSecureInternal(false)
            return OpenResult.AlreadyViewed
        }

        val decrypted =
            try {
                decrypt(raw)
            } finally {
                raw.fill(0)
            }

        if (decrypted == null) {
            setSecureInternal(false)
            return OpenResult.Unavailable
        }

        lock.withLock {
            // Wipe any previously held buffer if a second open somehow raced.
            activeBuffer?.fill(0)
            activeMessageId = messageId
            activeBlobHash = blobHash
            activeBuffer = decrypted
        }

        return OpenResult.Ready(decrypted.copyOf())
    }

    /**
     * Immediately wipes the in-memory image buffer, marks the message as viewed, purges the blob
     * from persistent storage, clears UI/WebView caches, and optionally clears `FLAG_SECURE`.
     *
     * Pass [clearSecureFlag] = false when purging during `ON_STOP` so Android keeps `FLAG_SECURE`
     * active for the Recents snapshot, then call [clearSecureFlagIfIdle] on `ON_RESUME` / `onDispose`.
     */
    suspend fun closeAndPurge(
        messageId: String? = null,
        fallbackBlobHash: String? = null,
        clearSecureFlag: Boolean = true,
    ) {
        val targetId: String?
        val targetHash: String?
        lock.withLock {
            targetId = messageId?.takeIf { it.isNotBlank() } ?: activeMessageId
            targetHash = activeBlobHash ?: fallbackBlobHash
            activeBuffer?.fill(0)
            activeBuffer = null
            activeMessageId = null
            activeBlobHash = null
        }

        try {
            if (targetId != null) {
                consumedStore.markConsumed(targetId)
            }
            if (!targetHash.isNullOrBlank()) {
                blobStore.purge(targetHash)
            }
            onClearUiCache()
        } finally {
            if (clearSecureFlag) {
                setSecureInternal(false)
            }
        }
    }

    /** Clears `FLAG_SECURE` whenever no View-Once image is actively displayed. */
    fun clearSecureFlagIfIdle() {
        val shouldClear = lock.withLock { activeMessageId == null && secureFlagActive }
        if (shouldClear) {
            setSecureInternal(false)
        }
    }

    /** Forces `FLAG_SECURE` off and zeroes any in-memory buffer during teardown/dispose. */
    fun forceReleaseWindow() {
        lock.withLock {
            activeBuffer?.fill(0)
            activeBuffer = null
            activeMessageId = null
            activeBlobHash = null
        }
        setSecureInternal(false)
    }

    private fun setSecureInternal(enabled: Boolean) {
        lock.withLock {
            if (secureFlagActive == enabled) return
            secureFlagActive = enabled
        }
        windowController.setSecure(enabled)
    }
}
