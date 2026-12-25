package io.github.pichken.detelina.data

import android.content.Context
import androidx.core.content.edit
import io.github.pichken.detelina.core.Filter
import io.github.pichken.detelina.core.Saved
import io.github.pichken.detelina.core.Sort
import io.github.pichken.detelina.core.Watched
import io.github.pichken.detelina.ui.CatalogLook
import io.github.pichken.detelina.ui.Look
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun threadKey(board: String, no: Long) = "$board/$no"

/** All settings and saved data. Everything is a flow, so the screens always show the current state. */
class Store(context: Context) {
    private val preferences = context.getSharedPreferences("detelina", Context.MODE_PRIVATE)

    inner class Value<T>(private val key: String, read: (String) -> T, private val write: (T) -> String, default: T) {
        private val state = MutableStateFlow(preferences.getString(key, null)?.let(read) ?: default)
        val flow: StateFlow<T> = state.asStateFlow()
        val value: T get() = state.value

        @Synchronized
        fun update(change: (T) -> T) {
            val new = change(state.value)
            state.value = new
            preferences.edit { putString(key, write(new)) }
        }

        fun set(value: T) = update { value }
    }

    private fun flag(key: String, default: Boolean) = Value<Boolean>(key, { it == "true" }, { it.toString() }, default)

    val filters = Value<List<Filter>>("filters", Saved::filtersFromJson, Saved::filtersToJson, emptyList())
    val watched = Value<List<Watched>>("watched", Saved::watchedFromJson, Saved::watchedToJson, emptyList())
    /** Boards that are left out of the list. The search still finds them. */
    val hiddenBoards = Value<Set<String>>(
        "hiddenBoards", { text -> text.split(',').filter { it.isNotEmpty() }.toSet() }, { it.joinToString(",") }, emptySet()
    )
    val favorites = Value<List<String>>(
        "favorites", { text -> text.split(',').filter { it.isNotEmpty() } }, { it.joinToString(",") }, emptyList()
    )
    val look = Value<Look>("look", { name -> Look.entries.find { it.name == name } ?: Look.MATERIAL }, { it.name }, Look.MATERIAL)
    val sort = Value<Sort>("sort", { name -> Sort.entries.find { it.name == name } ?: Sort.BUMP }, { it.name }, Sort.BUMP)
    /** The view of each board, the grid if it is not in here. */
    val views = Value<Map<String, CatalogLook>>(
        "views",
        { text ->
            Saved.mapFromText(text).mapNotNull { (board, name) -> CatalogLook.entries.find { it.name == name }?.let { board to it } }.toMap()
        },
        { map -> Saved.mapToText(map.mapValues { it.value.name }) }, emptyMap()
    )

    /** The last post that was read of each thread, see [threadKey]. */
    val read = Value<Map<String, Long>>(
        "read",
        { text -> Saved.mapFromText(text).mapNotNull { (key, no) -> no.toLongOrNull()?.let { key to it } }.toMap() },
        { map -> Saved.mapToText(map.mapValues { it.value.toString() }) }, emptyMap()
    )
    val nsfw = flag("nsfw", false)
    val muted = flag("muted", true)
    val effects = flag("effects", true)

    /** Files that are not open yet are only loaded on Wi-Fi. */
    val aheadOnWifi = flag("aheadOnWifi", true)
    val notifications = flag("notifications", true)

    /** Changes one thread in the list, if it is still there. */
    fun updateWatched(board: String, no: Long, change: (Watched) -> Watched) =
        watched.update { list -> list.map { if (it.board == board && it.no == no) change(it) else it } }
}
