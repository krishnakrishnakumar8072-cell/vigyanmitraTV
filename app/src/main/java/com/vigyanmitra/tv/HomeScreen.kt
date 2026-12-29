package com.vigyanmitra.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val CONTROL = "control"
private const val WATCH = "watch"

private enum class Zone { Top, Dock, List }

/** The current time, new at every full minute. */
@Composable
fun rememberNow(): Date {
    val now by produceState(Date()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 20)
            value = Date()
        }
    }
    return now
}

fun Date.text(pattern: String): String = SimpleDateFormat(pattern, Locale.ENGLISH).format(this)

/**
 * tvOS-style home: a full-screen picture, five apps on a glass shelf, then all apps and the newest videos.
 * @param hero the video shown in the large picture, or null for the wallpaper
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(app: AppState, list: LazyListState, hero: Video?) {
    val dock = app.dock
    val rest = app.tiles.filter { t -> dock.none { it.id == t.id } }.chunked(AppState.DOCK)
    val density = LocalDensity.current
    val usual = LocalBringIntoViewSpec.current
    val zone = remember { arrayOf(Zone.Dock) }
    // Decides where a focused card stops while the page scrolls.
    val stops = remember(density) {
        val shelfTop = with(density) { (HERO + 14).dp.toPx() }
        val listTop = with(density) { 96.dp.toPx() }
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when (zone[0]) {
                Zone.Top -> 0f
                Zone.Dock -> offset - shelfTop
                Zone.List -> offset - listTop
            }
        }
    }
    fun focused(id: String, z: Zone) {
        app.lastFocus = id
        zone[0] = z
        if (z == Zone.Dock) app.dockFocus = id
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides stops) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 60.dp)) {
                item(key = "hero") {
                    Hero(app, hero) { focused(WATCH, Zone.Top) }
                }
                item(key = "dock") {
                    Box(Modifier.padding(horizontal = 48.dp).fillMaxWidth().height(134.dp)) {
                        Box(Modifier.matchParentSize().liquidGlass(34.dp))
                        Row(
                            Modifier.fillMaxSize().padding(top = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                        ) {
                            for (t in dock) key(t.id) {
                                TileCard(app, t, Modifier.focusProperties {
                                    up = app.focusOf(if (hero != null) WATCH else CONTROL)
                                }) { focused(t.id, Zone.Dock) }
                            }
                        }
                    }
                }
                item(key = "apps") { Heading("All Apps") }
                items(rest, key = { row -> row.joinToString("|") { it.id } }) { row ->
                    Row(
                        Modifier.padding(start = 64.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        for (t in row) key(t.id) { TileCard(app, t) { focused(t.id, Zone.List) } }
                    }
                }
                if (app.videos.isNotEmpty()) {
                    item(key = "new") { Heading("Latest from Vigyan Mitra") }
                    item(key = "videos") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 64.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(22.dp),
                            ) {
                                items(app.videos, key = { it.id }) { v ->
                                    VideoCard(app, v) { focused("v:" + v.id, Zone.List) }
                                }
                            }
                        }
                    }
                }
            }
        }
        TopBar(app, hidden = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 200) {
            focused(CONTROL, Zone.Top)
        }
    }
}

private const val HERO = 374

@Composable
private fun Heading(text: String) {
    Label(text, 20, Modifier.padding(start = 64.dp, top = 22.dp, bottom = 14.dp), weight = FontWeight.SemiBold, shadow = true)
}

/** The free space over the shelf: the newest video for YouTube, otherwise the time. */
@Composable
private fun Hero(app: AppState, video: Video?, onFocus: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Box(Modifier.fillMaxWidth().height(HERO.dp).padding(start = 60.dp, end = 60.dp, bottom = 22.dp)) {
        if (video == null) {
            val now = rememberNow()
            Column(Modifier.align(Alignment.BottomStart)) {
                Label(now.text(if (app.settings.h24) "HH:mm" else "h:mm"), 84, weight = FontWeight.Light, shadow = true)
                Label(now.text("EEEE, d MMMM"), 22, shadow = true)
            }
        } else {
            Column(Modifier.align(Alignment.BottomStart).width(560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("VIGYAN MITRA", 14, color = Color(0xFFE8EBF2), weight = FontWeight.SemiBold, shadow = true)
                Label(video.title, 30, weight = FontWeight.Bold, lines = 2, shadow = true)
                FocusCard(
                    label = "Watch " + video.title,
                    onClick = { Apps.watch(context, video.id) },
                    modifier = Modifier.padding(top = 4.dp).focusProperties {
                        up = app.focusOf(CONTROL)
                        down = app.focusOf(app.dockFocus)
                    },
                    radius = 21.dp,
                    lift = 1.08f,
                    requester = app.focusOf(WATCH),
                    onFocus = onFocus,
                ) { on -> PillText("Watch", R.drawable.ic_play, on) }
            }
        }
    }
}

@Composable
private fun PillText(text: String, icon: Int, on: Boolean) {
    val ink = if (on) Color(0xFF0C0E14) else Color.White
    Row(
        Modifier.height(42.dp).then(if (on) Modifier.background(Color.White) else Modifier.liquidGlass(21.dp)).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(ink))
        Label(text, 17, color = ink, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun TopBar(app: AppState, hidden: Boolean, onFocus: () -> Unit) {
    val now = rememberNow()
    Row(
        Modifier.fillMaxWidth().alpha(if (hidden) 0f else 1f).padding(top = 30.dp, end = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(now.text(if (app.settings.h24) "HH:mm" else "h:mm a"), 19, weight = FontWeight.SemiBold, shadow = true)
        FocusCard(
            label = "Control Center",
            onClick = { app.panel = Panel.Control },
            modifier = Modifier.focusProperties {
                val dock = app.dock
                if (dock.isNotEmpty()) down = app.focusOf(if (dock.any { it.id == app.dockFocus }) app.dockFocus else dock[0].id)
            },
            radius = 21.dp,
            requester = app.focusOf(CONTROL),
            onFocus = onFocus,
        ) { on ->
            Box(
                Modifier.size(42.dp).then(if (on) Modifier.background(Color.White) else Modifier.liquidGlass(21.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(R.drawable.ic_gear), null, Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(if (on) Color(0xFF0C0E14) else Color.White),
                )
            }
        }
    }
}

@Composable
private fun TileCard(app: AppState, t: Tile, modifier: Modifier = Modifier, onFocus: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FocusCard(
            label = t.name,
            onClick = { app.open(t) },
            modifier = modifier,
            requester = app.focusOf(t.id),
            onLongClick = { app.panel = Panel.Menu(t) },
            onFocus = onFocus,
        ) { focused ->
            on = focused
            TileFace(t, Modifier.size(150.dp, 86.dp))
        }
        Label(
            t.name, 15, Modifier.padding(top = 11.dp).alpha(if (on) 1f else 0f),
            align = TextAlign.Center, shadow = true,
        )
    }
}

/** The app's own TV banner, or its icon on a coloured card. */
@Composable
fun TileFace(t: Tile, modifier: Modifier) {
    if (t.banner != null) {
        Image(t.banner, null, modifier, contentScale = ContentScale.Crop)
        return
    }
    Box(
        modifier.background(Brush.verticalGradient(listOf(lerp(t.color, Color.White, 0.18f), lerp(t.color, Color.Black, 0.28f)))),
        contentAlignment = Alignment.Center,
    ) {
        if (t.picture != null) Image(t.picture, null, Modifier.size(56.dp))
        else if (t.icon != null) Image(painterResource(t.icon), null, Modifier.size(44.dp), colorFilter = ColorFilter.tint(Color.White))
    }
}

@Composable
private fun VideoCard(app: AppState, v: Video, onFocus: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val picture = rememberPicture(v.thumb)
    var on by remember { mutableStateOf(false) }
    Column(Modifier.width(240.dp)) {
        FocusCard(
            label = v.title,
            onClick = { Apps.watch(context, v.id) },
            requester = app.focusOf("v:" + v.id),
            onFocus = onFocus,
        ) { focused ->
            on = focused
            Box(Modifier.size(240.dp, 135.dp).background(Color(0xFF1A1E2A)), contentAlignment = Alignment.Center) {
                if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Image(painterResource(R.drawable.ic_play), null, Modifier.size(40.dp), colorFilter = ColorFilter.tint(Color(0x99FFFFFF)))
            }
        }
        Label(v.title, 15, Modifier.padding(top = 15.dp).alpha(if (on) 1f else 0.75f), lines = 2, shadow = true)
        Label((if (v.short) "Short  •  " else "") + v.date, 13, color = Color(0xFFC9CEDA), weight = FontWeight.Normal, shadow = true)
    }
}
