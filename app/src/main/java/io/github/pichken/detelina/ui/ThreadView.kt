@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.pichken.detelina.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Item
import io.github.pichken.detelina.core.Link
import io.github.pichken.detelina.core.ThreadRef
import io.github.pichken.detelina.core.firstUnread
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun ThreadView(model: MainModel, screen: ThreadScreen, active: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val watched by model.app.store.watched.flow.collectAsState()
    val watching = watched.any { it.board == screen.board && it.no == screen.no }
    val webUrl = model.app.api.site.webUrl(screen.board, screen.no)
    var menu by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Scroll once the post is loaded
    LaunchedEffect(screen.scrollTo, screen.items) {
        val index = screen.items.indexOfFirst { it.post.no == screen.scrollTo }
        if (index >= 0) {
            screen.list.scrollToItem(index)
            screen.scrollTo = null
        }
    }

    // Not for every pixel, only when the scrolling stops for a moment
    LaunchedEffect(screen) {
        snapshotFlow { screen.list.layoutInfo.visibleItemsInfo.lastOrNull()?.key as? Long }.collectLatest { no ->
            delay(700)
            if (no != null) screen.reached(no)
        }
    }

    // The start of the videos on the screen, so that they play at once after a tap
    LaunchedEffect(screen, active) {
        if (active) snapshotFlow { screen.list.layoutInfo.visibleItemsInfo.map { it.key } }.collectLatest { visible ->
            delay(400)
            if (model.app.metered) return@collectLatest
            for (post in screen.gallery) {
                val media = post.media ?: continue
                if (media.isVideo && post.no in visible) preloadVideo(model.app, media, 512L * 1024)
            }
        }
    }

    fun openLink(link: Link) {
        when (link) {
            is Link.Url -> context.openUrl(link.url)
            is Link.BoardLink -> model.openBoard(link.board)
            is Link.Quote -> {
                val here = link.threadNo == null || (link.threadNo == screen.no && (link.board ?: screen.board) == screen.board)
                when {
                    !here -> model.openThread(ThreadRef(link.board ?: screen.board, link.threadNo, link.no))
                    screen.items.any { it.post.no == link.no } -> screen.popups.add(listOf(link.no))
                    else -> context.toast("Post je obrisan ili filtriran")
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    colors = clearBarColors(), windowInsets = topInsets(),
                    navigationIcon = {
                        IconButton({ model.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Nazad") }
                    },
                    title = {
                        Column {
                            Text(
                                screen.posts.firstOrNull()?.title ?: "/${screen.board}/", maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                screen.error ?: "/${screen.board}/ · ${screen.posts.size} postova",
                                maxLines = 1, style = MaterialTheme.typography.labelSmall,
                                color = if (screen.error != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton({ model.openGallery(screen, null) }, enabled = screen.gallery.isNotEmpty()) {
                            Icon(painterResource(R.drawable.ic_grid), "Galerija")
                        }
                        IconButton({
                            // Android only shows the question if it was not answered before
                            if (Build.VERSION.SDK_INT >= 33 && !watching && model.app.store.notifications.value) {
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            screen.toggleWatched()
                        }) {
                            Icon(
                                painterResource(R.drawable.ic_bookmark), if (watching) "Prestani da pratiš" else "Prati",
                                tint = if (watching) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Još") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("Osveži") }, { menu = false; screen.load() })
                                DropdownMenuItem({ Text("Podeli link") }, { menu = false; context.shareText(webUrl) })
                                DropdownMenuItem({ Text("Otvori u browseru") }, { menu = false; context.openInBrowser(webUrl) })
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (screen.list.canScrollForward) {
                    SmallFloatingActionButton({
                        scope.launch { if (screen.items.isNotEmpty()) screen.list.scrollToItem(screen.items.lastIndex) }
                    }) { Icon(Icons.Default.KeyboardArrowDown, "Na dno") }
                }
            },
        ) { padding ->
            PullToRefreshBox(
                screen.loading && screen.posts.isEmpty(), { screen.load() },
                Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()
            ) {
                val error = screen.error
                if (error != null && screen.posts.isEmpty()) {
                    Message(error, action = "Probaj ponovo") { screen.load() }
                } else {
                    val numbers = remember(screen.items) { screen.items.map { it.post.no } }
                    val unread = firstUnread(numbers, screen.newAfter)
                    LazyColumn(
                        Modifier.fillMaxSize(), screen.list,
                        contentPadding = PaddingValues(bottom = 80.dp + padding.calculateBottomPadding()),
                    ) {
                        itemsIndexed(screen.items, key = { _, item -> item.post.no }) { index, item ->
                            Column {
                                if (index == unread) NewPostsLine(numbers.size - unread)
                                PostCard(model, screen, item, ::openLink)
                                // The first post stands apart from the replies
                                if (item.post.isOp) Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }

        screen.popups.lastOrNull()?.let { numbers ->
            BackHandler(enabled = active) { screen.popups.removeAt(screen.popups.lastIndex) }
            Popup(model, screen, numbers, ::openLink)
        }
    }
}

@Composable
private fun NewPostsLine(count: Int) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically
    ) {
        HorizontalDivider(Modifier.weight(1f), color = color)
        Text("Novi postovi: $count", color = color, style = MaterialTheme.typography.labelMedium)
        HorizontalDivider(Modifier.weight(1f), color = color)
    }
}

/** Shows quoted posts or replies on top of the thread. */
@Composable
private fun Popup(model: MainModel, screen: ThreadScreen, numbers: List<Long>, onLink: (Link) -> Unit) {
    val items = screen.items.filter { it.post.no in numbers }
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(remember { MutableInteractionSource() }, null) { screen.popups.removeAt(screen.popups.lastIndex) }
            .statusBarsPadding().navigationBarsPadding().padding(12.dp),
        Alignment.Center,
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.background) {
            Column {
                LazyColumn(
                    Modifier.heightIn(max = 560.dp).weight(1f, fill = false),
                ) {
                    items(items, key = { it.post.no }) { item -> PostCard(model, screen, item, onLink) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.End) {
                    if (items.size == 1) {
                        TextButton({ screen.popups.clear(); screen.scrollTo = items[0].post.no }) { Text("Idi na post") }
                    }
                    TextButton({ screen.popups.clear() }) { Text("Zatvori") }
                }
            }
        }
    }
}

@Composable
private fun PostCard(model: MainModel, screen: ThreadScreen, item: Item, onLink: (Link) -> Unit) {
    val post = item.post
    val colors = MaterialTheme.colorScheme
    val extra = LocalExtraColors.current
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var filtering by remember { mutableStateOf(false) }
    if (filtering) FilterFromPost(model, post) { filtering = false }

    if (item.hidden && post.no !in screen.revealed) {
        Text(
            "Filtrirano: ${item.verdict?.filter}",
            Modifier.fillMaxWidth().background(colors.surfaceContainerLow).clickable { screen.revealed += post.no }
                .bottomLine(colors.outlineVariant).padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = colors.outline
        )
        return
    }

    Column(
        Modifier.fillMaxWidth().background(if (post.isOp) colors.surfaceContainerHigh else colors.surfaceContainerLow)
            .then(if (item.highlighted) Modifier.border(2.dp, extra.highlight) else Modifier)
            .combinedClickable(onLongClick = { menu = true }, onClick = {})
            .bottomLine(colors.outlineVariant).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DropdownMenu(menu, { menu = false }) {
            if (!post.isOp) DropdownMenuItem({ Text("Sakrij ovakve") }, { menu = false; filtering = true })
            DropdownMenuItem({ Text("Kopiraj tekst") }, { menu = false; context.copy(post.plainText) })
            DropdownMenuItem(
                { Text("Kopiraj link") },
                { menu = false; context.copy(model.app.api.site.webUrl(post.board, post.threadNo, post.no)) }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                buildAnnotatedString {
                    if (post.subject.isNotEmpty()) {
                        withStyle(SpanStyle(colors.onSurface, fontWeight = FontWeight.Bold)) { append(post.subject + "\n") }
                    }
                    val name = post.name.takeIf { it.isNotEmpty() && it != "Anonymous" }
                    if (name != null || post.trip.isNotEmpty()) {
                        withStyle(SpanStyle(colors.secondary, fontWeight = FontWeight.Medium)) { append("${name.orEmpty()}${post.trip}  ") }
                    }
                    if (post.capcode.isNotEmpty()) withStyle(SpanStyle(extra.highlight)) { append("${post.capcode}  ") }
                    if (post.posterId.isNotEmpty()) append("ID ${post.posterId}  ")
                    if (post.country.isNotEmpty()) append("${post.country}  ")
                    append("${post.no}  ${formatAge(post.time)}")
                },
                Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant
            )
            if (item.repliedBy.isNotEmpty()) {
                Text(
                    "${item.repliedBy.size} odg.",
                    Modifier.clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainerHighest)
                        .clickable { screen.popups.add(item.repliedBy) }.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.primary
                )
            }
        }

        val text = postText(post, onLink)
        val media = post.media
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (media != null) {
                Box(
                    Modifier.then(screen.thumbs.track(post.no)).size(THUMBNAIL).clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceContainerHighest)
                        .clickable { model.openGallery(screen, post.no) }
                ) {
                    if (media.spoiler) {
                        Text(
                            "Spojler", Modifier.align(Alignment.Center), color = colors.outline,
                            style = MaterialTheme.typography.labelSmall
                        )
                    } else {
                        AsyncImage(media.thumbUrl, media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    MediaMarks(media)
                }
            }
            if (text.isNotEmpty()) {
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    when {
                        media != null -> "${media.name}\n${media.width}×${media.height} · ${formatBytes(media.bytes)}"
                        post.fileDeleted -> "Fajl je obrisan"
                        else -> ""
                    },
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.outline
                )
            }
        }
    }
}
