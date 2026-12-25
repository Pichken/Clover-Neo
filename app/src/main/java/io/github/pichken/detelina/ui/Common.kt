package io.github.pichken.detelina.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale

fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

fun Context.openUrl(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

/** Opens a link in the browser, also if this app can open it itself. */
fun Context.openInBrowser(url: String) {
    val browser = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
    browser.data = Uri.parse(url)
    open(browser)
}

fun Context.openVideo(url: String) = open(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*"))

fun Context.shareText(text: String) =
    open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        toast("Nema aplikacije koja ovo otvara")
    }
}

fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Detelina", text))
    toast("Kopirano")
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)
    else -> "${bytes / 1024} KB"
}

fun formatAge(seconds: Long): String {
    val age = System.currentTimeMillis() / 1000 - seconds
    return when {
        age < 60 -> "sad"
        age < 3600 -> "${age / 60} min"
        age < 86400 -> "${age / 3600} h"
        else -> "${age / 86400} d"
    }
}

/** Separates rows that lie against each other. */
fun Modifier.bottomLine(color: Color) = drawWithContent {
    drawContent()
    val y = size.height - 0.5.dp.toPx()
    drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
}

/** The background is drawn behind all screens, so the bars are transparent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun clearBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
)

@Composable
fun Message(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        if (action != null) Button(onClick = onAction) { Text(action) }
    }
}

/** The status bar, also while the viewer hides it. Otherwise the list below the viewer would jump. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun topInsets(): WindowInsets =
    WindowInsets.systemBarsIgnoringVisibility.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
