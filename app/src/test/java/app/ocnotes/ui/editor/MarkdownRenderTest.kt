package app.ocnotes.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRenderTest {

    @Test
    fun `heading drops the hashes and keeps the level`() {
        val r = renderMarkdown("# Title")
        assertEquals("Title", r.text)
        assertEquals(listOf(MdSpan(0, 5, MdStyle.Heading(1))), r.spans)
        assertEquals("Two", renderMarkdown("## Two").text)
    }

    @Test
    fun `hash without space is not a heading`() {
        assertEquals("#notaheading", renderMarkdown("#notaheading").text)
    }

    @Test
    fun `inline constructs drop their markers`() {
        assertEquals("a b c", renderMarkdown("a **b** c").text)
        assertEquals("bold", renderMarkdown("__bold__").text)
        assertEquals("i", renderMarkdown("*i*").text)
        assertEquals("italic", renderMarkdown("_italic_").text)
        assertEquals("x", renderMarkdown("***x***").text)
        assertEquals("s", renderMarkdown("~~s~~").text)
        assertEquals("code", renderMarkdown("`code`").text)
    }

    @Test
    fun `inline spans point at the visible text`() {
        assertEquals(listOf(MdSpan(2, 3, MdStyle.Bold)), renderMarkdown("a **b** c").spans)
        assertEquals(listOf(MdSpan(0, 4, MdStyle.Code)), renderMarkdown("`code`").spans)
        assertEquals(listOf(MdSpan(0, 1, MdStyle.Strike)), renderMarkdown("~~s~~").spans)
    }

    @Test
    fun `markdown links keep the text and remember the target`() {
        val r = renderMarkdown("see [t](https://e.com/a) now")
        assertEquals("see t now", r.text)
        assertEquals(listOf(MdLink(4, 5, "https://e.com/a")), r.links)
        assertEquals(listOf(MdSpan(4, 5, MdStyle.Link)), r.spans)
    }

    @Test
    fun `heading also styles inline content`() {
        val r = renderMarkdown("## **Hola** mundo")
        assertEquals("Hola mundo", r.text)
        assertTrue(r.spans.contains(MdSpan(0, 10, MdStyle.Heading(2))))
        assertTrue(r.spans.contains(MdSpan(0, 4, MdStyle.Bold)))
    }

    @Test
    fun `bullets become a bullet character and keep the indent`() {
        assertEquals("• item", renderMarkdown("- item").text)
        assertEquals("• item", renderMarkdown("* item").text)
        assertEquals("  • nested", renderMarkdown("  - nested").text)
    }

    @Test
    fun `a numbered item is left alone`() {
        assertEquals("1. item", renderMarkdown("1. item").text)
    }

    @Test
    fun `quotes drop the bracket and are flagged`() {
        val r = renderMarkdown("> quoted")
        assertEquals("quoted", r.text)
        assertTrue(r.quote)
        assertFalse(renderMarkdown("not a quote").quote)
    }

    @Test
    fun `horizontal rules are flagged and render no text`() {
        listOf("---", "***", "___", "  ----  ").forEach { line ->
            val r = renderMarkdown(line)
            assertTrue("$line should be a rule", r.rule)
            assertEquals("", r.text)
        }
    }

    @Test
    fun `code content is not parsed again`() {
        val r = renderMarkdown("`**not bold**`")
        assertEquals("**not bold**", r.text)
        assertEquals(listOf(MdSpan(0, 12, MdStyle.Code)), r.spans)
        assertTrue(r.links.isEmpty())
    }
}
