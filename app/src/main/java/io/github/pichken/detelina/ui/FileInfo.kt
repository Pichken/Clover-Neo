@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.pichken.detelina.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.pichken.detelina.core.Post
import java.text.DateFormat
import java.util.Date

/** Everything that is known about a file. Tapping a line copies it. */
@Composable
fun FileInfo(post: Post, webUrl: String, onDismiss: () -> Unit) {
    val media = post.media ?: return
    val context = LocalContext.current
    val kind = if (media.isVideo) "video" else if (media.isGif) "animacija" else "slika"
    val lines = listOf(
        "Ime" to media.name,
        "Tip" to "${media.ext.drop(1).uppercase()} $kind",
        "Veličina" to formatBytes(media.bytes),
        "Dimenzije" to "${media.width} × ${media.height}",
        "Postavljeno" to DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(post.time * 1000)),
        "Autor" to (post.name + post.trip).ifEmpty { "Anonymous" },
        "Post" to "/${post.board}/ ${post.no}",
        "Na serveru" to media.url.substringAfterLast('/'),
    )

    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                "O fajlu", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
            )
            for ((label, value) in lines) {
                Row(
                    Modifier.fillMaxWidth().clickable { context.copy(value) }
                        .bottomLine(MaterialTheme.colorScheme.outlineVariant).padding(horizontal = 20.dp, vertical = 11.dp),
                ) {
                    Text(
                        label, Modifier.width(110.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                AssistChip({ context.shareText(media.url) }, { Text("Podeli") })
                AssistChip({ context.copy(media.url) }, { Text("Kopiraj link") })
                AssistChip({ context.openInBrowser(webUrl) }, { Text("Otvori u browseru") })
            }
        }
    }
}
