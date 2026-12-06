package app.ocnotes.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles

// Read-view renderer. Removes the markdown syntax and returns the visible text
// with the styles (and link targets) applied over that text. The editor keeps
// parseMarkdownSpans over the raw source, because there the offsets must match
// what the user typed and the markers have to stay visible.

data class MdLink(val start: Int, val end: Int, val url: String)

data class RenderedMarkdown(
    val text: String,
    val spans: List<MdSpan> = emptyList(),
    val links: List<MdLink> = emptyList(),
    val quote: Boolean = false,
    val rule: Boolean = false,
)

private const val HEADING_PREFIX = "#"
private val HEADING_LINE = Regex("^(#{1,6})\\s+(.*)$")
private val BULLET_LINE = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val QUOTE_LINE = Regex("^\\s*>\\s?(.*)$")
private val RULE_LINE = Regex("^\\s*([-*_])\\1{2,}\\s*$")

// Inline constructs in priority order. On a tie (same start), the earlier one
// wins, so *** is bold-italic before ** and *.
private enum class Inline(val regex: Regex, val style: MdStyle, val inner: Int, val url: Int = -1) {
    CODE(Regex("`([^`\\n]+)`"), MdStyle.Code, 1),
    LINK(Regex("\\[([^\\]\\n]+)]\\(([^)\\n]*)\\)"), MdStyle.Link, 1, 2),
    BOLD_ITALIC(Regex("\\*\\*\\*([^*\\n]+)\\*\\*\\*"), MdStyle.BoldItalic, 1),
    BOLD(Regex("(\\*\\*|__)(.+?)\\1"), MdStyle.Bold, 2),
    STRIKE(Regex("~~([^~\\n]+)~~"), MdStyle.Strike, 1),
    ITALIC(Regex("(\\*|_)([^*_\\n]+)\\1"), MdStyle.Italic, 2),
}

// Renders one line. The caller strips raw HTML before this, so offsets here are
// over the text that will be shown.
fun renderMarkdown(line: String): RenderedMarkdown {
    if (RULE_LINE.matches(line)) return RenderedMarkdown(text = "", rule = true)

    var body = line
    var headingLevel: Int? = null
    var quote = false
    var bulletIndent: String? = null

    QUOTE_LINE.find(body)?.let {
        quote = true
        body = it.groupValues[1]
    }
    BULLET_LINE.find(body)?.let {
        bulletIndent = it.groupValues[1]
        body = it.groupValues[2]
    }
    HEADING_LINE.find(body)?.let {
        headingLevel = it.groupValues[1].length
        body = it.groupValues[2]
    }

    val inline = renderInline(body)
    // A bullet keeps its indentation and gets a real bullet character.
    val prefix = bulletIndent?.let { it + "• " } ?: ""
    val shift = prefix.length
    val text = prefix + inline.text
    val spans = inline.spans.map { MdSpan(it.start + shift, it.end + shift, it.style) }
    val links = inline.links.map { MdLink(it.start + shift, it.end + shift, it.url) }

    if (headingLevel != null) {
        val all = listOf(MdSpan(0, text.length, MdStyle.Heading(headingLevel))) + spans
        return RenderedMarkdown(text = text, spans = all, links = links, quote = quote)
    }
    return RenderedMarkdown(text = text, spans = spans, links = links, quote = quote)
}

private class InlineResult(
    val text: String,
    val spans: List<MdSpan>,
    val links: List<MdLink>,
)

private fun renderInline(src: String): InlineResult {
    val out = StringBuilder(src.length)
    val spans = mutableListOf<MdSpan>()
    val links = mutableListOf<MdLink>()
    var i = 0
    while (i < src.length) {
        val best = findNext(src, i)
        if (best == null) {
            out.append(src, i, src.length)
            break
        }
        val (kind, match) = best
        out.append(src, i, match.range.first)
        val inner = match.groups[kind.inner]
        val start = out.length
        if (inner != null) out.append(inner.value)
        val end = out.length
        if (end > start) {
            spans += MdSpan(start, end, kind.style)
            if (kind.url > 0) {
                match.groups[kind.url]?.let { links += MdLink(start, end, it.value) }
            }
        }
        i = match.range.last + 1
    }
    return InlineResult(out.toString(), spans, links)
}

private fun findNext(src: String, from: Int): Pair<Inline, MatchResult>? {
    var best: Pair<Inline, MatchResult>? = null
    for (kind in Inline.entries) {
        val m = kind.regex.find(src, from) ?: continue
        if (best == null || m.range.first < best.second.range.first) best = kind to m
    }
    return best
}

// Builds the annotated string for the read view: the syntax is already gone, so
// only the spans and the link targets have to be applied over the visible text.
fun renderedMarkdownString(
    rendered: RenderedMarkdown,
    style: MarkdownStyle,
    highlightQuery: String = "",
): AnnotatedString {
    val builder = AnnotatedString.Builder(rendered.text)
    for (span in rendered.spans) {
        builder.addStyle(mdSpanStyle(span.style, style), span.start, span.end)
    }
    for (link in rendered.links) {
        builder.addLink(
            LinkAnnotation.Url(link.url, TextLinkStyles(mdSpanStyle(MdStyle.Link, style))),
            link.start,
            link.end,
        )
    }
    addHighlight(builder, rendered.text, style, highlightQuery)
    return builder.toAnnotatedString()
}
