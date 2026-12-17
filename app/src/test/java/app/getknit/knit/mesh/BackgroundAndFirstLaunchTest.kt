package app.getknit.knit.mesh

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 13 unit tests covering:
 * - Part A: [TaskRemovalPolicy] gating for `MeshService.onTaskRemoved` and `onDestroy`
 *   (ensuring battery-exempt revive survives OEM task-swipe kills while explicit `ACTION_STOP`,
 *   paused states, and unexempted Android 12+ background starts remain safe and compliant).
 */
class BackgroundAndFirstLaunchTest {

    @Test
    fun taskRemovalPolicy_armsReviveOnlyWhenForegroundedRunningAndBatteryExempt() {
        assertTrue(
            TaskRemovalPolicy.shouldArmReviveOnTaskRemoved(
                explicitlyStopped = false,
                foregrounded = true,
                isPaused = false,
                isBatteryOptimizationExempt = true,
            ),
        )
    }

    @Test
    fun taskRemovalPolicy_neverArmsReviveWithoutBatteryExemption() {
        assertFalse(
            TaskRemovalPolicy.shouldArmReviveOnTaskRemoved(
                explicitlyStopped = false,
                foregrounded = true,
                isPaused = false,
                isBatteryOptimizationExempt = false,
            ),
        )
    }

    @Test
    fun taskRemovalPolicy_neverArmsReviveAfterExplicitStopOrWhilePausedOrUnforegrounded() {
        assertFalse(
            TaskRemovalPolicy.shouldArmReviveOnTaskRemoved(
                explicitlyStopped = true,
                foregrounded = true,
                isPaused = false,
                isBatteryOptimizationExempt = true,
            ),
        )
        assertFalse(
            TaskRemovalPolicy.shouldArmReviveOnTaskRemoved(
                explicitlyStopped = false,
                foregrounded = true,
                isPaused = true,
                isBatteryOptimizationExempt = true,
            ),
        )
        assertFalse(
            TaskRemovalPolicy.shouldArmReviveOnTaskRemoved(
                explicitlyStopped = false,
                foregrounded = false,
                isPaused = false,
                isBatteryOptimizationExempt = true,
            ),
        )
    }

    @Test
    fun taskRemovalPolicy_preservesReviveInOnDestroyOnlyWhenNotExplicitlyStopped() {
        assertTrue(
            TaskRemovalPolicy.shouldPreserveReviveInOnDestroy(
                explicitlyStopped = false,
                preserveReviveOnDestroy = true,
            ),
        )
        assertFalse(
            TaskRemovalPolicy.shouldPreserveReviveInOnDestroy(
                explicitlyStopped = true,
                preserveReviveOnDestroy = true,
            ),
        )
        assertFalse(
            TaskRemovalPolicy.shouldPreserveReviveInOnDestroy(
                explicitlyStopped = false,
                preserveReviveOnDestroy = false,
            ),
        )
    }
}
