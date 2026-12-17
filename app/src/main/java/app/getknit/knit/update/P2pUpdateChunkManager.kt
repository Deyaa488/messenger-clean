package app.getknit.knit.update

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

sealed class AssemblyOutcome {
    data class Ready(
        val stagedApkFile: File,
        val verification: ApkVerificationResult.Verified,
    ) : AssemblyOutcome()

    data class Incomplete(
        val reconciliation: ReconciliationResult,
    ) : AssemblyOutcome()

    data class SecurityRejected(
        val reason: String,
    ) : AssemblyOutcome()

    data class Failed(
        val reason: String,
    ) : AssemblyOutcome()
}

/**
 * Pure streaming chunk generator, bounded chunk reader, and verified APK assembler.
 * Never loads an entire APK into RAM — keeps at most 1 chunk (256 KiB) in memory at once.
 */
object P2pUpdateChunkManager {
    /**
     * Streams [apkFile] once to build a content-addressed [P2pUpdateManifest] with per-chunk
     * SHA-256 hashes, complete-file SHA-256, and canonical manifest hash.
     */
    fun buildManifestFromApk(
        apkFile: File,
        packageName: String,
        versionCode: Long,
        versionName: String,
        chunkSize: Int = P2pUpdateConstants.DEFAULT_CHUNK_SIZE,
    ): P2pUpdateManifest {
        require(apkFile.exists() && apkFile.isFile && apkFile.length() > 0L) { "APK file missing or empty" }
        require(chunkSize in P2pUpdateConstants.MIN_CHUNK_SIZE..P2pUpdateConstants.MAX_CHUNK_SIZE) {
            "Invalid chunkSize: $chunkSize"
        }
        val apkSize = apkFile.length()
        require(apkSize <= P2pUpdateConstants.MAX_APK_SIZE_BYTES) { "APK exceeds max size" }

        val fullDigest = MessageDigest.getInstance("SHA-256")
        val chunkHashes = ArrayList<String>(((apkSize + chunkSize - 1L) / chunkSize).toInt())
        val buffer = ByteArray(chunkSize)

        FileInputStream(apkFile).use { fis ->
            var remaining = apkSize
            while (remaining > 0L) {
                val toRead = minOf(chunkSize.toLong(), remaining).toInt()
                var offset = 0
                while (offset < toRead) {
                    val n = fis.read(buffer, offset, toRead - offset)
                    if (n <= 0) throw IOException("Unexpected EOF while chunking APK")
                    offset += n
                }
                val chunkMd = MessageDigest.getInstance("SHA-256")
                chunkMd.update(buffer, 0, toRead)
                chunkHashes.add(P2pUpdateConstants.bytesToHex(chunkMd.digest()))
                fullDigest.update(buffer, 0, toRead)
                remaining -= toRead
            }
        }

        val fullSha256 = P2pUpdateConstants.bytesToHex(fullDigest.digest())
        return P2pUpdateManifest(
            packageName = packageName,
            versionCode = versionCode,
            versionName = versionName,
            apkSize = apkSize,
            chunkSize = chunkSize,
            chunkCount = chunkHashes.size,
            apkSha256 = fullSha256,
            chunkHashes = chunkHashes,
        ).withCanonicalHash()
    }

    /**
     * Reads exactly one chunk [index] from [apkFile] using bounded random access (never loads full APK).
     */
    fun readChunk(
        apkFile: File,
        manifest: P2pUpdateManifest,
        index: Int,
    ): ByteArray? {
        val expectedLen = manifest.expectedChunkLength(index)
        if (expectedLen <= 0) return null
        val offset = index.toLong() * manifest.chunkSize.toLong()
        return runCatching {
            RandomAccessFile(apkFile, "r").use { raf ->
                if (offset + expectedLen > raf.length()) return@use null
                val out = ByteArray(expectedLen)
                raf.seek(offset)
                raf.readFully(out)
                out
            }
        }.getOrNull()
    }

    /**
     * Full assembly + integrity + cryptographic APK signature verification gate:
     * 1. Runs `storage.reconcileDiskState(manifest)` — if any chunk is missing or corrupted, stops
     *    and returns [AssemblyOutcome.Incomplete] so only those chunks are re-fetched.
     * 2. Streams every chunk `0 until chunkCount` into `assembled.tmp`, re-verifying every chunk's
     *    SHA-256 while reading and computing the running full-APK SHA-256.
     * 3. Confirms exact final byte length and complete APK SHA-256 match [manifest].
     * 4. Runs [verifier.verifyAssembledApk] (real APK Signature Scheme v2+ + permanent key fingerprint
     *    + package name + anti-downgrade check).
     * 5. Fail-closed: on ANY security/signature failure, deletes `assembled.tmp`, quarantines
     *    `manifest.apkSha256` via `storage.markRejectedAndWipe(...)`, and returns [AssemblyOutcome.SecurityRejected].
     * 6. On full pass: atomically promotes `assembled.tmp` to [finalStagingFile] and cleans raw chunks.
     */
    suspend fun assembleAndVerify(
        manifest: P2pUpdateManifest,
        storage: P2pUpdateStorage,
        verifier: ApkSignatureVerifier,
        installedVersionCode: Long,
        finalStagingFile: File,
        expectedPackageName: String = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
    ): AssemblyOutcome {
        val validationError = manifest.validate(expectedPackageName)
        if (validationError != null) {
            return AssemblyOutcome.SecurityRejected(validationError)
        }
        if (manifest.versionCode <= installedVersionCode) {
            return AssemblyOutcome.SecurityRejected("downgrade_or_same_version")
        }

        // Step 1: Exact disk reconciliation before assembly.
        val recon = storage.reconcileDiskState(manifest)
        if (!recon.isComplete(manifest.chunkCount)) {
            return AssemblyOutcome.Incomplete(recon)
        }

        // Step 2: Stream chunks in order into assembled.tmp while re-verifying every chunk hash + full SHA-256.
        val assembledTmp = storage.assembledTempFile(manifest.apkSha256)
        assembledTmp.parentFile?.mkdirs()
        runCatching { assembledTmp.delete() }

        val fullDigest = MessageDigest.getInstance("SHA-256")
        var totalWritten = 0L

        try {
            FileOutputStream(assembledTmp).use { fos ->
                val buf = ByteArray(manifest.chunkSize)
                for (index in 0 until manifest.chunkCount) {
                    val expectedLen = manifest.expectedChunkLength(index)
                    val chunkFile = storage.chunkFile(manifest.apkSha256, index)
                    if (!chunkFile.exists() || chunkFile.length() != expectedLen.toLong()) {
                        runCatching { chunkFile.delete() }
                        runCatching { assembledTmp.delete() }
                        return AssemblyOutcome.Incomplete(storage.reconcileDiskState(manifest))
                    }

                    val chunkDigest = MessageDigest.getInstance("SHA-256")
                    var chunkRead = 0
                    FileInputStream(chunkFile).use { fis ->
                        while (chunkRead < expectedLen) {
                            val n = fis.read(buf, chunkRead, expectedLen - chunkRead)
                            if (n <= 0) break
                            chunkRead += n
                        }
                    }
                    if (chunkRead != expectedLen) {
                        runCatching { chunkFile.delete() }
                        runCatching { assembledTmp.delete() }
                        return AssemblyOutcome.Incomplete(storage.reconcileDiskState(manifest))
                    }

                    chunkDigest.update(buf, 0, chunkRead)
                    val actualChunkHash = P2pUpdateConstants.bytesToHex(chunkDigest.digest())
                    val expectedChunkHash = P2pUpdateConstants.normalizeHex(manifest.chunkHashes[index])
                    if (!MessageDigest.isEqual(
                            P2pUpdateConstants.hexToBytes(expectedChunkHash),
                            P2pUpdateConstants.hexToBytes(actualChunkHash),
                        )
                    ) {
                        // Single chunk corrupted between reconcile and read: delete only this chunk!
                        runCatching { chunkFile.delete() }
                        runCatching { assembledTmp.delete() }
                        return AssemblyOutcome.Incomplete(storage.reconcileDiskState(manifest))
                    }

                    fos.write(buf, 0, chunkRead)
                    fullDigest.update(buf, 0, chunkRead)
                    totalWritten += chunkRead
                }
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: IOException) {
            runCatching { assembledTmp.delete() }
            return AssemblyOutcome.Failed("assembly_io_error")
        }

        // Step 3: Verify exact assembled file length and complete SHA-256.
        val actualFullSha = P2pUpdateConstants.bytesToHex(fullDigest.digest())
        val expectedFullSha = P2pUpdateConstants.normalizeHex(manifest.apkSha256)
        if (totalWritten != manifest.apkSize ||
            !MessageDigest.isEqual(
                P2pUpdateConstants.hexToBytes(expectedFullSha),
                P2pUpdateConstants.hexToBytes(actualFullSha),
            )
        ) {
            runCatching { assembledTmp.delete() }
            storage.markRejectedAndWipe(manifest.apkSha256)
            return AssemblyOutcome.SecurityRejected("assembled_apk_hash_mismatch")
        }

        // Step 4: Mandatory real cryptographic APK Signature Scheme v2+ verification gate.
        when (
            val sigResult =
                verifier.verifyAssembledApk(
                    apkFile = assembledTmp,
                    expectedPackageName = expectedPackageName,
                    expectedVersionCode = manifest.versionCode,
                    installedVersionCode = installedVersionCode,
                )
        ) {
            is ApkVerificationResult.Rejected -> {
                // Fail closed: destroy assembled APK + chunks and quarantine this hash.
                runCatching { assembledTmp.delete() }
                storage.markRejectedAndWipe(manifest.apkSha256)
                return AssemblyOutcome.SecurityRejected(sigResult.reason)
            }

            is ApkVerificationResult.Verified -> {
                // Step 5: Promote verified APK atomically into staging path and reclaim chunk storage.
                finalStagingFile.parentFile?.mkdirs()
                val stagingTmp = File(finalStagingFile.parentFile, "${finalStagingFile.name}.tmp")
                try {
                    assembledTmp.copyTo(stagingTmp, overwrite = true)
                    if (finalStagingFile.exists() && !finalStagingFile.delete()) {
                        stagingTmp.copyTo(finalStagingFile, overwrite = true)
                        stagingTmp.delete()
                    } else if (!stagingTmp.renameTo(finalStagingFile)) {
                        stagingTmp.copyTo(finalStagingFile, overwrite = true)
                        stagingTmp.delete()
                    }
                    runCatching { assembledTmp.delete() }
                    storage.cleanupChunksOnly(manifest.apkSha256)
                    return AssemblyOutcome.Ready(finalStagingFile, sigResult)
                } catch (_: IOException) {
                    runCatching { stagingTmp.delete() }
                    runCatching { assembledTmp.delete() }
                    return AssemblyOutcome.Failed("staging_promote_error")
                }
            }
        }
    }
}
