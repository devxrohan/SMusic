package com.devxrohan.smusic.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.compose.AsyncImage
import dev.jeziellago.compose.markdowntext.MarkdownText
import org.jsoup.Jsoup

private val showcasePattern = Regex("""(?im)^[ \t]*(?:!\[([^\]]*)]\((https://[^\s)]+)\)|<img\b[^>]+>)[ \t]*$""")

/** Render the original GitHub body consistently on every update surface. */
@Composable
internal fun ReleaseNotes(markdown: String, modifier: Modifier = Modifier) {
    val rendered = remember(markdown) { com.devxrohan.smusic.update.releaseNotesMarkup(markdown) }
    val matches = remember(rendered) { showcasePattern.findAll(rendered).toList() }
    var preview by remember(markdown) { mutableStateOf<Pair<String, String>?>(null) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var offset = 0
        for (match in matches) {
            ReleaseNotesMarkdown(rendered.substring(offset, match.range.first))
            val image = match.groups[2]?.value?.let { it to match.groupValues[1] }
                ?: Jsoup.parseBodyFragment(match.value).selectFirst("img")?.let { it.attr("src") to it.attr("alt") }
            if (image != null && image.first.startsWith("https://")) {
                AsyncImage(
                    model = image.first,
                    contentDescription = image.second.ifBlank { "Release showcase" },
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                        .clip(MaterialTheme.shapes.medium).clickable { preview = image },
                    contentScale = ContentScale.Fit,
                )
            } else {
                ReleaseNotesMarkdown(match.value)
            }
            offset = match.range.last + 1
        }
        ReleaseNotesMarkdown(rendered.substring(offset))
    }
    preview?.let { (url, label) ->
        AlertDialog(
            onDismissRequest = { preview = null },
            text = { AsyncImage(url, label.ifBlank { "Release showcase" }, Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { preview = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ReleaseNotesMarkdown(markdown: String) {
    if (markdown.isBlank()) return
    MarkdownText(
        markdown = markdown.trim(),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        imageLoader = LocalContext.current.imageLoader,
        isTextSelectable = false,
    )
}
