@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.pichken.detelina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.pichken.detelina.core.Item
import io.github.pichken.detelina.core.Sort
import io.github.pichken.detelina.core.ThreadRef
import io.github.pichken.detelina.core.search
import io.github.pichken.detelina.core.sorted

@Composable
fun CatalogView(model: MainModel, screen: CatalogScreen) {
    val store = model.app.store
    val sort by store.sort.flow.collectAsState()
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
                        IconButton({ menu = true }) { Icon(Icons.AutoMirrored.Filled.List, "Redosled") }
                        DropdownMenu(menu, { menu = false }) {
                            for (option in Sort.entries) {
                                DropdownMenuItem(
                                    { Text(option.label, fontWeight = if (option == sort) FontWeight.Bold else null) },
                                    { store.sort.set(option); menu = false }
                                )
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
                LazyVerticalGrid(
                    GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), screen.grid,
                    contentPadding = PaddingValues(10.dp, 4.dp, 10.dp, 10.dp + padding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.post.no }) { item ->
                        ThreadCard(
                            item, item.hidden && item.post.no !in screen.revealed,
                            onReveal = { screen.revealed += item.post.no },
                            onOpen = { model.openThread(ThreadRef(item.post.board, item.post.no)) },
                        )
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
private fun ThreadCard(item: Item, hidden: Boolean, onReveal: () -> Unit, onOpen: () -> Unit) {
    val post = item.post
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val card = Modifier.fillMaxWidth().height(260.dp).clip(shape).background(colors.surfaceContainer.copy(alpha = 0.92f))

    if (hidden) {
        Box(card.clickable(onClick = onReveal).padding(16.dp), Alignment.Center) {
            Text("Filtrirano: ${item.verdict?.filter}", color = colors.outline, style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    Column(
        card.then(if (item.highlighted) Modifier.border(2.dp, LocalExtraColors.current.highlight, shape) else Modifier)
            .clickable(onClick = onOpen)
    ) {
        val media = post.media
        if (media != null) {
            Box(Modifier.fillMaxWidth().height(130.dp).background(colors.surfaceContainerHigh)) {
                if (media.spoiler) {
                    Text("Spojler", Modifier.align(Alignment.Center), color = colors.outline)
                } else {
                    AsyncImage(media.thumbUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                if (media.isVideo || media.isGif) TypeLabel(media.ext, Modifier.align(Alignment.TopEnd))
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
            if (post.subject.isNotEmpty()) {
                Text(
                    post.subject, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Text(
                post.plainText, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Text(
            (if (post.sticky) "📌 " else "") + "${post.replies} odg. · ${post.images} sl. · ${formatAge(post.time)}",
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp), maxLines = 1,
            style = MaterialTheme.typography.labelSmall, color = colors.primary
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
