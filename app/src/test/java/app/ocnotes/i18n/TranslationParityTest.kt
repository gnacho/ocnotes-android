package app.ocnotes.i18n

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

// Every translation must define exactly the translatable keys of the default English
// resources, with the same format arguments, so no screen falls back to English halfway.
class TranslationParityTest {

    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }

    private data class Entry(val type: String, val name: String)

    private fun entries(dir: String): Map<Entry, List<String>> {
        val file = File(res, "$dir/strings.xml")
        assertTrue("missing ${file.path}", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = doc.documentElement
        val out = linkedMapOf<Entry, List<String>>()
        for (i in 0 until root.childNodes.length) {
            val node = root.childNodes.item(i) as? Element ?: continue
            if (node.getAttribute("translatable") == "false") continue
            out[Entry(node.tagName, node.getAttribute("name"))] = formatArgs(node.textContent)
        }
        return out
    }

    private fun formatArgs(text: String): List<String> =
        Regex("%(\\d+\\$)?[sd]").findAll(text).map { it.value }.distinct().sorted().toList()

    @Test
    fun `spanish defines exactly the english keys`() {
        val en = entries("values")
        val es = entries("values-es")
        assertEquals(
            "keys differ between values and values-es",
            en.keys.map { "${it.type}:${it.name}" }.sorted(),
            es.keys.map { "${it.type}:${it.name}" }.sorted(),
        )
    }

    @Test
    fun `spanish uses the same format arguments`() {
        val en = entries("values")
        val es = entries("values-es")
        en.forEach { (key, args) ->
            if (key.type == "string") assertEquals("format args of ${key.name}", args, es[key])
        }
    }
}
