package io.github.pichken.detelina.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import io.github.pichken.detelina.core.Link
import io.github.pichken.detelina.core.Post

/** The text of a post. Tapping a spoiler shows all spoilers of the post. */
@Composable
fun postText(post: Post, onLink: (Link) -> Unit): AnnotatedString {
    val colors = MaterialTheme.colorScheme
    val extra = LocalExtraColors.current
    val currentOnLink by rememberUpdatedState(onLink)
    var spoilers by rememberSaveable(post.no) { mutableStateOf(false) }

    return remember(post.html, colors, extra, spoilers) {
        buildAnnotatedString {
            for (span in post.body) {
                val link = span.link
                val hidden = span.spoiler && !spoilers
                val style = SpanStyle(
                    color = when {
                        hidden -> colors.onSurfaceVariant
                        link is Link.Quote -> extra.quote
                        link != null -> colors.primary
                        span.dead -> colors.outline
                        span.greentext -> extra.greentext
                        else -> Color.Unspecified
                    },
                    background = when {
                        hidden -> colors.onSurfaceVariant
                        span.code || span.spoiler -> colors.surfaceContainerHighest
                        else -> Color.Unspecified
                    },
                    fontFamily = if (span.code) FontFamily.Monospace else null,
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = when {
                        span.dead -> TextDecoration.LineThrough
                        link != null && !hidden -> TextDecoration.Underline
                        else -> null
                    },
                )
                when {
                    hidden -> withLink(LinkAnnotation.Clickable("spoiler", null) { spoilers = true }) {
                        withStyle(style) { append(span.text) }
                    }
                    link != null -> withLink(LinkAnnotation.Clickable("link", null) { currentOnLink(link) }) {
                        withStyle(style) { append(span.text) }
                    }
                    else -> withStyle(style) { append(span.text) }
                }
            }
        }
    }
}
