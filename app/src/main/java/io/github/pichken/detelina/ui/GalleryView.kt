@file:OptIn(ExperimentalFoundationApi::class)

package io.github.pichken.detelina.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import io.github.pichken.detelina.DetelinaApp
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Media
import io.github.pichken.detelina.core.Post
import io.github.pichken.detelina.core.ThreadRef
import io.github.pichken.detelina.data.readable
import io.github.pichken.detelina.data.saveMedia
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun GalleryView(model: MainModel, screen: GalleryScreen, active: Boolean) {
    val open = screen.openNo
    // Stays below the file, which grows out of its thumbnail and goes back into it
    if (screen.fromGrid) GalleryGrid(model, screen, open != null)
    if (open == null) return

    // Fixed while the viewer is open, so a refresh of the thread doesn't move the pages
    val posts = remember { screen.source.gallery }
    if (posts.isEmpty()) {
        LaunchedEffect(Unit) { model.back() }
        return
    }
    Viewer(model, screen, active, posts, posts.indexOfFirst { it.no == open }.coerceAtLeast(0))
}

@Composable
private fun GalleryGrid(model: MainModel, screen: GalleryScreen, covered: Boolean) {
    val posts = screen.source.gallery
    Column(Modifier.fillMaxSize().windowInsetsPadding(topInsets()).then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Nazad") }
            Text("Galerija · ${posts.size}", style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider()
        LazyVerticalGrid(
            GridCells.Adaptive(80.dp), Modifier.fillMaxSize(), screen.grid,
            contentPadding = PaddingValues(
                2.dp, 2.dp, 2.dp, 8.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(posts, key = { it.no }) { post ->
                val media = post.media ?: return@items
                Box(
                    Modifier.aspectRatio(1f).then(screen.thumbs.track(post.no)).clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable {
                            screen.folded = 1f
                            screen.openNo = post.no
                        }
                ) {
                    if (media.spoiler) {
                        Text("Spojler", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.outline)
                    } else {
                        AsyncImage(media.thumbUrl, media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    MediaMarks(media)
                }
            }
        }
    }
}

@Composable
private fun Viewer(model: MainModel, screen: GalleryScreen, active: Boolean, posts: List<Post>, start: Int) {
    val app = model.app
    val context = LocalContext.current
    val muted by app.store.muted.flow.collectAsState()
    val pager = rememberPagerState(start) { posts.size }
    // Only the controls of a video hide the bar
    var bars by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val current = posts[pager.currentPage.coerceIn(posts.indices)]
    val media = current.media ?: return

    // The next page is the one in the direction of the last swipe
    var last by remember { mutableIntStateOf(start) }
    var forward by remember { mutableStateOf(true) }
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage != last) forward = pager.currentPage > last
        last = pager.currentPage
        bars = false
    }

    // The list below follows along
    LaunchedEffect(pager.settledPage) {
        val no = posts[pager.settledPage].no
        screen.source.follow(no)
        if (screen.fromGrid && screen.grid.layoutInfo.visibleItemsInfo.none { it.key == no }) {
            val index = screen.source.gallery.indexOfFirst { it.no == no }
            if (index >= 0) screen.grid.scrollToItem(index)
        }
        // The files next to this one are loaded by their own pages already
        delay(300)
        if (app.mayLoadAhead) for (distance in if (forward) listOf(2, 3, -1) else listOf(-2, -3, 1)) {
            val file = posts.getOrNull(pager.settledPage + distance)?.media ?: continue
            if (file.isVideo) preloadVideo(app, file) else if (abs(distance) > 1) preloadImage(context, file)
        }
    }
    var folding by remember { mutableStateOf(false) }
    if (active && !folding && model.leaving !== screen) FullScreen()

    val usual = LocalViewConfiguration.current
    val quickTaps = remember(usual) {
        object : ViewConfiguration by usual {
            override val doubleTapTimeoutMillis = 180L
        }
    }
    val scope = rememberCoroutineScope()
    fun close() {
        if (!screen.fromGrid) {
            if (model.leaving !== screen) model.back()
        } else if (!folding) {
            folding = true
            scope.launch {
                animate(screen.folded, 1f, animationSpec = tween(ZOOM_MS)) { value, _ -> screen.folded = value }
                screen.openNo = null
            }
        }
    }
    if (screen.fromGrid) {
        BackHandler(enabled = active) { close() }
        LaunchedEffect(Unit) {
            animate(screen.folded, 0f, animationSpec = tween(ZOOM_MS)) { value, _ -> if (!folding) screen.folded = value }
        }
    }
    /** From 0 in place to 1 as small as the thumbnail. */
    fun part() = if (screen.fromGrid) screen.folded else screen.away
    val thumbs = if (screen.fromGrid) screen.thumbs else screen.source.thumbs
    val ahead = remember(pager.settledPage) { app.mayLoadAhead }

    // Swiping down moves the page along and closes it. A zoomed image keeps the swipe for itself.
    var pulled by remember { mutableFloatStateOf(0f) }
    val swipeDown = Modifier.pointerInput(Unit) {
        val far = 110.dp.toPx()
        val release = { scope.launch { animate(pulled, 0f) { value, _ -> pulled = value } } }
        detectVerticalDragGestures(
            onDragEnd = { if (pulled > far) close() else release() },
            onDragCancel = { release() },
        ) { change, amount ->
            pulled = (pulled + amount).coerceAtLeast(0f)
            if (pulled > 0f) change.consume()
        }
    }
    val moved = Modifier.graphicsLayer {
        val ratio = if (media.width > 0 && media.height > 0) media.width.toFloat() / media.height else 1f
        val part = part()
        zoom(part, if (part > 0f) thumbs.find(current.no, size) else null, ratio, pulled)
    }

    Box(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = (1f - (pulled / size.height * 1.6f).coerceIn(0f, 0.85f)) * (1f - part())) }
            .then(swipeDown)
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize().then(moved), key = { posts[it].no }, pageSpacing = 16.dp, beyondViewportPageCount = if (ahead) 1 else 0) { page ->
            val item = posts[page].media
            if (item != null) {
                if (item.isVideo) {
                    val settled = pager.settledPage
                    val next = if (forward) settled + 1 else settled - 1
                    VideoPage(
                        app, item,
                        // While swiping fast there is no player for every page that passes by
                        ready = active && (page == pager.currentPage || page == settled || ahead && page == next && pager.currentPage == settled),
                        playing = active && page == pager.currentPage,
                        muted, if (posts.size > 1) STRIP_HEIGHT else 0.dp, onBars = { bars = it },
                    )
                } else {
                    // A tap waits for a possible second one, shorter than usual so that going back feels instant
                    CompositionLocalProvider(LocalViewConfiguration provides quickTaps) {
                        ImagePage(app, item, page == pager.settledPage, if (posts.size > 1) STRIP_HEIGHT else 0.dp, onTap = { close() }, onLongPress = { info = true })
                    }
                }
            }
        }

        if ((bars || !media.isVideo) && pulled == 0f && posts.size > 1) {
            Strip(posts, pager.currentPage, Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = 1f - part() }) { scope.launch { pager.scrollToPage(it) } }
        }
        if ((bars || !media.isVideo) && pulled == 0f) {
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = 1f - part() }.background(Color(0x99000000)).displayCutoutPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ close() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Nazad", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        media.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${pager.currentPage + 1}/${posts.size} · ${media.width}×${media.height} · ${formatBytes(media.bytes)}",
                        color = Color(0xB3FFFFFF), style = MaterialTheme.typography.labelSmall
                    )
                }
                if (screen.source is CatalogScreen) {
                    TextButton({ model.openThread(ThreadRef(current.board, current.no)) }) { Text("Thread", color = Color.White) }
                }
                if (media.isVideo) {
                    IconButton({ app.store.muted.set(!muted) }) {
                        Icon(
                            painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
                            if (muted) "Uključi zvuk" else "Isključi zvuk", tint = Color.White
                        )
                    }
                }
                IconButton({ info = true }) { Icon(Icons.Default.Info, "O fajlu", tint = Color.White) }
                IconButton({
                    // Not the scope of the screen, saving continues after leaving it
                    app.scope.launch {
                        try {
                            saveMedia(app, app.api.client, media)
                            app.toast("Sačuvano")
                        } catch (e: java.io.IOException) {
                            app.toast("Nije sačuvano: ${e.readable()}")
                        }
                    }
                }) { Icon(painterResource(R.drawable.ic_download), "Sačuvaj", tint = Color.White) }
            }
        }
    }

    if (info) FileInfo(current, app.api.site.webUrl(current.board, current.threadNo, current.no)) { info = false }
}

val STRIP_HEIGHT = 64.dp

/** Small pictures of all files, to jump far. The current one stays in the middle. */
@Composable
private fun Strip(posts: List<Post>, current: Int, modifier: Modifier, onClick: (Int) -> Unit) {
    val state = rememberLazyListState(current)
    LaunchedEffect(current) {
        // The width is not known before the first layout
        val info = snapshotFlow { state.layoutInfo }.first { it.viewportSize.width > 0 }
        val item = info.visibleItemsInfo.firstOrNull()?.size ?: 0
        val offset = -(info.viewportSize.width - item) / 2
        if (abs(state.firstVisibleItemIndex - current) > 15) state.scrollToItem(current, offset) else state.animateScrollToItem(current, offset)
    }
    LazyRow(
        modifier.fillMaxWidth().background(Color(0x99000000)).height(STRIP_HEIGHT), state,
        contentPadding = PaddingValues(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(posts, key = { _, post -> post.no }) { index, post ->
            val media = post.media
            val shape = RoundedCornerShape(5.dp)
            Box(
                Modifier.size(48.dp).clip(shape).background(Color(0xFF2A2A2A))
                    .then(if (index == current) Modifier.border(2.dp, Color.White, shape) else Modifier.alpha(0.6f))
                    .clickable(onClickLabel = "Otvori ${index + 1}. fajl") { onClick(index) },
                Alignment.Center,
            ) {
                if (media != null && !media.spoiler) {
                    AsyncImage(media.thumbUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                if (media?.isVideo == true) Icon(Icons.Default.PlayArrow, null, tint = Color.White)
            }
        }
    }
}

/** Hides the bars of the phone, and always brings them back when leaving. */
@Composable
private fun FullScreen() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private const val MAX_ZOOM = 8f

@Composable
private fun ImagePage(
    app: DetelinaApp, media: Media, active: Boolean, bottom: Dp, onTap: () -> Unit, onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var state by remember { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
    var attempt by remember { mutableIntStateOf(0) }
    // Load at the size of the screen first, and in full once it is zoomed
    var full by remember { mutableStateOf(false) }

    fun zoom(newScale: Float, around: Offset, pan: Offset) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val from = around - center
        val target = newScale.coerceIn(1f, MAX_ZOOM)
        val moved = from - (from - offset) * (target / scale) + pan
        val maxX = size.width * (target - 1) / 2
        val maxY = size.height * (target - 1) / 2
        scale = target
        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
        if (target > 1.2f) full = true
    }

    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    Box(
        Modifier.fillMaxSize().onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    // Out of the zoom first, then back
                    onTap = { if (scale > 1f) zoom(1f, it, Offset.Zero) else onTap() },
                    onLongPress = { onLongPress() },
                    onDoubleTap = { if (scale > 1f) zoom(1f, it, Offset.Zero) else zoom(3f, it, Offset.Zero) },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pinch = event.changes.count { it.pressed } > 1
                        // A single finger on an image that isn't zoomed is for the pager
                        if (pinch || scale > 1f) {
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val before = offset
                            if (centroid.isSpecified) zoom(scale * event.calculateZoom(), centroid, pan)
                            // At the edge the pager gets the swipe
                            val stuck = !pinch && abs(pan.x) > abs(pan.y) && offset.x == before.x
                            if (!stuck) event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        Alignment.Center,
    ) {
        // Asked for before the request starts, otherwise it isn't counted
        val progress by remember(media.url) { app.api.progress.of(media.url) }.collectAsState()
        DisposableEffect(media.url) { onDispose { app.api.progress.forget(media.url) } }
        val request = remember(media.url, full, attempt) {
            ImageRequest.Builder(context).data(media.url)
                .memoryCacheKey(if (full) "full:${media.url}" else "screen:${media.url}")
                .placeholderMemoryCacheKey(if (full) "screen:${media.url}" else media.thumbUrl)
                .crossfade(false)
                .apply { if (full) size(4096, 4096).precision(Precision.INEXACT) }
                .build()
        }
        AsyncImage(
            request, media.name,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
            onState = { state = it },
            contentScale = ContentScale.Fit,
        )
        when (state) {
            is AsyncImagePainter.State.Loading -> {
                if (!full && !media.spoiler) {
                    AsyncImage(media.thumbUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                LoadingLine(progress, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom))
            }
            is AsyncImagePainter.State.Error -> Failed("Slika nije učitana") { attempt++ }
            else -> Unit
        }
    }
}

/** Only downloads the file, it is decoded when its page comes up. */
private fun preloadImage(context: Context, media: Media) {
    context.imageLoader.enqueue(
        ImageRequest.Builder(context).data(media.url).size(64, 64).memoryCachePolicy(CachePolicy.DISABLED).build()
    )
}

/** A thin line at the bottom. It waits a moment, so that fast files don't make it flash. */
@Composable
fun LoadingLine(progress: Float?, modifier: Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(200)
        visible = true
    }
    if (!visible) return
    val line = modifier.fillMaxWidth().height(3.dp).background(Color(0x33FFFFFF))
    if (progress == null) {
        LinearProgressIndicator(line, MaterialTheme.colorScheme.primary, Color.Transparent)
    } else {
        val shown by animateFloatAsState(progress, label = "loading")
        Box(line) { Box(Modifier.fillMaxHeight().fillMaxWidth(shown).background(MaterialTheme.colorScheme.primary)) }
    }
}

@Composable
fun Failed(text: String, extra: @Composable () -> Unit = {}, onRetry: () -> Unit) {
    Column(
        Modifier.navigationBarsPadding().clip(RoundedCornerShape(20.dp)).background(Color(0xCC000000)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, color = Color.White)
        Button(onRetry) { Text("Probaj ponovo") }
        extra()
    }
}

@Composable
fun OpenElsewhere(url: String) {
    val context = LocalContext.current
    OutlinedButton({ context.openVideo(url) }) { Text("Otvori u drugoj aplikaciji") }
}
