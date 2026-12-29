package com.vigyanmitra.tv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Files, Clock }

sealed interface Panel {
    data object Control : Panel
    class Menu(val tile: Tile) : Panel
}

/** The state of the whole app. It lives as long as the activity. */
class AppState(private val context: Context, private val scope: CoroutineScope, val askFiles: () -> Unit) {
    val settings = Settings(context.getSharedPreferences("tv", Context.MODE_PRIVATE))
    val travel = Travel()

    var screen by mutableStateOf(Screen.Home)
    var panel by mutableStateOf<Panel?>(null)
    var tiles by mutableStateOf<List<Tile>>(emptyList())
        private set
    var videos by mutableStateOf<List<Video>>(emptyList())
        private set
    var files by mutableStateOf<List<MediaFile>?>(null)
        private set

    /** The app of the top row that decides what the large picture shows. */
    var dockFocus by mutableStateOf(Apps.YOUTUBE)
    var lastFocus = ""
    private val requesters = HashMap<String, FocusRequester>()

    val dock: List<Tile>
        get() {
            val byId = tiles.associateBy { it.id }
            val chosen = (settings.pins ?: Apps.firstPins).mapNotNull { byId[it] }.take(DOCK)
            return chosen.ifEmpty { Apps.firstPins.mapNotNull { byId[it] } }
        }

    fun focusOf(id: String) = requesters.getOrPut(id) { FocusRequester() }

    fun refresh() {
        scope.launch { tiles = withContext(Dispatchers.IO) { Apps.load(context) } }
        if (videos.isEmpty()) scope.launch {
            videos = withContext(Dispatchers.IO) { runCatching { ChannelFeed.load() }.getOrDefault(emptyList()) }
        }
    }

    fun loadFiles() {
        scope.launch { files = withContext(Dispatchers.IO) { Library.load(context) } }
    }

    fun open(t: Tile) {
        when (t.id) {
            Apps.FILES -> {
                screen = Screen.Files
                askFiles()
                loadFiles()
            }
            Apps.CLOCK -> screen = Screen.Clock
            else -> Apps.open(context, t)
        }
    }

    fun open(id: String) {
        tiles.firstOrNull { it.id == id }?.let {
            panel = null
            open(it)
        }
    }

    fun inDock(t: Tile) = dock.any { it.id == t.id }

    /** A new app comes first in the top row. The row holds five, so the last one goes back to All Apps. */
    fun togglePin(t: Tile) {
        val now = dock.map { it.id }
        settings.pins = if (t.id !in now) (listOf(t.id) + now).take(DOCK) else if (now.size > 1) now - t.id else now
        if (dock.none { it.id == dockFocus }) dockFocus = dock.first().id
    }

    companion object {
        const val DOCK = 5
    }
}
