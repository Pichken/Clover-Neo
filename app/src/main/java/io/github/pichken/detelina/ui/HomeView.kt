@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.pichken.detelina.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.pichken.detelina.BuildConfig
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Board
import io.github.pichken.detelina.core.Filter
import io.github.pichken.detelina.core.FilterAction
import io.github.pichken.detelina.core.FilterEngine
import io.github.pichken.detelina.core.Post
import io.github.pichken.detelina.core.ThreadRef
import io.github.pichken.detelina.core.filterSuggestions
import io.github.pichken.detelina.data.AppUpdate
import io.github.pichken.detelina.data.BadUpdateException
import io.github.pichken.detelina.data.Store
import io.github.pichken.detelina.data.installIntent
import io.github.pichken.detelina.data.readUpdate
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
fun HomeView(model: MainModel) {
    val watched by model.app.store.watched.flow.collectAsState()
    val unread = watched.sumOf { it.unread }
    CrashReport(model)
    BackHandler(enabled = model.stack.isEmpty() && model.tab != Tab.BOARDS) { model.tab = Tab.BOARDS }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    model.tab == Tab.BOARDS, { model.tab = Tab.BOARDS },
                    { Icon(Icons.Default.Home, null) }, label = { Text("Bordovi") }
                )
                NavigationBarItem(
                    model.tab == Tab.WATCHED, { model.tab = Tab.WATCHED },
                    {
                        BadgedBox(badge = { if (unread > 0) Badge { Text("$unread") } }) {
                            Icon(painterResource(R.drawable.ic_bookmark), null)
                        }
                    }, label = { Text("Praćeno") }
                )
                NavigationBarItem(
                    model.tab == Tab.FILTERS, { model.tab = Tab.FILTERS },
                    { Icon(painterResource(R.drawable.ic_filter), null) }, label = { Text("Filteri") }
                )
                NavigationBarItem(
                    model.tab == Tab.SETTINGS, { model.tab = Tab.SETTINGS },
                    { Icon(Icons.Default.Settings, null) }, label = { Text("Opcije") }
                )
            }
        },
    ) { padding ->
        // The tabs have their own top bar, only the bottom bar takes space here
        Box(Modifier.padding(bottom = padding.calculateBottomPadding())) {
            when (model.tab) {
                Tab.BOARDS -> BoardsTab(model)
                Tab.WATCHED -> WatchedTab(model)
                Tab.FILTERS -> FiltersTab(model)
                Tab.SETTINGS -> SettingsTab(model)
            }
        }
    }
}

/** After a crash: the error, to copy and send. */
@Composable
private fun CrashReport(model: MainModel) {
    val context = LocalContext.current
    var crash by remember { mutableStateOf(model.crash) }
    val text = crash ?: return
    val close = {
        model.crash = null
        crash = null
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Prošli put je puklo") },
        text = {
            Text(
                text.lines().take(12).joinToString("\n"), style = MaterialTheme.typography.bodySmall,
                maxLines = 14, overflow = TextOverflow.Ellipsis
            )
        },
        confirmButton = { TextButton({ context.copy(text); close() }) { Text("Kopiraj grešku") } },
        dismissButton = { TextButton(close) { Text("Zatvori") } },
    )
}

@Composable
private fun TabScaffold(
    title: String,
    floating: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, actions = actions, colors = clearBarColors())
        },
        floatingActionButton = floating,
    ) { padding -> content(PaddingValues(top = padding.calculateTopPadding())) }
}

@Composable
private fun BoardsTab(model: MainModel) {
    val store = model.app.store
    val nsfw by store.nsfw.flow.collectAsState()
    val favorites by store.favorites.flow.collectAsState()
    val hidden by store.hiddenBoards.flow.collectAsState()
    val query = model.boardQuery
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) {
        BoardChooser(model.boards.filter { nsfw || !it.nsfw }, hidden, { store.hiddenBoards.set(it) }) { choosing = false }
        return
    }

    TabScaffold("Detelina", actions = {
        IconButton({ choosing = true }) { Icon(painterResource(R.drawable.ic_tune), "Izaberi bordove") }
    }) { padding ->
        val boards = model.boards.filter { nsfw || !it.nsfw }
        val text = query.trim().trim('/')
        // Boards whose name starts with the text come first: "po" is /po/, not Weapons
        val found = boards.filter { it.id.startsWith(text, true) || it.title.contains(text, true) }
            .sortedBy { if (text.isEmpty() || it.id.startsWith(text, true)) 0 else 1 }
        // A search finds the hidden ones too
        val (pinned, others) = found.filter { text.isNotEmpty() || it.id !in hidden || it.id in favorites }
            .partition { it.id in favorites }
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                query, { model.boardQuery = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Nađi bord") }, singleLine = true, shape = RoundedCornerShape(10.dp)
            )
            when {
                model.boards.isEmpty() && model.boardsError != null ->
                    Message(model.boardsError.orEmpty(), action = "Probaj ponovo") { model.loadBoards() }
                model.boards.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (pinned.isNotEmpty()) {
                        item(key = "favorites") {
                            SectionTitle("Omiljeni")
                            Tiles(pinned) { model.openBoard(it.id) }
                        }
                    }
                    item(key = "all") { SectionTitle("Svi bordovi") }
                    items(pinned + others, key = { it.id }) { board ->
                        BoardRow(board, board.id in favorites, { model.openBoard(board.id) }, { choosing = true }) {
                            store.favorites.update { if (board.id in it) it - board.id else it + board.id }
                        }
                    }
                    val missing = boards.count { it.id in hidden && it.id !in favorites }
                    if (missing > 0 && text.isEmpty()) item(key = "hidden") {
                        Text(
                            "Sakriveno: $missing · izmeni", Modifier.fillMaxWidth().clickable { choosing = true }.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

/** To make the list of boards shorter: only the checked ones are shown. */
@Composable
private fun BoardChooser(boards: List<Board>, hidden: Set<String>, onChange: (Set<String>) -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    TabScaffold("Izaberi bordove", actions = { TextButton(onDone) { Text("Gotovo") } }) { padding ->
        Column(Modifier.padding(padding)) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ onChange(emptySet()) }) { Text("Prikaži sve") }
                TextButton({ onChange(boards.map { it.id }.toSet()) }) { Text("Sakrij sve") }
                Text(
                    "${boards.count { it.id !in hidden }} od ${boards.size}", Modifier.weight(1f).padding(end = 12.dp),
                    textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(boards, key = { it.id }) { board ->
                    val shown = board.id !in hidden
                    val toggle = { onChange(if (shown) hidden + board.id else hidden - board.id) }
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(onClick = toggle)
                            .bottomLine(MaterialTheme.colorScheme.outlineVariant).padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val color = if (shown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                        Text("/${board.id}/", Modifier.width(72.dp), color = color, fontWeight = FontWeight.Bold)
                        Text(board.title, Modifier.weight(1f), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Checkbox(shown, { toggle() })
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge
    )
}

/** The favorite boards, four next to each other. */
@Composable
private fun Tiles(boards: List<Board>, onClick: (Board) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        for (row in boards.chunked(4)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (board in row) {
                    Column(
                        Modifier.weight(1f).clip(shape).background(colors.surfaceContainer).border(1.dp, colors.outlineVariant, shape)
                            .clickable { onClick(board) }.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("/${board.id}/", color = colors.primary, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            board.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A framed group of settings. */
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    SectionTitle(title)
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape).background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant, shape)
    ) { content() }
}

@Composable
private fun BoardRow(
    board: Board, favorite: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onFavorite: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .bottomLine(MaterialTheme.colorScheme.outlineVariant).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "/${board.id}/", Modifier.width(72.dp), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
        )
        Text(board.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = onFavorite) {
            Icon(
                if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                if (favorite) "Izbaci iz omiljenih" else "Dodaj u omiljene",
                tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun WatchedTab(model: MainModel) {
    val store = model.app.store
    val watched by store.watched.flow.collectAsState()
    LaunchedEffect(Unit) { model.checkWatched() }

    TabScaffold("Praćeno") { padding ->
        if (watched.isEmpty()) {
            Message("Još ne pratiš nijedan thread.\nOtvori thread i tapni na obeleživač gore desno.", Modifier.padding(padding))
            return@TabScaffold
        }
        PullToRefreshBox(model.refreshing > 0, { model.checkWatched() }, Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(watched, key = { "${it.board}/${it.no}" }) { thread ->
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable { model.openThread(ThreadRef(thread.board, thread.no)) }
                            .bottomLine(MaterialTheme.colorScheme.outlineVariant).padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            thread.thumbUrl, null,
                            Modifier.size(56.dp).clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentScale = ContentScale.Crop
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(thread.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(
                                "/${thread.board}/" + if (thread.dead) " · završen" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (thread.unread > 0) Badge { Text("${thread.unread}") }
                        IconButton({
                            store.watched.update { list -> list.filterNot { it.board == thread.board && it.no == thread.no } }
                        }) { Icon(Icons.Default.Delete, "Prestani da pratiš", tint = MaterialTheme.colorScheme.outline) }
                    }
                }
            }
        }
    }
}

private val FilterAction.label
    get() = when (this) {
        FilterAction.HIDE -> "Sakrij"
        FilterAction.REMOVE -> "Ukloni"
        FilterAction.HIGHLIGHT -> "Istakni"
    }

@Composable
private fun FiltersTab(model: MainModel) {
    val store = model.app.store
    val filters by store.filters.flow.collectAsState()
    // The index in the list, the size of the list for a new filter
    var editing by remember { mutableStateOf<Int?>(null) }

    TabScaffold(
        "Filteri",
        floating = { FloatingActionButton({ editing = filters.size }) { Icon(Icons.Default.Add, "Novi filter") } }
    ) { padding ->
        if (filters.isEmpty()) {
            Message("Nema filtera.\nNpr. dodaj „kpop“ i ti postovi nestaju, zajedno sa slikama u galeriji.", Modifier.padding(padding))
        }
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 96.dp)) {
            items(filters.size) { index ->
                val filter = filters[index]
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).clickable { editing = index }
                        .bottomLine(MaterialTheme.colorScheme.outlineVariant).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(filter.pattern, fontWeight = FontWeight.Medium)
                        val where = if (filter.boards.isEmpty()) "svuda" else filter.boards.joinToString(" ") { "/$it/" }
                        Text(
                            filter.action.label + (if (filter.regex) " · regex" else "") + " · " + where,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(filter.enabled, { on ->
                        store.filters.update { list -> list.mapIndexed { i, f -> if (i == index) f.copy(enabled = on) else f } }
                    })
                }
            }
        }
    }

    editing?.let { index ->
        FilterDialog(
            filters.getOrNull(index),
            onDismiss = { editing = null },
            onDelete = {
                store.filters.update { list -> list.filterIndexed { i, _ -> i != index } }
                editing = null
            },
            onSave = { new ->
                store.filters.update { list ->
                    if (index < list.size) list.mapIndexed { i, f -> if (i == index) new else f } else list + new
                }
                editing = null
            },
        )
    }
}

/** For a post that the user wants to see less of, with what stands out in it to choose from. */
@Composable
fun FilterFromPost(model: MainModel, post: Post, onDismiss: () -> Unit) {
    val context = LocalContext.current
    FilterDialog(null, onDismiss, onDelete = {}, suggestions = remember(post) { filterSuggestions(post) }) { filter ->
        model.app.store.filters.update { it + filter }
        context.toast("Filter je dodat")
        onDismiss()
    }
}

@Composable
private fun FilterDialog(
    filter: Filter?, onDismiss: () -> Unit, onDelete: () -> Unit, suggestions: List<String> = emptyList(),
    onSave: (Filter) -> Unit,
) {
    var pattern by remember { mutableStateOf(filter?.pattern ?: suggestions.firstOrNull().orEmpty()) }
    var boards by remember { mutableStateOf(filter?.boards.orEmpty().joinToString(" ")) }
    var regex by remember { mutableStateOf(filter?.regex ?: false) }
    var action by remember { mutableStateOf(filter?.action ?: FilterAction.HIDE) }

    val new = Filter(
        pattern.trim(), regex, action,
        boards.split(' ', ',', '/').filter { it.isNotBlank() }.map { it.lowercase() }.toSet(), filter?.enabled ?: true
    )
    val invalid = regex && FilterEngine.compile(new) == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (filter != null) "Izmeni filter" else if (suggestions.isEmpty()) "Novi filter" else "Sakrij ovakve") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    pattern, { pattern = it }, label = { Text("Tekst, ime fajla ili autor") }, singleLine = true,
                    isError = invalid, supportingText = if (invalid) ({ Text("Regex nije ispravan") }) else null
                )
                if (suggestions.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        for (text in suggestions) {
                            SuggestionChip({ pattern = text }, { Text(text.take(24), maxLines = 1) })
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    for (option in FilterAction.entries) {
                        FilterChip(action == option, { action = option }, { Text(option.label) })
                    }
                    FilterChip(regex, { regex = !regex }, { Text("Regex") })
                }
                OutlinedTextField(
                    boards, { boards = it }, label = { Text("Samo na bordovima (prazno = svi)") }, singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton({ onSave(new) }, enabled = new.pattern.isNotEmpty() && !invalid) { Text("Sačuvaj") }
        },
        dismissButton = {
            if (filter != null) TextButton(onDelete) { Text("Obriši", color = MaterialTheme.colorScheme.error) }
            TextButton(onDismiss) { Text("Otkaži") }
        },
    )
}

@Composable
private fun SettingsTab(model: MainModel) {
    val store = model.app.store
    val look by store.look.flow.collectAsState()
    TabScaffold("Opcije") { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionTitle("Tema")
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                for (option in Look.entries) LookCard(option, option == look) { store.look.set(option) }
            }
            Group("Izgled") { Toggle("Efekti u pozadini", "Animacije i šare ludih tema", store.effects) }
            Group("Sadržaj") {
                Toggle("Video bez zvuka", "Zvuk se pali dugmetom u galeriji", store.muted)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Toggle("Učitaj unapred samo na Wi-Fi", "Na mobilnom internetu se učitava samo ono što otvoriš", store.aheadOnWifi)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Toggle("Prikaži NSFW bordove", "Samo za punoletne", store.nsfw)
            }
            Group("Praćenje") { Toggle("Obaveštenja", "Za nove odgovore u praćenim threadovima", store.notifications) }
            Group("Aplikacija") { UpdateFromFile() }
        }
    }
}

@Composable
private fun Toggle(title: String, description: String, setting: Store.Value<Boolean>) {
    val value by setting.flow.collectAsState()
    Row(
        Modifier.fillMaxWidth().clickable { setting.set(!value) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingText(title, description, Modifier.weight(1f).padding(end = 16.dp))
        Switch(value, { setting.set(it) })
    }
}

/** Installs a newer APK, also straight from the zip that GitHub makes. */
@Composable
private fun UpdateFromFile() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            try {
                update = readUpdate(context, uri)
            } catch (e: BadUpdateException) {
                error = e.message
            } catch (e: IOException) {
                error = "Fajl ne može da se pročita"
            } finally {
                reading = false
            }
        }
    }

    Row(
        // File managers don't agree on the type of an APK
        Modifier.fillMaxWidth().clickable(enabled = !reading) { picker.launch(arrayOf("*/*")) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingText("Ažuriraj iz fajla", "Zip sa GitHuba ili APK · sada ${BuildConfig.VERSION_NAME}", Modifier.weight(1f))
        if (reading) CircularProgressIndicator(Modifier.size(24.dp))
    }

    update?.let {
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("Instaliraj ovu verziju?") },
            text = { Text("Sada: ${BuildConfig.VERSION_NAME}\nNova: ${it.version}\n\nInstaliraj samo ono što si sama bildovala.") },
            confirmButton = {
                TextButton({
                    update = null
                    context.open(installIntent(context, it))
                }) { Text("Instaliraj") }
            },
            dismissButton = { TextButton({ update = null }) { Text("Otkaži") } },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null }, title = { Text("Ne može") }, text = { Text(it) },
            confirmButton = { TextButton({ error = null }) { Text("U redu") } },
        )
    }
}

@Composable
private fun SettingText(title: String, description: String, modifier: Modifier) {
    Column(modifier) {
        Text(title)
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LookCard(look: Look, selected: Boolean, onClick: () -> Unit) {
    val colors = colorsOf(look)
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.size(150.dp, 170.dp).clip(shape).background(colors.background)
            .border(if (selected) 3.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .clickable(onClick = onClick)
    ) {
        Backdrop(look, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (color in listOf(colors.primary, colors.secondary, colors.surfaceContainerHighest)) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(color))
                }
            }
            Column {
                Text(look.label, color = colors.onBackground, fontWeight = FontWeight.Bold)
                Text(look.description, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
