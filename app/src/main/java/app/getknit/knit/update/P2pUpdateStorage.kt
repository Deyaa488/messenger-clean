package app.getknit.knit.update

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Atomic, crash-safe, non-backup disk storage for P2P update manifests, verified chunks,
 * notification dedup metadata, and rejected-APK blocklist.
 *
 * Directory layout under [rootDir] (`context.noBackupFilesDir/p2p_updates`):
 * - `rejected_hashes.json` — SHA-256 hashes of tampered/invalid APKs that failed the signature gate.
 * - `<apkSha256>/manifest.json` — validated content-addressed manifest.
 * - `<apkSha256>/meta.json` — notification dedup & staging metadata.
 * - `<apkSha256>/chunks/<index>.chunk` — individually SHA-256 verified chunk files.
 * - `<apkSha256>/assembled.tmp` — temporary assembly target (never exposed to installer).
 *
 * Pure JVM (java.io + kotlinx.serialization) so all recovery, corruption, and concurrency paths
 * are directly JVM unit-testable.
 */
class P2pUpdateStorage(
    private val rootDir: File,
    private val maxRetainedUpdates: Int = DEFAULT_MAX_RETAINED_UPDATES,
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private val hashLocks = ConcurrentHashMap<String, Mutex>()
    private val rejectLock = Mutex()

    init {
        rootDir.mkdirs()
    }

    private fun lockFor(apkSha256: String): Mutex =
        hashLocks.computeIfAbsent(P2pUpdateConstants.normalizeHex(apkSha256)) { Mutex() }

    private fun updateDir(apkSha256: String): File {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        require(P2pUpdateConstants.isValidSha256Hex(clean)) { "Invalid apkSha256 path key" }
        return File(rootDir, clean)
    }

    private fun chunksDir(apkSha256: String): File = File(updateDir(apkSha256), "chunks")

    private fun manifestFile(apkSha256: String): File = File(updateDir(apkSha256), "manifest.json")

    private fun metaFile(apkSha256: String): File = File(updateDir(apkSha256), "meta.json")

    fun chunkFile(
        apkSha256: String,
        index: Int,
    ): File = File(chunksDir(apkSha256), "$index.chunk")

    fun assembledTempFile(apkSha256: String): File = File(updateDir(apkSha256), "assembled.tmp")

    private fun rejectedFile(): File = File(rootDir, "rejected_hashes.json")

    @Serializable
    private data class RejectedLedger(
        val hashes: Set<String> = emptySet(),
    )

    /** Returns true if [apkSha256] previously failed signature/integrity verification and is quarantined. */
    suspend fun isRejected(apkSha256: String): Boolean =
        rejectLock.withLock {
            val clean = P2pUpdateConstants.normalizeHex(apkSha256)
            readRejectedLedger().hashes.contains(clean)
        }

    /** Permanently records [apkSha256] as rejected and deletes all its chunks/manifest on disk. */
    suspend fun markRejectedAndWipe(apkSha256: String) {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        rejectLock.withLock {
            val current = readRejectedLedger().hashes.toMutableSet()
            current.add(clean)
            // Keep ledger bounded to prevent unbounded growth.
            val bounded = if (current.size > MAX_REJECTED_ENTRIES) current.toList().takeLast(MAX_REJECTED_ENTRIES).toSet() else current
            atomicWriteText(rejectedFile(), json.encodeToString(RejectedLedger(bounded)))
        }
        deleteUpdate(clean)
    }

    private fun readRejectedLedger(): RejectedLedger {
        val f = rejectedFile()
        if (!f.exists()) return RejectedLedger()
        return runCatching { json.decodeFromString<RejectedLedger>(f.readText(Charsets.UTF_8)) }
            .getOrDefault(RejectedLedger())
    }

    /** Persists a validated manifest atomically. */
    suspend fun saveManifest(manifest: P2pUpdateManifest) {
        require(manifest.validate(manifest.packageName) == null) { "Refusing to save invalid manifest" }
        val clean = P2pUpdateConstants.normalizeHex(manifest.apkSha256)
        lockFor(clean).withLock {
            val dir = updateDir(clean)
            dir.mkdirs()
            chunksDir(clean).mkdirs()
            atomicWriteText(manifestFile(clean), json.encodeToString(manifest))
        }
    }

    /** Loads a persisted manifest, returning null if absent or corrupted. */
    suspend fun loadManifest(apkSha256: String): P2pUpdateManifest? {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        if (!P2pUpdateConstants.isValidSha256Hex(clean)) return null
        return lockFor(clean).withLock {
            val f = manifestFile(clean)
            if (!f.exists()) return@withLock null
            runCatching { json.decodeFromString<P2pUpdateManifest>(f.readText(Charsets.UTF_8)) }
                .getOrNull()
                ?.takeIf { it.validate(it.packageName) == null }
        }
    }

    /** Lists all valid persisted manifests on disk, newest versionCode first. */
    suspend fun listPersistedManifests(): List<P2pUpdateManifest> {
        val dirs = rootDir.listFiles()?.filter { it.isDirectory && P2pUpdateConstants.isValidSha256Hex(it.name) }.orEmpty()
        val result = mutableListOf<P2pUpdateManifest>()
        for (dir in dirs) {
            loadManifest(dir.name)?.let { result.add(it) }
        }
        return result.sortedByDescending { it.versionCode }
    }

    suspend fun loadMeta(apkSha256: String): P2pUpdateMeta {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        if (!P2pUpdateConstants.isValidSha256Hex(clean)) return P2pUpdateMeta()
        return lockFor(clean).withLock {
            val f = metaFile(clean)
            if (!f.exists()) return@withLock P2pUpdateMeta()
            runCatching { json.decodeFromString<P2pUpdateMeta>(f.readText(Charsets.UTF_8)) }
                .getOrDefault(P2pUpdateMeta())
        }
    }

    suspend fun updateMeta(
        apkSha256: String,
        transform: (P2pUpdateMeta) -> P2pUpdateMeta,
    ): P2pUpdateMeta {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        return lockFor(clean).withLock {
            updateDir(clean).mkdirs()
            val f = metaFile(clean)
            val current =
                if (f.exists()) {
                    runCatching { json.decodeFromString<P2pUpdateMeta>(f.readText(Charsets.UTF_8)) }
                        .getOrDefault(P2pUpdateMeta())
                } else {
                    P2pUpdateMeta()
                }
            val updated = transform(current)
            atomicWriteText(f, json.encodeToString(updated))
            updated
        }
    }

    /**
     * Atomically verifies and persists a single chunk [index] for [manifest].
     *
     * Writes to `<index>.tmp`, validates exact expected length and SHA-256 against
     * `manifest.chunkHashes[index]`, fsyncs, and atomically promotes to `<index>.chunk`.
     * Returns true ONLY if the chunk verified and was durably promoted; deletes `.tmp` on any failure.
     */
    suspend fun writeVerifiedChunk(
        manifest: P2pUpdateManifest,
        index: Int,
        bytes: ByteArray,
    ): Boolean {
        val expectedLen = manifest.expectedChunkLength(index)
        if (expectedLen <= 0 || bytes.size != expectedLen) return false
        val expectedHash = P2pUpdateConstants.normalizeHex(manifest.chunkHashes[index])
        val actualHash = P2pUpdateConstants.sha256Hex(bytes)
        if (!MessageDigest.isEqual(
                P2pUpdateConstants.hexToBytes(expectedHash),
                P2pUpdateConstants.hexToBytes(actualHash),
            )
        ) {
            return false
        }

        val clean = P2pUpdateConstants.normalizeHex(manifest.apkSha256)
        return lockFor(clean).withLock {
            val dir = chunksDir(clean).apply { mkdirs() }
            val tmp = File(dir, "$index.${System.nanoTime()}.tmp")
            val dest = File(dir, "$index.chunk")
            try {
                FileOutputStream(tmp).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    fos.fd.sync()
                }
                if (dest.exists() && !dest.delete()) {
                    // Fallback overwrite on platforms where rename doesn't replace.
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                } else if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                true
            } catch (_: IOException) {
                runCatching { tmp.delete() }
                false
            }
        }
    }

    /**
     * Exact on-disk reconciliation algorithm:
     * - Removes stray `*.tmp` files (never treated as verified).
     * - Inspects every expected chunk index `0 until manifest.chunkCount`.
     * - Verifies BOTH exact byte length AND recalculated SHA-256 from disk.
     * - Deletes any corrupted or truncated chunk file and records its index in both
     *   [ReconciliationResult.corruptedIndices] and [ReconciliationResult.missingIndices].
     * - Never trusts any cached "verified" boolean.
     */
    suspend fun reconcileDiskState(manifest: P2pUpdateManifest): ReconciliationResult {
        val clean = P2pUpdateConstants.normalizeHex(manifest.apkSha256)
        return lockFor(clean).withLock {
            val dir = chunksDir(clean)
            if (!dir.exists()) {
                return@withLock ReconciliationResult(
                    verifiedIndices = emptySet(),
                    missingIndices = (0 until manifest.chunkCount).toList(),
                    corruptedIndices = emptyList(),
                    verifiedBytes = 0L,
                )
            }

            // Clean up any interrupted partial .tmp files first.
            dir.listFiles()?.forEach { f ->
                if (f.name.endsWith(".tmp")) runCatching { f.delete() }
            }

            val verified = LinkedHashSet<Int>(manifest.chunkCount)
            val missing = ArrayList<Int>()
            val corrupted = ArrayList<Int>()
            var verifiedBytes = 0L

            for (index in 0 until manifest.chunkCount) {
                val expectedLen = manifest.expectedChunkLength(index)
                val f = File(dir, "$index.chunk")
                if (!f.exists() || !f.isFile) {
                    missing.add(index)
                    continue
                }
                val expectedHash = P2pUpdateConstants.normalizeHex(manifest.chunkHashes[index])
                val actualLen = f.length()
                val hashOk =
                    actualLen == expectedLen.toLong() &&
                        runCatching {
                            val diskHash = computeFileSha256(f)
                            MessageDigest.isEqual(
                                P2pUpdateConstants.hexToBytes(expectedHash),
                                P2pUpdateConstants.hexToBytes(diskHash),
                            )
                        }.getOrDefault(false)

                if (hashOk) {
                    verified.add(index)
                    verifiedBytes += actualLen
                } else {
                    runCatching { f.delete() }
                    corrupted.add(index)
                    missing.add(index)
                }
            }

            ReconciliationResult(
                verifiedIndices = verified,
                missingIndices = missing,
                corruptedIndices = corrupted,
                verifiedBytes = verifiedBytes,
            )
        }
    }

    /** Deletes only the raw `chunks/` directory after verified staging to reclaim disk space. */
    suspend fun cleanupChunksOnly(apkSha256: String) {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        lockFor(clean).withLock {
            runCatching { chunksDir(clean).deleteRecursively() }
            runCatching { assembledTempFile(clean).delete() }
        }
    }

    /** Deletes all files for [apkSha256]. */
    suspend fun deleteUpdate(apkSha256: String) {
        val clean = P2pUpdateConstants.normalizeHex(apkSha256)
        if (!P2pUpdateConstants.isValidSha256Hex(clean)) return
        lockFor(clean).withLock {
            runCatching { updateDir(clean).deleteRecursively() }
        }
    }

    /**
     * Bounded storage cleanup: keeps [protectedHashes] untouched and retains up to
     * [maxRetainedUpdates] most recently updated other directories, preventing unbounded growth
     * without deleting an active/valid transfer merely because another update appeared.
     */
    suspend fun pruneExcessUpdates(protectedHashes: Set<String>) {
        val protectedNorm = protectedHashes.map { P2pUpdateConstants.normalizeHex(it) }.toSet()
        val dirs =
            rootDir
                .listFiles()
                ?.filter { it.isDirectory && P2pUpdateConstants.isValidSha256Hex(it.name) && it.name !in protectedNorm }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()

        val allowedExtra = (maxRetainedUpdates - protectedNorm.size).coerceAtLeast(0)
        dirs.drop(allowedExtra).forEach { dir ->
            deleteUpdate(dir.name)
        }
    }

    private fun atomicWriteText(
        target: File,
        text: String,
    ) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(text.toByteArray(Charsets.UTF_8))
            fos.flush()
            fos.fd.sync()
        }
        if (target.exists() && !target.delete()) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        } else if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        const val DEFAULT_MAX_RETAINED_UPDATES = 2
        private const val MAX_REJECTED_ENTRIES = 128

        fun computeFileSha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(32 * 1024)
            FileInputStream(file).use { fis ->
                while (true) {
                    val n = fis.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            return P2pUpdateConstants.bytesToHex(md.digest())
        }
    }
}
