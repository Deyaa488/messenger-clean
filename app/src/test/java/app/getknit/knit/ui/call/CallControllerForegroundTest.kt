package app.getknit.knit.ui.call

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CallControllerForegroundTest {
    private fun readRepoFile(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("Expected file to exist: $relativePath", file != null)
        return file!!.readText(Charsets.UTF_8)
    }

    @Test
    fun incomingCallInForeground_launchesCallActivityBeforePostingSystemNotification_andUsesLiveActivityTracker() {
        val src = readRepoFile("src/main/java/app/getknit/knit/ui/call/CallController.kt")

        // 1. Must track live foreground Activity (not rely solely on ActivityManager.IMPORTANCE_FOREGROUND,
        //    which can fail or trigger BAL blocks when launching from ApplicationContext).
        assertTrue(
            "CallController must use live foreground Activity tracking (AppForegroundTracker / foregroundActivity)",
            src.contains("AppForegroundTracker") || src.contains("foregroundActivity"),
        )

        // 2. Inside CallPhase.Alerting, launching CallActivity in foreground MUST occur BEFORE ring(state)
        //    so the system CallStyle heads-up notification never races ahead of our CallActivity.
        val alertingBlock = src.substringAfter("state.phase == CallPhase.Alerting").substringBefore("state.outgoing")
        val openIdx = alertingBlock.indexOf("openCallScreen")
        val ringIdx = alertingBlock.indexOf("ring(state)")
        assertTrue(
            "CallController must launch CallActivity (openCallScreen) BEFORE posting ring(state) notification (openIdx=$openIdx, ringIdx=$ringIdx)",
            openIdx >= 0 && ringIdx >= 0 && openIdx < ringIdx,
        )
    }
}
