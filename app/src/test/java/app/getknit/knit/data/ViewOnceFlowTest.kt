package app.getknit.knit.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ViewOnceFlowTest {
    private fun readRepoFile(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("Expected file to exist: $relativePath", file != null)
        return file!!.readText(Charsets.UTF_8)
    }

    @Test
    fun webUi_checksViewOnceBeforeImageData_soViewOnceNeverFallsBackToSaveAttachment() {
        val html = readRepoFile("src/main/assets/web/index.html")
        val imageBlock = html.substringAfter("if (m.type === 'image') {").substringBefore("} else if (m.type === 'file'")
        val viewOnceIdx = imageBlock.indexOf("if (m.viewOnce)")
        val dataIdx = imageBlock.indexOf("if (m.data)")
        assertTrue(
            "index.html must check `if (m.viewOnce)` BEFORE `if (m.data)` so View-Once bubbles never fall back to `data-save-attachment` (viewOnceIdx=$viewOnceIdx, dataIdx=$dataIdx)",
            viewOnceIdx >= 0 && dataIdx >= 0 && viewOnceIdx < dataIdx,
        )
    }

    @Test
    fun knitBridge_doesNotMarkUnreceivedViewOnceImageAsConsumedBeforeDownload() {
        val bridge = readRepoFile("src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt")
        assertFalse(
            "KnitBridge must not treat `!hasBlob` as already viewed before the blob finishes downloading",
            bridge.contains("viewOnceManager.isConsumed(id) || !hasBlob"),
        )
    }
}
