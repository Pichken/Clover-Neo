package io.github.pichken.detelina.core

import org.json.JSONArray
import org.json.JSONObject

/** A thread the user follows. */
data class Watched(
    val board: String,
    val no: Long,
    val title: String,
    val thumbUrl: String?,
    /** The last post the user has seen. */
    val lastSeen: Long,
    val unread: Int = 0,
    val dead: Boolean = false,
    /** The last post there was a notification for. */
    val notified: Long = lastSeen,
) {
    /** Merges the current posts of the thread, [posts] is null if the thread is gone. */
    fun updated(posts: List<Post>?): Watched {
        if (posts == null) return copy(dead = true)
        return copy(unread = posts.count { it.no > lastSeen }, dead = posts.firstOrNull()?.archived == true)
    }

    fun seen(posts: List<Post>): Watched {
        val last = maxOf(lastSeen, posts.maxOfOrNull { it.no } ?: 0)
        return copy(lastSeen = last, unread = 0, notified = last)
    }
}

/** Reading and writing of what is stored on the phone. A broken entry is skipped, not fatal. */
object Saved {
    fun filtersToJson(filters: List<Filter>): String = JSONArray().apply {
        for (f in filters) put(
            JSONObject().put("pattern", f.pattern).put("regex", f.regex).put("action", f.action.name)
                .put("boards", JSONArray(f.boards.toList())).put("enabled", f.enabled)
        )
    }.toString()

    fun filtersFromJson(json: String): List<Filter> = read(json) { o ->
        val boards = o.optJSONArray("boards") ?: JSONArray()
        Filter(
            pattern = o.getString("pattern"),
            regex = o.optBoolean("regex"),
            action = FilterAction.valueOf(o.getString("action")),
            boards = (0 until boards.length()).map { boards.getString(it) }.toSet(),
            enabled = o.optBoolean("enabled", true),
        )
    }

    fun watchedToJson(watched: List<Watched>): String = JSONArray().apply {
        for (w in watched) put(
            JSONObject().put("board", w.board).put("no", w.no).put("title", w.title).put("thumb", w.thumbUrl ?: "")
                .put("lastSeen", w.lastSeen).put("unread", w.unread).put("dead", w.dead).put("notified", w.notified)
        )
    }.toString()

    fun watchedFromJson(json: String): List<Watched> = read(json) { o ->
        Watched(
            board = o.getString("board"),
            no = o.getLong("no"),
            title = o.optString("title"),
            thumbUrl = o.optString("thumb").ifEmpty { null },
            lastSeen = o.optLong("lastSeen"),
            unread = o.optInt("unread"),
            dead = o.optBoolean("dead"),
            notified = o.optLong("notified"),
        )
    }

    /** For simple keys and values, without "=" and ",". The order is kept. */
    fun mapToText(map: Map<String, String>): String = map.entries.joinToString(",") { "${it.key}=${it.value}" }

    fun mapFromText(text: String): Map<String, String> =
        text.split(',').mapNotNull { entry ->
            val parts = entry.split('=')
            if (parts.size == 2 && parts.none { it.isEmpty() }) parts[0] to parts[1] else null
        }.toMap()

    private fun <T> read(json: String, entry: (JSONObject) -> T): List<T> {
        val array = try {
            JSONArray(json)
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull {
            try {
                entry(array.getJSONObject(it))
            } catch (e: Exception) {
                null
            }
        }
    }
}
