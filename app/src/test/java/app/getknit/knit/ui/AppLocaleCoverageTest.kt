package app.getknit.knit.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppLocaleCoverageTest {
    private fun findRepoFile(relativePath: String): File? =
        listOf(File(relativePath), File("app/$relativePath")).firstOrNull { it.exists() }

    private fun parseStringKeys(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = mutableSetOf<String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as org.w3c.dom.Element
            if (el.getAttribute("translatable") != "false") {
                keys.add(el.getAttribute("name"))
            }
        }
        return keys
    }

    @Test
    fun appHasManualLocaleManager_andWebSettingsLanguageSwitcher() {
        val localeMgr = findRepoFile("src/main/java/app/getknit/knit/ui/theme/AppLocaleManager.kt")
        assertTrue("AppLocaleManager.kt must exist to support manual AR/EN locale override", localeMgr != null)

        val html = findRepoFile("src/main/assets/web/index.html")!!.readText(Charsets.UTF_8)
        assertTrue(
            "Settings UI must include manual Arabic/English language switcher",
            html.contains("setAppLanguage") && html.contains("languagePageModal") && html.contains("langOptionAr") && html.contains("langOptionEn"),
        )
    }

    @Test
    fun arabicResources_coverAllInternetRelaysAndDiagnosticsKeys() {
        val enFile = findRepoFile("src/main/res/values/strings.xml")!!
        val arFile = findRepoFile("src/main/res/values-ar/strings.xml")!!
        val enKeys = parseStringKeys(enFile)
        val arKeys = parseStringKeys(arFile)

        val requiredPrefixes = listOf("relays_", "diagnostics_", "lora_", "your_mesh_", "backup_", "settings_")
        val missing =
            enKeys.filter { key ->
                requiredPrefixes.any { key.startsWith(it) } && !arKeys.contains(key)
            }
        assertTrue(
            "Missing ${missing.size} Arabic translations in native settings screens (sample: ${missing.take(10)})",
            missing.isEmpty(),
        )
    }
}
