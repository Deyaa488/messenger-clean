package app.getknit.knit.update

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import app.getknit.knit.MainActivity
import app.getknit.knit.R
import app.getknit.knit.notifications.NotificationChannels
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
 * Production Android notifier implementing the strict two-notification flow:
 * 1. [NOTIF_ID_DISCOVERED]: "An update was found nearby — downloading in the background" (AR/EN)
 * 2. [NOTIF_ID_READY]: "Update ready — tap to install" (AR/EN) — opens standard Android installer.
 */
class AndroidP2pUpdateNotifier(
    private val context: Context,
) : P2pUpdateNotifier {
    override fun notifyUpdateDiscovered(
        versionName: String,
        autoDownloadEnabled: Boolean,
    ) {
        if (!canPostNotifications()) return
        NotificationChannels.ensure(context)
        val title = context.getString(R.string.p2p_update_notif_title)
        val body =
            if (autoDownloadEnabled) {
                context.getString(R.string.p2p_update_discovered_downloading)
            } else {
                context.getString(R.string.p2p_update_discovered_manual, versionName)
            }
        val openAppIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val pi =
            PendingIntent.getActivity(
                context,
                NOTIF_ID_DISCOVERED,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notif =
            NotificationCompat
                .Builder(context, NotificationChannels.UPDATES)
                .setSmallIcon(R.drawable.ic_stat_mesh)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_DISCOVERED, notif) }
    }

    override fun notifyUpdateReady(
        versionName: String,
        stagedApkFile: File,
    ) {
        if (!canPostNotifications()) return
        if (!stagedApkFile.exists() || !stagedApkFile.isFile) return
        NotificationChannels.ensure(context)
        // Clear the discovery notification so only the verified Ready-to-Install notification remains.
        cancelDiscovery()

        val title = context.getString(R.string.p2p_update_notif_title)
        val body = context.getString(R.string.p2p_update_ready_install)
        val installIntent = P2pUpdateInstaller.buildInstallOrPermissionIntent(context, stagedApkFile) ?: return
        val pi =
            PendingIntent.getActivity(
                context,
                NOTIF_ID_READY,
                installIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notif =
            NotificationCompat
                .Builder(context, NotificationChannels.UPDATES)
                .setSmallIcon(R.drawable.ic_stat_mesh)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_READY, notif) }
    }

    override fun cancelDiscovery() {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIF_ID_DISCOVERED) }
    }

    private fun canPostNotifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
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
