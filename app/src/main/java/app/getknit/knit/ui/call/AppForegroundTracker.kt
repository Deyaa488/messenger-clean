package app.getknit.knit.ui.call

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

/**
 * Tracks the currently foreground (started/resumed) [Activity] for the process so incoming and
 * outgoing calls can launch [CallActivity] directly from a live Activity context instead of relying
 * solely on `ActivityManager.IMPORTANCE_FOREGROUND` + `ApplicationContext.startActivity` (which
 * Android 12–15 Background Activity Launch rules can silently block when a foreground service runs).
 */
internal object AppForegroundTracker : Application.ActivityLifecycleCallbacks {
    @Volatile
    private var currentRef: WeakReference<Activity>? = null

    @Volatile
    private var installed: Boolean = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        app.registerActivityLifecycleCallbacks(this)
    }

    fun resumedActivity(): Activity? {
        val activity = currentRef?.get() ?: return null
        return if (!activity.isFinishing && !activity.isDestroyed) activity else null
    }

    fun isAnyActivityForeground(): Boolean = resumedActivity() != null

    override fun onActivityResumed(activity: Activity) {
        currentRef = WeakReference(activity)
    }

    override fun onActivityStarted(activity: Activity) {
        if (currentRef?.get() == null) {
            currentRef = WeakReference(activity)
        }
    }

    override fun onActivityPaused(activity: Activity) {
        if (currentRef?.get() === activity) {
            currentRef = null
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (currentRef?.get() === activity) {
            currentRef = null
        }
    }

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit
}
