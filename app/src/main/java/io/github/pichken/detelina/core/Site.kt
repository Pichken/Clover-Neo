package io.github.pichken.detelina.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything the app needs to know about a site. Posting is not supported yet: it gets its own
 * interface (captcha, form fields, cookies), see [canPost].
 */
interface Site {
    val canPost: Boolean
    fun boardsUrl(): String
    fun catalogUrl(board: String): String
    fun threadUrl(board: String, no: Long): String
    fun webUrl(board: String, no: Long, postNo: Long? = null): String
    fun parseBoards(json: String): List<Board>
    fun parseCatalog(board: String, json: String): List<Post>
    fun parseThread(board: String, json: String): List<Post>
}

object FourChan : Site {
    private const val API = "https://a.4cdn.org"
    private const val IMAGES = "https://i.4cdn.org"

    override val canPost = false

    override fun boardsUrl() = "$API/boards.json"
    override fun catalogUrl(board: String) = "$API/$board/catalog.json"
    override fun threadUrl(board: String, no: Long) = "$API/$board/thread/$no.json"
    override fun webUrl(board: String, no: Long, postNo: Long?) =
        "https://boards.4chan.org/$board/thread/$no" + if (postNo != null && postNo != no) "#p$postNo" else ""

    override fun parseBoards(json: String): List<Board> =
        JSONObject(json).getJSONArray("boards").objects().map {
            Board(it.getString("board"), PostHtml.unescape(it.optString("title")), it.optInt("ws_board") != 1)
        }

    override fun parseCatalog(board: String, json: String): List<Post> =
        JSONArray(json).objects().flatMap { it.getJSONArray("threads").objects() }.map { post(board, it) }

    override fun parseThread(board: String, json: String): List<Post> =
        JSONObject(json).getJSONArray("posts").objects().map { post(board, it) }

    private fun post(board: String, o: JSONObject): Post {
        val no = o.getLong("no")
        val thread = o.optLong("resto")
        val deleted = o.optInt("filedeleted") == 1
        return Post(
            board = board,
            no = no,
            threadNo = if (thread == 0L) no else thread,
            time = o.optLong("time"),
            name = PostHtml.unescape(o.optString("name")),
            trip = o.optString("trip"),
            capcode = o.optString("capcode"),
            posterId = o.optString("id"),
            country = o.optString("country"),
            subject = PostHtml.unescape(o.optString("sub")),
            html = o.optString("com"),
            media = if (o.has("tim") && !deleted) media(board, o) else null,
            fileDeleted = deleted,
            replies = o.optInt("replies"),
            images = o.optInt("images"),
            sticky = o.optInt("sticky") == 1,
            closed = o.optInt("closed") == 1,
            archived = o.optInt("archived") == 1,
            lastModified = o.optLong("last_modified"),
        )
    }

    private fun media(board: String, o: JSONObject): Media {
        val tim = o.getLong("tim")
        val ext = o.optString("ext")
        return Media(
            url = "$IMAGES/$board/$tim$ext",
            thumbUrl = "$IMAGES/$board/${tim}s.jpg",
            name = PostHtml.unescape(o.optString("filename")) + ext,
            ext = ext,
            width = o.optInt("w"),
            height = o.optInt("h"),
            bytes = o.optLong("fsize"),
            spoiler = o.optInt("spoiler") == 1,
        )
    }
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
