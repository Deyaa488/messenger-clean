package app.getknit.knit.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Result of verifying an assembled, uninstalled APK before any ready-to-install notification
 * or PackageInstaller handoff is permitted.
 */
sealed class ApkVerificationResult {
    data class Verified(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val signerSha256: String,
    ) : ApkVerificationResult()

    data class Rejected(
        val reason: String,
    ) : ApkVerificationResult()
}

/**
 * Local device installation inspection for P2P update source eligibility (Part I).
 */
data class LocalInstalledApkInfo(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val sourceApkFile: File?,
    val isSplitInstall: Boolean,
    val signerMatchesPermanentKey: Boolean,
    val sourceEligible: Boolean,
    val ineligibilityReason: String? = null,
)

/**
 * Abstraction for APK signature verification so production uses Android's real cryptographic
 * verifier while JVM unit tests can exercise both real ZIP/APK-Sig-Block checks and controlled
 * signer-verification fixtures.
 */
interface ApkSignatureVerifier {
    fun verifyAssembledApk(
        apkFile: File,
        expectedPackageName: String,
        expectedVersionCode: Long,
        installedVersionCode: Long,
    ): ApkVerificationResult
}

/**
 * Production Android APK signature verification gate (minSdk 29, targetSdk 36).
 *
 * Verification guarantees:
 * 1. **APK Signature Scheme v2/v3 block presence**: Independently parses the ZIP End-of-Central-Directory
 *    (EOCD) and verifies the `"APK Sig Block 42"` magic immediately preceding Central Directory so
 *    unsigned or v1-only JAR-signed APKs are rejected before trusting any metadata.
 * 2. **Full cryptographic signature verification via Android framework**: Calls
 *    `PackageManager.getPackageArchiveInfo(apkPath, GET_SIGNING_CERTIFICATES)`. On API 28+ (`minSdk = 29`),
 *    Android's `PackageParser` / `ParsingPackageUtils.getSigningDetails()` invokes `ApkSignatureVerifier.verify()`,
 *    which cryptographically verifies the APK Signature Scheme v2/v3 digests and signatures across the entire
 *    APK file — returning `null` if any byte of the APK or signature block is modified.
 * 3. **Package identity & anti-downgrade**: Confirms `packageName == expectedPackageName`,
 *    `longVersionCode == expectedVersionCode`, and `longVersionCode > installedVersionCode`.
 * 4. **Single permanent release key check (constant-time)**: Rejects multiple signers and compares
 *    `SHA-256(signingInfo.apkContentsSigners[0].toByteArray())` in constant time (`MessageDigest.isEqual`)
 *    against [expectedCertSha256Hex] (`30:F9:DC:56:...`).
 */
class AndroidApkSignatureVerifier(
    private val context: Context,
    private val expectedCertSha256Hex: String = P2pUpdateConstants.PERMANENT_RELEASE_CERT_SHA256,
) : ApkSignatureVerifier {
    override fun verifyAssembledApk(
        apkFile: File,
        expectedPackageName: String,
        expectedVersionCode: Long,
        installedVersionCode: Long,
    ): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.Rejected("apk_file_missing")
        }
        // Step 1: Independently confirm APK Signature Scheme v2/v3 block is structurally present.
        if (!hasApkSigningBlockV2Plus(apkFile)) {
            return ApkVerificationResult.Rejected("missing_apk_sig_block_v2")
        }
        // Step 2: Run Android's cryptographic PackageManager archive signature verification.
        val pkgInfo =
            getArchivePackageInfoWithSigning(context.packageManager, apkFile.absolutePath)
                ?: return ApkVerificationResult.Rejected("invalid_or_tampered_apk_signature")

        // Step 3: Package name and strict anti-downgrade check.
        if (pkgInfo.packageName != expectedPackageName) {
            return ApkVerificationResult.Rejected("package_name_mismatch")
        }
        val archiveVersionCode = pkgInfo.longVersionCode
        if (archiveVersionCode != expectedVersionCode) {
            return ApkVerificationResult.Rejected("version_code_mismatch")
        }
        if (archiveVersionCode <= installedVersionCode) {
            return ApkVerificationResult.Rejected("downgrade_or_same_version")
        }

        // Step 4: Constant-time comparison against the permanent release signing certificate fingerprint.
        val signingInfo = pkgInfo.signingInfo ?: return ApkVerificationResult.Rejected("missing_signing_info")
        if (signingInfo.hasMultipleSigners()) {
            return ApkVerificationResult.Rejected("multiple_signers_not_allowed")
        }
        val signers = signingInfo.apkContentsSigners
        if (signers.isNullOrEmpty()) {
            return ApkVerificationResult.Rejected("empty_apk_signers")
        }
        val actualCertSha256 = P2pUpdateConstants.sha256Hex(signers[0].toByteArray())
        val expectedBytes = P2pUpdateConstants.hexToBytes(expectedCertSha256Hex)
        val actualBytes = P2pUpdateConstants.hexToBytes(actualCertSha256)
        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            return ApkVerificationResult.Rejected("signing_certificate_mismatch")
        }

        return ApkVerificationResult.Verified(
            packageName = pkgInfo.packageName,
            versionCode = archiveVersionCode,
            versionName = pkgInfo.versionName.orEmpty(),
            signerSha256 = actualCertSha256.uppercase(),
        )
    }

    companion object {
        private val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)
        private const val ZIP_EOCD_SIG = 0x06054b50
        private const val ZIP_EOCD_MIN_SIZE = 22
        private const val ZIP_MAX_COMMENT_SIZE = 65_535

        /**
         * Inspects this device's own installed Knit package to determine whether it is eligible
         * to act as a P2P update source.
         *
         * Split-APK installs (e.g., Play App Bundle) are explicitly marked ineligible because
         * merging splits locally requires re-signing with an ad-hoc key (`ShareApk.kt`), which
         * cannot pass the receiver's permanent release-signature verification gate.
         */
        fun inspectLocalInstalledApk(
            context: Context,
            expectedCertSha256Hex: String = P2pUpdateConstants.PERMANENT_RELEASE_CERT_SHA256,
        ): LocalInstalledApkInfo {
            val pm = context.packageManager
            val pkgName = context.packageName
            val pkgInfo = getInstalledPackageInfoWithSigning(pm, pkgName)
            val versionCode = pkgInfo?.longVersionCode ?: 0L
            val versionName = pkgInfo?.versionName.orEmpty()
            val appInfo = context.applicationInfo
            val isSplit = !appInfo.splitSourceDirs.isNullOrEmpty()
            val sourceFile = appInfo.sourceDir?.let(::File)?.takeIf { it.exists() && it.isFile }

            val signerMatches =
                runCatching {
                    val si = pkgInfo?.signingInfo ?: return@runCatching false
                    if (si.hasMultipleSigners()) return@runCatching false
                    val signer = si.apkContentsSigners?.firstOrNull() ?: return@runCatching false
                    val actual = P2pUpdateConstants.sha256Hex(signer.toByteArray())
                    MessageDigest.isEqual(
                        P2pUpdateConstants.hexToBytes(expectedCertSha256Hex),
                        P2pUpdateConstants.hexToBytes(actual),
                    )
                }.getOrDefault(false)

            val reason =
                when {
                    isSplit -> "split_apk_install_ineligible_for_p2p_source"
                    sourceFile == null -> "source_apk_unavailable"
                    !signerMatches -> "installed_apk_not_permanently_signed"
                    !hasApkSigningBlockV2Plus(sourceFile) -> "installed_apk_missing_v2_signature"
                    else -> null
                }

            return LocalInstalledApkInfo(
                packageName = pkgName,
                versionCode = versionCode,
                versionName = versionName,
                sourceApkFile = sourceFile,
                isSplitInstall = isSplit,
                signerMatchesPermanentKey = signerMatches,
                sourceEligible = reason == null,
                ineligibilityReason = reason,
            )
        }

        @Suppress("DEPRECATION")
        private fun getArchivePackageInfoWithSigning(
            pm: PackageManager,
            apkPath: String,
        ): PackageInfo? =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkPath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                    )
                } else {
                    pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
                }
            }.getOrNull()

        @Suppress("DEPRECATION")
        private fun getInstalledPackageInfoWithSigning(
            pm: PackageManager,
            packageName: String,
        ): PackageInfo? =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                    )
                } else {
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
            }.getOrNull()

        /**
         * Pure JVM structural check for the APK Signature Scheme v2/v3 Signing Block (`"APK Sig Block 42"`)
         * immediately preceding the ZIP Central Directory.
         */
        fun hasApkSigningBlockV2Plus(apkFile: File): Boolean =
            runCatching {
                RandomAccessFile(apkFile, "r").use { raf ->
                    val fileSize = raf.length()
                    if (fileSize < ZIP_EOCD_MIN_SIZE + 32) return@use false

                    val searchSize = minOf(fileSize, (ZIP_EOCD_MIN_SIZE + ZIP_MAX_COMMENT_SIZE).toLong()).toInt()
                    val tailOffset = fileSize - searchSize
                    val tail = ByteArray(searchSize)
                    raf.seek(tailOffset)
                    raf.readFully(tail)

                    val buf = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
                    var eocdPos = -1
                    for (i in (searchSize - ZIP_EOCD_MIN_SIZE) downTo 0) {
                        if (buf.getInt(i) == ZIP_EOCD_SIG) {
                            val commentLen = buf.getShort(i + 20).toInt() and 0xFFFF
                            if (i + ZIP_EOCD_MIN_SIZE + commentLen == searchSize) {
                                eocdPos = i
                                break
                            }
                        }
                    }
                    if (eocdPos < 0) return@use false

                    val cdOffset = buf.getInt(eocdPos + 16).toLong() and 0xFFFFFFFFL
                    if (cdOffset < 32L || cdOffset > tailOffset + eocdPos) return@use false

                    // Read the 24-byte footer of the APK Signing Block right before Central Directory:
                    // [8-byte size of block][16-byte magic "APK Sig Block 42"]
                    val footer = ByteArray(24)
                    raf.seek(cdOffset - 24L)
                    raf.readFully(footer)
                    val magic = footer.copyOfRange(8, 24)
                    if (!magic.contentEquals(APK_SIG_BLOCK_MAGIC)) return@use false

                    val footerSize = ByteBuffer.wrap(footer, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long
                    if (footerSize < 24L || footerSize > cdOffset - 8L) return@use false

                    val blockStart = cdOffset - footerSize - 8L
                    if (blockStart < 0L) return@use false
                    val headerSizeBytes = ByteArray(8)
                    raf.seek(blockStart)
                    raf.readFully(headerSizeBytes)
                    val headerSize = ByteBuffer.wrap(headerSizeBytes).order(ByteOrder.LITTLE_ENDIAN).long
                    headerSize == footerSize
                }
            }.getOrDefault(false)
    }
}
