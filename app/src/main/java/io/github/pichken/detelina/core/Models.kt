package io.github.pichken.detelina.core

data class Board(val id: String, val title: String, val nsfw: Boolean)

data class Media(
    val url: String,
    val thumbUrl: String,
    val name: String,
    val ext: String,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val spoiler: Boolean,
) {
    val isVideo get() = ext == ".webm" || ext == ".mp4"
    val isGif get() = ext == ".gif"
}

data class Post(
    val board: String,
    val no: Long,
    /** Number of the opening post of the thread this post is in. */
    val threadNo: Long,
    val time: Long,
    val name: String,
    val trip: String,
    val capcode: String,
    val posterId: String,
    val country: String,
    val subject: String,
    val html: String,
    val media: Media?,
    val fileDeleted: Boolean = false,
    val replies: Int = 0,
    val images: Int = 0,
    val sticky: Boolean = false,
    val closed: Boolean = false,
    val archived: Boolean = false,
    val lastModified: Long = 0,
) {
    val isOp get() = no == threadNo
    val body: List<Span> by lazy { PostHtml.parse(html) }
    val plainText: String by lazy { body.joinToString("") { it.text } }

    /** Posts in the same thread that this post quotes. */
    val quotes: Set<Long> by lazy {
        body.mapNotNull { it.link as? Link.Quote }.filter { it.threadNo == null || it.threadNo == threadNo }
            .map { it.no }.toSet()
    }

    /** Short description, for titles and notifications. */
    val title: String
        get() = subject.ifBlank { plainText.replace('\n', ' ').trim().take(80) }.ifBlank { "No. $no" }
}

sealed interface Link {
    data class Url(val url: String) : Link

    /** [threadNo] is null for a quote without a thread, those are in the current thread. */
    data class Quote(val board: String?, val threadNo: Long?, val no: Long) : Link
    data class BoardLink(val board: String) : Link
}

data class Span(
    val text: String,
    val greentext: Boolean = false,
    val spoiler: Boolean = false,
    val code: Boolean = false,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val dead: Boolean = false,
    val link: Link? = null,
)

data class ThreadRef(val board: String, val no: Long, val postNo: Long? = null)
