@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.pichken.detelina.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Item
import io.github.pichken.detelina.core.Media
import io.github.pichken.detelina.core.Post
import io.github.pichken.detelina.core.Sort
import io.github.pichken.detelina.core.ThreadRef

@Composable
fun CatalogView(model: MainModel, screen: CatalogScreen, active: Boolean) {
    val store = model.app.store
    val sort by store.sort.flow.collectAsState()
    val views by store.views.flow.collectAsState()
    val look = views[screen.board] ?: CatalogLook.LIST
    val query = screen.query
    val items = remember(screen.items, sort, query) { screen.shown() }
    var filtering by remember { mutableStateOf<Post?>(null) }
    filtering?.let { FilterFromPost(model, it) { filtering = null } }

    BackHandler(enabled = active && query != null) { screen.query = null }
    LaunchedEffect(screen.scrollTo) {
        val index = items.indexOfFirst { it.post.no == screen.scrollTo }
        if (index >= 0) screen.grid.scrollToItem(index)
        screen.scrollTo = null
    }

    Column(Modifier.fillMaxSize()) {
        Header(model, screen, look, sort)
        val error = screen.error
        PullToRefreshBox(screen.loading, { screen.load() }, Modifier.weight(1f).fillMaxWidth()) {
            if (error != null && screen.posts.isEmpty()) {
                Message(error, action = "Probaj ponovo") { screen.load() }
            } else if (items.isEmpty() && !screen.loading) {
                Message(if (query.isNullOrBlank()) "Nema threadova" else "Ništa za „$query“")
            } else {
                val space = when (look) {
                    CatalogLook.LIST -> 0.dp
                    CatalogLook.GRID -> 6.dp
                    CatalogLook.WALL -> 2.dp
                }
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyVerticalStaggeredGrid(
                    when (look) {
                        CatalogLook.GRID -> StaggeredGridCells.Adaptive(108.dp)
                        CatalogLook.LIST -> StaggeredGridCells.Adaptive(320.dp)
                        CatalogLook.WALL -> StaggeredGridCells.Adaptive(84.dp)
                    },
                    Modifier.fillMaxSize(), screen.grid,
                    contentPadding = PaddingValues(space, space, space, space + bottom),
                    verticalItemSpacing = space,
                    horizontalArrangement = Arrangement.spacedBy(space),
                ) {
                    items(items, key = { it.post.no }, contentType = { look }) { item ->
                        val actions = Actions(
                            screen.thumbs, item.post.no,
                            open = { model.openThread(ThreadRef(item.post.board, item.post.no)) },
                            openMedia = { model.openGallery(screen, item.post.no) },
                            filter = { filtering = item.post },
                        )
                        when {
                            item.hidden && item.post.no !in screen.revealed ->
                                HiddenThread(item) { screen.revealed += item.post.no }
                            look == CatalogLook.LIST -> ThreadRow(item, actions)
                            look == CatalogLook.WALL -> ThreadTile(item, actions)
                            else -> ThreadCard(item, actions)
                        }
                    }
                }
            }
        }
    }
}

/** The tabs with the favorite boards, and below them how this board is shown. */
@Composable
private fun Header(model: MainModel, screen: CatalogScreen, look: CatalogLook, sort: Sort) {
    val store = model.app.store
    val context = LocalContext.current
    val favorites by store.favorites.flow.collectAsState()
    val boards = if (screen.board in favorites) favorites else listOf(screen.board) + favorites
    val line = MaterialTheme.colorScheme.outlineVariant
    val query = screen.query

    Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f)).windowInsetsPadding(topInsets())) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (query != null) {
                IconButton({ screen.query = null }) { Icon(Icons.Default.Close, "Zatvori pretragu") }
                SearchField(query) { screen.query = it }
            } else {
                IconButton({ model.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Nazad") }
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    for (board in boards) Tab("/$board/", board == screen.board) { model.switchBoard(board) }
                    IconButton({
                        if (screen.board in favorites) {
                            context.toast("Srcem na početnoj dodaješ bord u tabove")
                            model.back()
                        } else {
                            store.favorites.update { it + screen.board }
                        }
                    }) { Icon(Icons.Default.Add, "Dodaj tab", tint = MaterialTheme.colorScheme.outline) }
                }
                IconButton({ screen.query = "" }) { Icon(Icons.Default.Search, "Traži") }
            }
        }
        HorizontalDivider(color = line)
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Choice("Prikaz", look.label, CatalogLook.entries, { it.label }, look, Modifier.weight(1f), { LookIcon(it) }) { option ->
                store.views.update { it + (screen.board to option) }
            }
            VerticalDivider(color = line)
            Choice("Red", sort.label, Sort.entries, { it.label }, sort, Modifier.weight(1.3f)) { store.sort.set(it) }
        }
        HorizontalDivider(color = line)
    }
}

@Composable
private fun Tab(text: String, selected: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        Modifier.height(52.dp).clickable(onClick = onClick)
            .drawBehind {
                if (selected) drawRect(color, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
            }
            .padding(horizontal = 14.dp),
        Alignment.Center,
    ) {
        Text(
            text, fontWeight = if (selected) FontWeight.Bold else null, maxLines = 1,
            color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** One half of the bar below the tabs: shows the current option and opens the others. */
@Composable
private fun <T> Choice(
    title: String, current: String, options: List<T>, label: (T) -> String, selected: T, modifier: Modifier,
    icon: (@Composable (T) -> Unit)? = null, onChoose: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxHeight().clickable { open = true }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$title: $current", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
        DropdownMenu(open, { open = false }) {
            for (option in options) {
                DropdownMenuItem(
                    text = { Text(label(option), fontWeight = if (option == selected) FontWeight.Bold else null) },
                    onClick = {
                        open = false
                        onChoose(option)
                    },
                    leadingIcon = if (icon != null) ({ icon(option) }) else null,
                    trailingIcon = { if (option == selected) Icon(Icons.Default.Check, "Izabrano") },
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        query, onChange, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
        placeholder = { Text("Traži") },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun LookIcon(look: CatalogLook) = when (look) {
    CatalogLook.GRID -> Icon(painterResource(R.drawable.ic_grid), null)
    CatalogLook.LIST -> Icon(Icons.AutoMirrored.Filled.List, null)
    CatalogLook.WALL -> Icon(painterResource(R.drawable.ic_wall), null)
}

/** A tap on the thread, a tap on its picture and a long press anywhere. */
private class Actions(val thumbs: Thumbs, val no: Long, val open: () -> Unit, val openMedia: () -> Unit, val filter: () -> Unit)

/** The background of a thread, with a border if a filter highlights it. */
@Composable
private fun threadModifier(item: Item, corner: Dp, actions: Actions): Modifier {
    val shape = RoundedCornerShape(corner)
    val colors = MaterialTheme.colorScheme
    return Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerLow)
        .then(
            when {
                item.highlighted -> Modifier.border(2.dp, LocalExtraColors.current.highlight, shape)
                corner > 4.dp -> Modifier.border(1.dp, colors.outlineVariant, shape)
                else -> Modifier
            }
        )
        .combinedClickable(onLongClick = actions.filter, onClick = actions.open)
}

@Composable
private fun HiddenThread(item: Item, onReveal: () -> Unit) {
    Text(
        "Filtrirano: ${item.verdict?.filter}",
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(onClick = onReveal)
            .bottomLine(MaterialTheme.colorScheme.outlineVariant).padding(12.dp),
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun Thumbnail(media: Media, modifier: Modifier, actions: Actions) {
    Box(
        modifier.then(actions.thumbs.track(actions.no)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(onClickLabel = "Otvori fajl", onLongClick = actions.filter, onClick = actions.openMedia)
    ) {
        if (media.spoiler) {
            Text("Spojler", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.outline)
        } else {
            AsyncImage(media.thumbUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        MediaMarks(media)
    }
}

/** The shape of the image, within limits so that a long one doesn't take the whole screen. */
private fun Media.ratio(min: Float, max: Float) =
    if (width > 0 && height > 0) (width.toFloat() / height).coerceIn(min, max) else 1f

/** The text of a thread, [lines] in total. */
@Composable
private fun ThreadText(post: Post, lines: Int) {
    val colors = MaterialTheme.colorScheme
    if (post.subject.isNotEmpty()) {
        Text(
            post.subject, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium
        )
    }
    val text = post.plainText.trim()
    if (text.isNotEmpty()) {
        Text(
            text, maxLines = if (post.subject.isEmpty()) lines else lines - 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun ThreadCard(item: Item, actions: Actions) {
    val post = item.post
    Column(threadModifier(item, 8.dp, actions)) {
        post.media?.let { Thumbnail(it, Modifier.fillMaxWidth().aspectRatio(1f), actions) }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), Arrangement.spacedBy(3.dp)) {
            ThreadText(post, 5)
            Text("${post.replies} odg. · ${formatAge(post.time)}", maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ThreadRow(item: Item, actions: Actions) {
    val post = item.post
    val colors = MaterialTheme.colorScheme
    Row(
        threadModifier(item, 0.dp, actions).bottomLine(colors.outlineVariant)
    ) {
        post.media?.let {
            // The space around the picture opens the file too, so that a tap is hard to miss
            Box(Modifier.clickable(onClickLabel = "Otvori fajl", onClick = actions.openMedia).padding(12.dp)) {
                Thumbnail(it, Modifier.size(THUMBNAIL).clip(RoundedCornerShape(6.dp)), actions)
            }
        }
        Column(
            Modifier.weight(1f).padding(top = 12.dp, bottom = 12.dp, start = if (post.media == null) 12.dp else 0.dp),
            Arrangement.spacedBy(2.dp)
        ) { ThreadText(post, 4) }
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.End) {
            Text("${post.replies}", fontWeight = FontWeight.Bold, color = colors.primary, style = MaterialTheme.typography.bodyMedium)
            Text("${post.images} sl.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(
                (if (post.sticky) "📌 " else "") + formatAge(post.time), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** Here the picture opens the file too, the number of replies opens the thread. */
@Composable
private fun ThreadTile(item: Item, actions: Actions) {
    val post = item.post
    val media = post.media
    Box(threadModifier(item, 3.dp, actions)) {
        if (media != null) {
            Thumbnail(media, Modifier.fillMaxWidth().aspectRatio(media.ratio(0.5f, 2f)), actions)
        } else {
            Text(post.title, Modifier.padding(10.dp).padding(bottom = 26.dp), maxLines = 6, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "${post.replies} odg.",
            Modifier.align(Alignment.BottomStart).clickable(onClickLabel = "Otvori thread", onClick = actions.open).padding(5.dp)
                .clip(RoundedCornerShape(5.dp)).background(Color(0xB3000000)).padding(horizontal = 8.dp, vertical = 5.dp),
            color = Color.White, style = MaterialTheme.typography.labelSmall
        )
    }
}

/** On a thumbnail: the type if it moves, and an arrow if it is a video. */
@Composable
fun BoxScope.MediaMarks(media: Media) {
    if (media.isVideo) {
        Icon(
            Icons.Default.PlayArrow, "Video",
            Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Color(0x99000000)).padding(4.dp),
            tint = Color.White
        )
    }
    if (media.isVideo || media.isGif) TypeLabel(media.ext, Modifier.align(Alignment.TopEnd))
}

/** Thumbnails of replies are 125 pixels, larger than this they get blurry. */
val THUMBNAIL = 68.dp

@Composable
fun TypeLabel(ext: String, modifier: Modifier) {
    Text(
        ext.drop(1).uppercase(),
        modifier.padding(3.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xB3000000)).padding(horizontal = 4.dp, vertical = 1.dp),
        color = Color.White, style = MaterialTheme.typography.labelSmall
    )
}
