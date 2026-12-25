package io.github.pichken.detelina.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pichken.detelina.DetelinaApp
import io.github.pichken.detelina.core.Board
import io.github.pichken.detelina.core.Filter
import io.github.pichken.detelina.core.FilterEngine
import io.github.pichken.detelina.core.Item
import io.github.pichken.detelina.core.Post
import io.github.pichken.detelina.core.ThreadRef
import io.github.pichken.detelina.core.Watched
import io.github.pichken.detelina.core.buildItems
import io.github.pichken.detelina.core.galleryPosts
import io.github.pichken.detelina.core.search
import io.github.pichken.detelina.core.sorted
import io.github.pichken.detelina.core.withRead
import io.github.pichken.detelina.data.NotFoundException
import io.github.pichken.detelina.data.readable
import io.github.pichken.detelina.data.refreshWatched
import io.github.pichken.detelina.data.threadKey
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CatalogLook(val label: String) { GRID("Mreža"), LIST("Lista"), WALL("Zid slika") }

enum class Tab { BOARDS, WATCHED, FILTERS, SETTINGS }

/** A screen on top of the tabs. It holds its own data, so going back shows what was there before. */
sealed class Screen {
    abstract val key: String

    /** Where the screen is: 0 in place, 1 swiped or not yet slid in. */
    var away by mutableFloatStateOf(1f)

    /** The screen below can be seen through this one. */
    open val seeThrough get() = false

    open fun close() {}
}

/** Loads posts and keeps the filtered list up to date, also when the filters change. */
abstract class PostsScreen(protected val app: DetelinaApp, scope: CoroutineScope, private val inThread: Boolean) : Screen() {
    private val job = Job(scope.coroutineContext[Job])
    protected val scope = CoroutineScope(scope.coroutineContext + job)

    var posts by mutableStateOf<List<Post>>(emptyList())
        private set
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var gone by mutableStateOf(false)
        private set

    /** Filtered posts that the user tapped to see anyway. */
    var revealed by mutableStateOf<Set<Long>>(emptySet())

    /** Where the thumbnails are, the viewer grows out of them. */
    val thumbs = Thumbs()

    /** The posts with files, in the order of the list. */
    abstract val gallery: List<Post>

    /** Scrolls to a post if it isn't on the screen, for the viewer on top of the list. */
    abstract fun follow(no: Long)

    protected var loadedAt = 0L
    protected abstract suspend fun fetch(): List<Post>
    protected open fun loaded(posts: List<Post>) {}

    protected fun start() {
        load()
        scope.launch { app.store.filters.flow.drop(1).collect { filter(posts, it) } }
    }

    fun load() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                val new = fetch()
                posts = new
                loadedAt = System.currentTimeMillis()
                filter(new, app.store.filters.value)
                error = null
                gone = false
                loaded(new)
            } catch (e: NotFoundException) {
                gone = true
                error = "Thread je obrisan ili je istekao"
            } catch (e: IOException) {
                error = e.readable()
            } finally {
                loading = false
            }
        }
    }

    private suspend fun filter(posts: List<Post>, filters: List<Filter>) {
        items = withContext(Dispatchers.Default) { buildItems(posts, FilterEngine(filters), inThread) }
    }

    override fun close() = job.cancel()
}

class CatalogScreen(app: DetelinaApp, scope: CoroutineScope, val board: String) : PostsScreen(app, scope, false) {
    override val key = "catalog/$board"
    val grid = LazyStaggeredGridState()
    var query by mutableStateOf<String?>(null)

    var scrollTo by mutableStateOf<Long?>(null)

    init {
        start()
    }

    /** What the list shows, with the order and the search. */
    fun shown() = items.sorted(app.store.sort.value).search(query.orEmpty())

    override val gallery get() = galleryPosts(shown(), revealed)

    override fun follow(no: Long) {
        if (grid.layoutInfo.visibleItemsInfo.none { it.key == no }) scrollTo = no
    }

    /** For coming back to a tab. */
    fun loadIfOld() {
        if (System.currentTimeMillis() - loadedAt > 120_000) load()
    }

    override suspend fun fetch() = app.api.catalog(board)
}

class ThreadScreen(
    app: DetelinaApp,
    scope: CoroutineScope,
    val board: String,
    val no: Long,
    /** Set to scroll to a post, the list resets it. */
    postNo: Long?,
) : PostsScreen(app, scope, true) {
    override val key = "thread/$board/$no"
    val list = LazyListState()
    private val readKey = threadKey(board, no)

    /** The line for new posts is drawn after this post. */
    var newAfter by mutableStateOf(app.store.read.value[readKey])
        private set

    // Without a post to open it continues where the user stopped reading
    var scrollTo by mutableStateOf(postNo ?: newAfter)
    private var newest = 0L

    /** Posts opened by tapping quotes and replies, the last one is shown. */
    val popups = mutableStateListOf<List<Long>>()

    override val gallery get() = galleryPosts(items, revealed)

    override fun follow(no: Long) {
        if (list.layoutInfo.visibleItemsInfo.none { it.key == no }) scrollTo = no
    }

    init {
        start()
        this.scope.launch { autoRefresh() }
    }

    /** Checks for new posts while the app is open, less often if nothing happens. */
    private suspend fun autoRefresh() {
        var interval = 20_000L
        var known = 0
        while (true) {
            delay(interval)
            app.foreground.first { it }
            if (gone || posts.firstOrNull()?.let { it.archived || it.closed } == true) return
            interval = if (posts.size != known) 20_000L else (interval * 3 / 2).coerceAtMost(180_000L)
            known = posts.size
            load()
        }
    }

    override suspend fun fetch() = app.api.thread(board, no)

    override fun loaded(posts: List<Post>) {
        app.store.updateWatched(board, no) {
            it.updated(posts).let { updated -> if (app.foreground.value) updated.seen(posts) else updated }
        }
        // Posts that arrive while everything was already there get a line above them
        val last = posts.maxOf { it.no }
        if (newest in 1 until last && newAfter.let { it == null || it >= newest }) newAfter = newest
        newest = maxOf(newest, last)
    }

    /** Remembers the last post that was on the screen. */
    fun reached(postNo: Long) = app.store.read.update { it.withRead(readKey, postNo, 500) }

    fun toggleWatched() {
        val op = posts.firstOrNull() ?: return
        app.store.watched.update { list ->
            if (list.any { it.board == board && it.no == no }) {
                list.filterNot { it.board == board && it.no == no }
            } else {
                listOf(Watched(board, no, op.title, op.media?.thumbUrl, posts.maxOf { it.no }, dead = op.archived)) + list
            }
        }
    }
}

/** All files of a thread or a board. That screen is still there below it. */
class GalleryScreen(val source: PostsScreen, startNo: Long?) : Screen() {
    override val key = "gallery/${source.key}"

    /** The file that is open, null for the grid. */
    var openNo by mutableStateOf(startNo)

    val grid = LazyGridState()
    val thumbs = Thumbs()

    /** For a file that is opened from the grid what [away] is for a screen: 1 while it is still a thumbnail. */
    var folded by mutableFloatStateOf(1f)

    /** Opened from the grid, so back returns to it. */
    val fromGrid = startNo == null
    override val seeThrough get() = !fromGrid
}

class MainModel(application: android.app.Application) : AndroidViewModel(application) {
    val app = application as DetelinaApp
    var tab by mutableStateOf(Tab.BOARDS)
    val stack = mutableStateListOf<Screen>()

    /** The screen that is sliding away. */
    var leaving by mutableStateOf<Screen?>(null)
        private set
    var boardQuery by mutableStateOf("")

    // The boards of the tabs, to switch without loading them again
    private val tabs = HashMap<String, CatalogScreen>()
    var crash = app.takeCrash()
    private var boardsJob: Job? = null

    var boards by mutableStateOf<List<Board>>(emptyList())
        private set
    var boardsError by mutableStateOf<String?>(null)
        private set
    var refreshing by mutableIntStateOf(0)
        private set

    init {
        loadBoards()
    }

    fun loadBoards() {
        boardsJob?.cancel()
        boardsError = null
        boardsJob = viewModelScope.launch {
            // Keeps trying, so the boards show up by themselves once there is a connection
            while (boards.isEmpty()) {
                try {
                    boards = app.api.boards()
                    boardsError = null
                } catch (e: IOException) {
                    boardsError = e.readable()
                    delay(5000)
                    app.foreground.first { it }
                }
            }
        }
    }

    fun openBoard(board: String) = push(catalog(board))

    private fun catalog(board: String) = tabs.getOrPut(board) { CatalogScreen(app, viewModelScope, board) }.also { it.loadIfOld() }

    /** Shows another board in the place of the one on top. */
    fun switchBoard(board: String) {
        val top = stack.lastOrNull() as? CatalogScreen ?: return
        if (top.board == board) return
        val other = catalog(board)
        other.away = 0f
        stack.removeAll { it === other }
        stack[stack.lastIndex] = other
    }

    fun openThread(ref: ThreadRef) {
        val top = stack.lastOrNull()
        if (top is ThreadScreen && top.board == ref.board && top.no == ref.no) {
            top.scrollTo = ref.postNo
        } else {
            push(ThreadScreen(app, viewModelScope, ref.board, ref.no, ref.postNo))
        }
    }

    fun openGallery(source: PostsScreen, no: Long?) = push(GalleryScreen(source, no))

    private fun push(screen: Screen) {
        // Keys must be unique, a screen that is already open moves to the top
        leaving?.let { pop(it) }
        stack.filter { it.key == screen.key }.forEach {
            if (it !== screen) it.close()
            stack.remove(it)
        }
        screen.away = 1f
        stack.add(screen)
    }

    /** Slides the top screen away, [pop] follows when that is done. */
    fun back() {
        // Another press doesn't wait for the animation
        leaving?.let { pop(it) }
        leaving = stack.lastOrNull()
    }

    fun pop(screen: Screen) {
        if (leaving === screen) leaving = null
        stack.remove(screen)
        when {
            screen !is CatalogScreen -> screen.close()
            stack.none { it is CatalogScreen } -> {
                tabs.values.forEach { it.close() }
                tabs.clear()
            }
        }
    }

    fun checkWatched() {
        if (refreshing > 0) return
        refreshing++
        viewModelScope.launch {
            try {
                refreshWatched(app)
            } finally {
                refreshing--
            }
        }
    }
}
