package io.github.pichken.detelina.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.getValue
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
import io.github.pichken.detelina.core.withRead
import io.github.pichken.detelina.data.NotFoundException
import io.github.pichken.detelina.data.readable
import io.github.pichken.detelina.data.refreshWatched
import io.github.pichken.detelina.data.threadKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

enum class CatalogLook(val label: String) { GRID("Mreža"), LIST("Lista"), WALL("Zid slika") }

enum class Tab { BOARDS, WATCHED, FILTERS, SETTINGS }

/** A screen on top of the tabs. It holds its own data, so going back shows what was there before. */
sealed class Screen {
    abstract val key: String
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

    init {
        start()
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

    val gallery get() = galleryPosts(items, revealed)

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

/** All files of a thread. The thread screen is still there below it. */
class GalleryScreen(val thread: ThreadScreen, startNo: Long?) : Screen() {
    override val key = "gallery/${thread.board}/${thread.no}"

    /** The file that is open, null for the grid. */
    var openNo by mutableStateOf(startNo)

    val grid = LazyGridState()

    /** Opened from the grid, so back returns to it. */
    val fromGrid = startNo == null
}

class MainModel(application: android.app.Application) : AndroidViewModel(application) {
    val app = application as DetelinaApp
    var tab by mutableStateOf(Tab.BOARDS)
    val stack = mutableStateListOf<Screen>()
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

    fun openBoard(board: String) = push(CatalogScreen(app, viewModelScope, board))

    fun openThread(ref: ThreadRef) {
        val top = stack.lastOrNull()
        if (top is ThreadScreen && top.board == ref.board && top.no == ref.no) {
            top.scrollTo = ref.postNo
        } else {
            push(ThreadScreen(app, viewModelScope, ref.board, ref.no, ref.postNo))
        }
    }

    fun openGallery(thread: ThreadScreen, no: Long?) = push(GalleryScreen(thread, no))

    private fun push(screen: Screen) {
        // Keys must be unique, a screen that is already open moves to the top
        stack.filter { it.key == screen.key }.forEach {
            it.close()
            stack.remove(it)
        }
        stack.add(screen)
    }

    fun back() {
        if (stack.isNotEmpty()) stack.removeAt(stack.size - 1).close()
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
