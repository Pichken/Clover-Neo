@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.pichken.detelina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import io.github.pichken.detelina.core.search
import io.github.pichken.detelina.core.sorted

@Composable
fun CatalogView(model: MainModel, screen: CatalogScreen) {
    val store = model.app.store
    val sort by store.sort.flow.collectAsState()
    val views by store.views.flow.collectAsState()
    val look = views[screen.board] ?: CatalogLook.GRID
    var menu by remember { mutableStateOf(false) }
    val query = screen.query
    val items = remember(screen.items, sort, query) { screen.items.sorted(sort).search(query.orEmpty()) }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = clearBarColors(),
                navigationIcon = {
                    IconButton({ if (query != null) screen.query = null else model.back() }) {
                        Icon(if (query != null) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack, "Nazad")
                    }
                },
                title = {
                    if (query == null) {
                        Text("/${screen.board}/", fontWeight = FontWeight.Bold)
                    } else {
                        SearchField(query) { screen.query = it }
                    }
                },
                actions = {
                    if (query == null) IconButton({ screen.query = "" }) { Icon(Icons.Default.Search, "Traži") }
                    Box {
                        IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_tune), "Prikaz i redosled") }
                        DropdownMenu(menu, { menu = false }) {
                            MenuTitle("Prikaz za /${screen.board}/")
                            for (option in CatalogLook.entries) {
                                MenuOption(option.label, option == look, icon = { LookIcon(option) }) {
                                    store.views.update { it + (screen.board to option) }
                                    menu = false
                                }
                            }
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuTitle("Redosled")
                            for (option in Sort.entries) {
                                MenuOption(option.label, option == sort) {
                                    store.sort.set(option)
                                    menu = false
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val error = screen.error
        PullToRefreshBox(
            screen.loading, { screen.load() }, Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()
        ) {
            if (error != null && screen.posts.isEmpty()) {
                Message(error, action = "Probaj ponovo") { screen.load() }
            } else if (items.isEmpty() && !screen.loading) {
                Message(if (query.isNullOrBlank()) "Nema threadova" else "Ništa za „$query“")
            } else {
                val space = if (look == CatalogLook.WALL) 5.dp else 10.dp
                LazyVerticalStaggeredGrid(
                    when (look) {
                        CatalogLook.GRID -> StaggeredGridCells.Adaptive(160.dp)
                        CatalogLook.LIST -> StaggeredGridCells.Adaptive(320.dp)
                        CatalogLook.WALL -> StaggeredGridCells.Adaptive(110.dp)
                    },
                    Modifier.fillMaxSize(), screen.grid,
                    contentPadding = PaddingValues(space, 4.dp, space, 10.dp + padding.calculateBottomPadding()),
                    verticalItemSpacing = if (look == CatalogLook.LIST) 6.dp else space,
                    horizontalArrangement = Arrangement.spacedBy(space),
                ) {
                    items(items, key = { it.post.no }, contentType = { look }) { item ->
                        val open = { model.openThread(ThreadRef(item.post.board, item.post.no)) }
                        when {
                            item.hidden && item.post.no !in screen.revealed ->
                                HiddenThread(item) { screen.revealed += item.post.no }
                            look == CatalogLook.LIST -> ThreadRow(item, open)
                            look == CatalogLook.WALL -> ThreadTile(item, open)
                            else -> ThreadCard(item, open)
                        }
                    }
                }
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
private fun MenuTitle(text: String) {
    Text(
        text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelMedium
    )
}

@Composable
private fun MenuOption(text: String, selected: Boolean, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, fontWeight = if (selected) FontWeight.Bold else null) },
        onClick = onClick,
        leadingIcon = icon,
        trailingIcon = { if (selected) Icon(Icons.Default.Check, "Izabrano") },
    )
}

@Composable
private fun LookIcon(look: CatalogLook) = when (look) {
    CatalogLook.GRID -> Icon(painterResource(R.drawable.ic_grid), null)
    CatalogLook.LIST -> Icon(Icons.AutoMirrored.Filled.List, null)
    CatalogLook.WALL -> Icon(painterResource(R.drawable.ic_wall), null)
}

/** The background of a thread, with a border if a filter highlights it. */
@Composable
private fun threadModifier(item: Item, corner: Dp, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(corner)
    return Modifier.fillMaxWidth().clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
        .then(if (item.highlighted) Modifier.border(2.dp, LocalExtraColors.current.highlight, shape) else Modifier)
        .clickable(onClick = onClick)
}

@Composable
private fun HiddenThread(item: Item, onReveal: () -> Unit) {
    Text(
        "Filtrirano: ${item.verdict?.filter}",
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onReveal).padding(12.dp),
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun Thumbnail(media: Media, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (media.spoiler) {
            Text("Spojler", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.outline)
        } else {
            AsyncImage(media.thumbUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (media.isVideo || media.isGif) TypeLabel(media.ext, Modifier.align(Alignment.TopEnd))
    }
}

/** The shape of the image, within limits so that a long one doesn't take the whole screen. */
private fun Media.ratio(min: Float, max: Float) =
    if (width > 0 && height > 0) (width.toFloat() / height).coerceIn(min, max) else 1f

private fun stats(post: Post) =
    (if (post.sticky) "📌 " else "") + "${post.replies} odg. · ${post.images} sl. · ${formatAge(post.time)}"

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
private fun ThreadCard(item: Item, onOpen: () -> Unit) {
    val post = item.post
    Column(threadModifier(item, 18.dp, onOpen)) {
        post.media?.let { Thumbnail(it, Modifier.fillMaxWidth().aspectRatio(it.ratio(0.8f, 1.8f))) }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(4.dp)) {
            ThreadText(post, 6)
            Text(stats(post), maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ThreadRow(item: Item, onOpen: () -> Unit) {
    val post = item.post
    Row(threadModifier(item, 14.dp, onOpen).padding(8.dp), Arrangement.spacedBy(12.dp)) {
        post.media?.let { Thumbnail(it, Modifier.size(76.dp).clip(RoundedCornerShape(10.dp))) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            ThreadText(post, 3)
            Text(stats(post), maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ThreadTile(item: Item, onOpen: () -> Unit) {
    val post = item.post
    val media = post.media
    Box(threadModifier(item, 12.dp, onOpen)) {
        if (media != null) {
            Thumbnail(media, Modifier.fillMaxWidth().aspectRatio(media.ratio(0.5f, 2f)))
        } else {
            Text(post.title, Modifier.padding(10.dp).padding(bottom = 18.dp), maxLines = 6, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "${post.replies}",
            Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White, style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
fun TypeLabel(ext: String, modifier: Modifier) {
    Text(
        ext.drop(1).uppercase(),
        modifier.padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = Color.White, style = MaterialTheme.typography.labelSmall
    )
}
