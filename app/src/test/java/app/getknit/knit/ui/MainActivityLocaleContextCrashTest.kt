package app.getknit.knit.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistryOwner
import app.getknit.knit.ui.theme.AppLocaleManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Reproduces the clean-install cold-start crash introduced in 53e8614:
 *
 * When MainActivity replaced LocalContext with `AppLocaleManager.wrapContext(this@MainActivity, appLang)`,
 * `createConfigurationContext(config)` returned a detached Android ContextImpl (NOT a ContextWrapper
 * around MainActivity). On first launch, OnboardingPermissions / CustomMessengerScreen called
 * `rememberLauncherForActivityResult` and `BackHandler`, which unwrap `LocalContext.current` via
 * `while (ctx is ContextWrapper) ctx = ctx.baseContext` to locate ActivityResultRegistryOwner and
 * OnBackPressedDispatcherOwner — finding `null` and crashing immediately with:
 * `IllegalStateException: No ActivityResultRegistryOwner was provided via LocalActivityResultRegistryOwner`.
 */
class MainActivityLocaleContextCrashTest {
    private inline fun <reified T> findOwnerLikeAndroidX(context: Context): T? {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is T) return ctx
            ctx = ctx.baseContext
        }
        return ctx as? T
    }

    private fun findRepoFile(relativePath: String): File =
        listOf(File(relativePath), File("app/$relativePath")).first { it.exists() }

    @Test
    fun wrapContextOnComponentActivity_mustPreserveActivityOwnersForComposeLaunchersAndBackHandler() {
        val baseResources = mockk<Resources>(relaxed = true)
        val baseConfig = Configuration()
        every { baseResources.configuration } returns baseConfig

        val localizedResources = mockk<Resources>(relaxed = true)
        val detachedConfigContext = mockk<Context>(relaxed = true)
        every { detachedConfigContext.resources } returns localizedResources

        val mockActivity = mockk<ComponentActivity>(relaxed = true)
        every { mockActivity.resources } returns baseResources
        every { mockActivity.createConfigurationContext(any()) } returns detachedConfigContext

        val wrapped = AppLocaleManager.wrapContext(mockActivity, AppLocaleManager.LANG_AR)

        // Exact check AndroidX performs inside LocalActivityResultRegistryOwner / LocalOnBackPressedDispatcherOwner / LocalActivity:
        val resultOwner = findOwnerLikeAndroidX<ActivityResultRegistryOwner>(wrapped)
        val backOwner = findOwnerLikeAndroidX<OnBackPressedDispatcherOwner>(wrapped)
        val activity = findOwnerLikeAndroidX<Activity>(wrapped)

        assertSame(
            "Wrapped Activity context lost ActivityResultRegistryOwner — causes immediate IllegalStateException in rememberLauncherForActivityResult on clean install!",
            mockActivity,
            resultOwner,
        )
        assertSame(
            "Wrapped Activity context lost OnBackPressedDispatcherOwner — causes immediate IllegalStateException in BackHandler!",
            mockActivity,
            backOwner,
        )
        assertSame(
            "Wrapped Activity context lost Activity identity — breaks LocalActivity, FLAG_SECURE, and CustomWebViewCache!",
            mockActivity,
            activity,
        )
        assertSame(
            "Wrapped Activity context must still serve localized Resources for instant AR/EN switching",
            localizedResources,
            wrapped.resources,
        )
    }

    @Test
    fun mainActivity_mustExplicitlyProvideActivityOwnersWhenOverridingLocalContext() {
        val mainActivity = findRepoFile("src/main/java/app/getknit/knit/MainActivity.kt").readText(Charsets.UTF_8)
        if (mainActivity.contains("LocalContext provides")) {
            assertTrue(
                "MainActivity overrides LocalContext without explicitly providing LocalActivityResultRegistryOwner",
                mainActivity.contains("LocalActivityResultRegistryOwner provides"),
            )
            assertTrue(
                "MainActivity overrides LocalContext without explicitly providing LocalOnBackPressedDispatcherOwner",
                mainActivity.contains("LocalOnBackPressedDispatcherOwner provides"),
            )
            assertTrue(
                "MainActivity overrides LocalContext without explicitly providing LocalConfiguration",
                mainActivity.contains("LocalConfiguration provides"),
            )
        }
    }
}
