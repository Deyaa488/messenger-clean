package app.getknit.knit.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppLocaleCoverageTest {
    private fun findRepoFile(relativePath: String): File? =
        listOf(File(relativePath), File("app/$relativePath")).firstOrNull { it.exists() }

    private fun parseTagKeys(
        file: File,
        tagName: String,
    ): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tagName)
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

        val dialogs = findRepoFile("src/main/java/app/getknit/knit/ui/settings/AppSettingsDialogs.kt")!!.readText(Charsets.UTF_8)
        assertTrue(
            "Native Settings UI must include Arabic/English AppLanguageDialog",
            dialogs.contains("fun AppLanguageDialog") &&
                dialogs.contains("AppLocaleManager.LANG_AR") &&
                dialogs.contains("AppLocaleManager.LANG_EN"),
        )
        val html = findRepoFile("src/main/assets/web/index.html")!!.readText(Charsets.UTF_8)
        assertTrue(
            "WebView must support live language sync from native Settings",
            html.contains("window._applyWebLanguage") &&
                html.contains("onNativeSettingsChanged"),
        )
    }

    @Test
    fun arabicResources_cover100PercentOfAllTranslatableStringsAndPlurals() {
        val enFile = findRepoFile("src/main/res/values/strings.xml")!!
        val arFile = findRepoFile("src/main/res/values-ar/strings.xml")!!

        val enStrings = parseTagKeys(enFile, "string")
        val arStrings = parseTagKeys(arFile, "string")
        val missingStrings = enStrings - arStrings
        assertTrue(
            "Missing ${missingStrings.size} Arabic <string> translations (sample: ${missingStrings.take(10)})",
            missingStrings.isEmpty(),
        )

        val enPlurals = parseTagKeys(enFile, "plurals")
        val arPlurals = parseTagKeys(arFile, "plurals")
        val missingPlurals = enPlurals - arPlurals
        assertTrue(
            "Missing ${missingPlurals.size} Arabic <plurals> translations (sample: ${missingPlurals.take(10)})",
            missingPlurals.isEmpty(),
        )
    }
}
