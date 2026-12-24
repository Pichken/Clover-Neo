package io.github.pichken.detelina.core

/** How far threads were read: thread to post number, the thread that was read last is at the end. */
fun Map<String, Long>.withRead(thread: String, no: Long, limit: Int): Map<String, Long> {
    val new = LinkedHashMap(this)
    val before = new.remove(thread) ?: 0
    new[thread] = maxOf(before, no)
    while (new.size > limit) new.remove(new.keys.first())
    return new
}

/** The index of the first post after [read], -1 if there is no line to draw: all or nothing is new. */
fun firstUnread(posts: List<Long>, read: Long?): Int {
    if (read == null) return -1
    val index = posts.indexOfFirst { it > read }
    return if (index > 0) index else -1
}
