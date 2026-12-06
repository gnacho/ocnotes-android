package app.ocnotes.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

private val IMG_SRC = Regex("<img[^>]*\\bsrc\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
private val HREF_SRC = Regex("<a[^>]*\\bhref\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
private val HTML_TAG = Regex("<[^>]*>")

// Read-only note view: the markdown is rendered (syntax removed, styles kept,
// links tappable), plus real images for raw HTML <img> (e.g. a YouTube
// thumbnail) and clickable <a href> links. Raw HTML tags are stripped from text
// lines, and an <a href> on its own line wraps the following <img> (the common
// multi-line YouTube embed).
@Composable
fun MarkdownContentView(
    content: String,
    style: MarkdownStyle,
    textStyle: TextStyle,
    searchQuery: String,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        var pendingHref: String? = null
        content.split("\n").forEach { line ->
            val src = IMG_SRC.find(line)?.groupValues?.get(1)
            if (src != null) {
                val href = HREF_SRC.find(line)?.groupValues?.get(1) ?: pendingHref
                val videoId = youTubeId(src) ?: href?.let { youTubeId(it) }
                if (videoId != null) {
                    YouTubeCard(
                        id = videoId,
                        onOpenExternal = { onOpenLink(href ?: youTubeThumbnailUrl(videoId)) },
                    )
                } else {
                    AsyncImage(
                        model = src,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(vertical = 6.dp)
                            .width(240.dp)
                            .height(180.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(if (href != null) Modifier.clickable { onOpenLink(href) } else Modifier),
                    )
                }
                pendingHref = null
            } else {
                HREF_SRC.find(line)?.groupValues?.get(1)?.let { pendingHref = it }
                val text = line.replace(HTML_TAG, "").trim()
                if (text.isEmpty()) return@forEach
                val rendered = renderMarkdown(text)
                if (rendered.rule) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    return@forEach
                }
                if (rendered.text.isBlank()) return@forEach
                if (rendered.quote) {
                    Text(
                        text = renderedMarkdownString(rendered, style, searchQuery),
                        style = textStyle.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                    )
                } else {
                    Text(
                        text = renderedMarkdownString(rendered, style, searchQuery),
                        style = textStyle,
                    )
                }
            }
        }
    }
}
