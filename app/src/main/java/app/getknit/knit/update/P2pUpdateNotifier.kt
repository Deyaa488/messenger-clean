package app.getknit.knit.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import java.io.File

/**
 * Abstraction for the two-stage P2P update notifications so engine behavior is JVM unit-testable.
 */
interface P2pUpdateNotifier {
    /**
     * Notification #1 (Discovery): fires BEFORE any chunk transfer begins once a newer peer
     * version is validated. Distinct notification ID from Ready-to-Install.
     */
    fun notifyUpdateDiscovered(
        versionName: String,
        autoDownloadEnabled: Boolean,
    )

    /**
     * Notification #2 (Ready to Install): fires ONLY after every chunk is verified and the
     * assembled APK passes real cryptographic signature verification.
     */
    fun notifyUpdateReady(
        versionName: String,
        stagedApkFile: File,
    )

    fun cancelDiscovery()
}

/**
 * Production Android notifier: update notifications are delivered strictly inside the app's
 * in-app SystemNotifications center (via P2pUpdateState -> KnitBridge -> index.html) rather than
 * posting external Android status-bar notifications.
 */
class AndroidP2pUpdateNotifier(
    private val context: Context,
) : P2pUpdateNotifier {
    override fun notifyUpdateDiscovered(
        versionName: String,
        autoDownloadEnabled: Boolean,
    ) {
        // Delivered strictly inside the app via P2pUpdateState -> SystemNotifications.
    }

    override fun notifyUpdateReady(
        versionName: String,
        stagedApkFile: File,
    ) {
        // Delivered strictly inside the app via P2pUpdateState -> SystemNotifications.
        cancelDiscovery()
    }

    override fun cancelDiscovery() {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIF_ID_DISCOVERED) }
    }

    companion object {
        const val NOTIF_ID_DISCOVERED = 9101
        const val NOTIF_ID_READY = 9102
    }
}

/**
 * Handles Android's standard package installation confirmation handoff (never silent install).
 * Uses the existing `FileProvider` (`cacheDir/apk/`) and checks `canRequestPackageInstalls()`.
 */
object P2pUpdateInstaller {
    private const val APK_MIME = "application/vnd.android.package-archive"

    /** Returns the staging File under `cacheDir/apk/` already exposed by `res/xml/file_paths.xml`. */
    fun stagingFileFor(
        context: Context,
        versionName: String,
    ): File {
        val safeVer = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "latest" }
        val dir = File(context.cacheDir, "apk").apply { mkdirs() }
        return File(dir, "Wavon-update-$safeVer.apk")
    }

    fun canRequestInstalls(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    /**
     * Builds the system installer [Intent] if `REQUEST_INSTALL_PACKAGES` is granted, or the
     * Android "Install unknown apps" permission settings [Intent] for Knit if the user must
     * enable permission first.
     */
    fun buildInstallOrPermissionIntent(
        context: Context,
        verifiedApkFile: File,
    ): Intent? {
        if (!verifiedApkFile.exists() || !verifiedApkFile.isFile) return null
        if (!canRequestInstalls(context)) {
            return Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val uri =
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", verifiedApkFile)
            }.getOrNull() ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** Launches the standard Android installer prompt (or unknown-sources permission screen). */
    fun launchInstaller(
        context: Context,
        verifiedApkFile: File,
    ): Boolean {
        val intent = buildInstallOrPermissionIntent(context, verifiedApkFile) ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
