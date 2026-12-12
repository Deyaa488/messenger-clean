package app.getknit.knit.mesh

import app.getknit.knit.ui.shouldRestoreMeshOnAppOpen
import app.getknit.knit.ui.shouldStartMeshFromUi
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshStopRestartAuditTest {
    @Test
    fun stopPreventsImmediateOnResumeRestartWhileAppStaysOpen() {
        assertFalse(
            "ON_RESUME must respect meshEnabled=false when user taps Stop while app is open",
            shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = false, seedDemo = false),
        )
    }

    @Test
    fun reopeningAppRestoresMeshAfterNotificationStop() {
        assertTrue(
            "ON_START must restore mesh when user reopens app after tapping Stop",
            shouldRestoreMeshOnAppOpen(
                pastOnboarding = true,
                hasRadioPermissions = true,
                meshEnabled = false,
                seedDemo = false,
            ),
        )
    }

    @Test
    fun restoreOnAppOpenRespectsOnboardingPermissionsEnabledAndDemoGuards() {
        assertFalse(
            "Do not restore if already enabled",
            shouldRestoreMeshOnAppOpen(pastOnboarding = true, hasRadioPermissions = true, meshEnabled = true, seedDemo = false),
        )
        assertFalse(
            "Do not restore before onboarding completes",
            shouldRestoreMeshOnAppOpen(pastOnboarding = false, hasRadioPermissions = true, meshEnabled = false, seedDemo = false),
        )
        assertFalse(
            "Do not restore without radio permissions",
            shouldRestoreMeshOnAppOpen(pastOnboarding = true, hasRadioPermissions = false, meshEnabled = false, seedDemo = false),
        )
        assertFalse(
            "Do not restore in demo builds",
            shouldRestoreMeshOnAppOpen(pastOnboarding = true, hasRadioPermissions = true, meshEnabled = false, seedDemo = true),
        )
    }

    @Test
    fun repeatedStopAndReopenCyclesStayDeterministic() {
        var meshEnabled = true
        repeat(5) {
            // Running normally
            assertTrue(shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = meshEnabled, seedDemo = false))
            assertFalse(shouldRestoreMeshOnAppOpen(pastOnboarding = true, hasRadioPermissions = true, meshEnabled = meshEnabled, seedDemo = false))

            // User taps Stop on notification
            meshEnabled = false
            assertFalse(shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = meshEnabled, seedDemo = false))

            // User leaves and reopens app (ON_START)
            assertTrue(shouldRestoreMeshOnAppOpen(pastOnboarding = true, hasRadioPermissions = true, meshEnabled = meshEnabled, seedDemo = false))
            meshEnabled = true
            assertTrue(shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = meshEnabled, seedDemo = false))
        }
    }
}
