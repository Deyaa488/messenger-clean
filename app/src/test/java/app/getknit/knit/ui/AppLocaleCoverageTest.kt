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

        val html = findRepoFile("src/main/assets/web/index.html")!!.readText(Charsets.UTF_8)
        assertTrue(
            "Settings UI must include full-screen Arabic/English language switcher",
            html.contains("setAppLanguage") &&
                html.contains("languagePageModal") &&
                html.contains("langOptionAr") &&
                html.contains("langOptionEn"),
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
