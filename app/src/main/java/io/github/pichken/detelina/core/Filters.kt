package io.github.pichken.detelina.core

enum class FilterAction { HIDE, REMOVE, HIGHLIGHT }

data class Filter(
    val pattern: String,
    val regex: Boolean = false,
    val action: FilterAction = FilterAction.HIDE,
    /** Board IDs, empty for all boards. */
    val boards: Set<String> = emptySet(),
    val enabled: Boolean = true,
)

/** What the filters decided about a post. [filter] is the pattern that matched. */
data class Verdict(val action: FilterAction, val filter: String)

class FilterEngine(filters: List<Filter>) {
    private class Compiled(val filter: Filter, val regex: Regex)

    private val compiled = filters.filter { it.enabled && it.pattern.isNotBlank() }
        .mapNotNull { filter -> compile(filter)?.let { Compiled(filter, it) } }

    fun check(post: Post): Verdict? {
        if (compiled.isEmpty()) return null
        val fields = listOf(post.subject, post.plainText, post.media?.name.orEmpty(), post.name, post.trip)
        val matches = compiled.filter { c ->
            (c.filter.boards.isEmpty() || post.board in c.filter.boards) &&
                fields.any { it.isNotEmpty() && c.regex.containsMatchIn(it) }
        }
        // The strongest action wins
        val match = matches.firstOrNull { it.filter.action == FilterAction.REMOVE }
            ?: matches.firstOrNull { it.filter.action == FilterAction.HIDE }
            ?: matches.firstOrNull()
        return match?.let { Verdict(it.filter.action, it.filter.pattern) }
    }

    companion object {
        /** Null if the pattern is not a valid regex. */
        fun compile(filter: Filter): Regex? = try {
            Regex(if (filter.regex) filter.pattern else Regex.escape(filter.pattern.trim()), RegexOption.IGNORE_CASE)
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

/** A post with everything the lists and the gallery need to know about it. */
data class Item(val post: Post, val verdict: Verdict?, val repliedBy: List<Long> = emptyList()) {
    val hidden get() = verdict?.action == FilterAction.HIDE
    val highlighted get() = verdict?.action == FilterAction.HIGHLIGHT
}

/** Applies the filters. Removed posts are not in the result, except the opening post of a thread. */
fun buildItems(posts: List<Post>, engine: FilterEngine, inThread: Boolean): List<Item> {
    val repliedBy = HashMap<Long, MutableList<Long>>()
    if (inThread) {
        for (post in posts) for (no in post.quotes) repliedBy.getOrPut(no) { ArrayList() }.add(post.no)
    }
    val items = posts.mapNotNull { post ->
        // You opened the thread, so its first post is always shown
        val verdict = if (inThread && post.isOp) null else engine.check(post)
        if (verdict?.action == FilterAction.REMOVE) null else Item(post, verdict, repliedBy[post.no].orEmpty())
    }
    val shown = items.mapTo(HashSet()) { it.post.no }
    return items.map { item -> item.copy(repliedBy = item.repliedBy.filter { it in shown }) }
}

/** The gallery only ever gets posts that are visible in the list. */
fun galleryPosts(items: List<Item>, revealed: Set<Long>): List<Post> =
    items.filter { it.post.media != null && (!it.hidden || it.post.no in revealed) }.map { it.post }

enum class Sort(val label: String) {
    BUMP("Aktivnost"), NEWEST("Najnovije"), REPLIES("Najviše odgovora"), IMAGES("Najviše slika")
}

fun List<Item>.sorted(sort: Sort): List<Item> {
    if (sort == Sort.BUMP) return this
    val order: Comparator<Item> = when (sort) {
        Sort.NEWEST -> compareByDescending { it.post.time }
        Sort.REPLIES -> compareByDescending { it.post.replies }
        else -> compareByDescending { it.post.images }
    }
    return sortedWith(compareByDescending<Item> { it.post.sticky }.then(order))
}

fun List<Item>.search(query: String): List<Item> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter {
        it.post.subject.contains(q, true) || it.post.plainText.contains(q, true) ||
            it.post.media?.name?.contains(q, true) == true
    }
}
