package de.streamschnitt.app.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 1.3: every UI text exists in all 11 languages with the same placeholders. */
class TranslationsTest {
    private val res = File("src/main/res")
    private val folders = listOf("values", "values-en", "values-zh", "values-hi", "values-es", "values-fr",
        "values-ar", "values-bn", "values-pt", "values-ru", "values-ur")
    private val placeholder = Regex("%(\\d+\\$)?[sd%]")

    private fun strings(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { i -> nodes.item(i).attributes.getNamedItem("name").nodeValue to nodes.item(i).textContent }
    }

    @Test fun elevenLanguagesComplete() {
        assertEquals(11, folders.size)
        assertEquals(AppLanguage.all.size, folders.size)
        val master = strings("values")
        assertTrue(master.size > 150)
        for (folder in folders) {
            val t = strings(folder)
            assertEquals("keys of $folder", master.keys, t.keys)
            for ((k, v) in master) {
                assertEquals("placeholders of $k in $folder", placeholder.findAll(v).map { it.value }.sorted().toList(),
                    placeholder.findAll(t.getValue(k)).map { it.value }.sorted().toList())
                assertTrue("empty $k in $folder", t.getValue(k).isNotBlank())
            }
        }
    }

    @Test fun languagesAreReallyTranslated() {
        val de = strings("values"); val en = strings("values-en")
        for (folder in folders.drop(2)) {
            val t = strings(folder)
            assertNotEquals(folder, en["tab_settings"], t["tab_settings"])
            assertNotEquals(folder, de["reset_text"], t["reset_text"])
        }
    }
}
