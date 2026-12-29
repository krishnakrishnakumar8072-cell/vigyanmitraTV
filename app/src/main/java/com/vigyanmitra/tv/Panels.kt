package com.vigyanmitra.tv

import android.provider.Settings as System
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val Ink = Color(0xFF0C0E14)

/** Waits until the new cards are on the screen, then moves the focus there. */
@Composable
fun FocusFirst(requester: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(key) {
        repeat(2) { withFrameNanos { } }
        runCatching { requester.requestFocus() }
    }
}

/** Glass panel on the right side with the wallpaper and all settings. */
@Composable
fun ControlCenter(app: AppState) {
    val c = LocalContext.current
    val s = app.settings
    val first = remember { FocusRequester() }
    val now = rememberNow()
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopEnd) {
        Column(
            Modifier.width(372.dp).fillMaxHeight().liquidGlass(36.dp, dim = 0.22f).verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(now.text("EEE, d MMM"), 18, Modifier.weight(1f))
                Label(now.text(if (s.h24) "HH:mm" else "h:mm a"), 24, weight = FontWeight.SemiBold)
            }
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PanelRow("Wi-Fi", "", R.drawable.ic_wifi, Modifier.weight(1f), first) {
                    Apps.settings(c, System.ACTION_WIFI_SETTINGS)
                }
                PanelRow("TV settings", "", R.drawable.ic_gear, Modifier.weight(1f)) { Apps.settings(c, System.ACTION_SETTINGS) }
            }
            Label("Wallpaper", 15, Modifier.padding(start = 26.dp, top = 4.dp), color = Color(0xFFDDE1EA))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(Wallpapers.all.size + 1) { i ->
                    WallpaperCard(i, chosen = s.slides == Slides.Off && s.wallpaper == i) {
                        s.slides = Slides.Off
                        s.wallpaper = i
                    }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                PanelRow("Change wallpaper", s.slides.title) { s.slides = Slides.entries[(s.slides.ordinal + 1) % Slides.entries.size] }
                PanelRow("24-hour clock", onOff(s.h24)) { s.h24 = !s.h24 }
                PanelRow("Less motion", onOff(s.calm)) { s.calm = !s.calm }
                PanelRow("High contrast", onOff(s.contrast)) { s.contrast = !s.contrast }
            }
        }
    }
    FocusFirst(first)
}

private fun onOff(v: Boolean) = if (v) "On" else "Off"

@Composable
private fun WallpaperCard(i: Int, chosen: Boolean, onClick: () -> Unit) {
    val w = if (i == 0) null else Wallpapers.all[i - 1]
    val name = w?.name ?: "Auto"
    val picture = rememberPicture("asset:wall/${w?.file ?: "golden"}_t.jpg")
    Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FocusCard("Wallpaper $name", onClick, radius = 14.dp) {
            Box(Modifier.size(112.dp, 63.dp).background(Color(0xFF1A1E2A))) {
                if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (chosen) Box(Modifier.fillMaxSize().border(3.dp, Color.White, RoundedCornerShape(14.dp)))
            }
        }
        Label(name, 13, Modifier.padding(top = 7.dp), align = TextAlign.Center, color = if (chosen) Color.White else Color(0xFFDDE1EA))
    }
}

/** A line of a panel. It turns white when it has the focus. */
@Composable
private fun PanelRow(
    name: String,
    value: String,
    icon: Int? = null,
    modifier: Modifier = Modifier,
    requester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    FocusCard(if (value.isEmpty()) name else "$name, $value", onClick, modifier, radius = 16.dp, lift = 1.04f, requester = requester) { on ->
        val ink = if (on) Ink else Color.White
        Row(
            Modifier.fillMaxWidth().height(42.dp).background(if (on) Color.White else Color(0x24FFFFFF)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(ink))
                Spacer(Modifier.width(10.dp))
            }
            Label(name, 16, Modifier.weight(1f), color = ink)
            if (value.isNotEmpty()) Label(value, 15, color = if (on) Color(0xFF4A4F5C) else Color(0xFFD5DAE5))
        }
    }
}

/** Opens when OK is held on an app. */
@Composable
fun AppMenu(app: AppState, t: Tile) {
    val c = LocalContext.current
    val first = remember { FocusRequester() }
    var added by remember { mutableStateOf(app.inDock(t)) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(320.dp).liquidGlass(32.dp, dim = 0.22f).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TileFace(t, Modifier.size(150.dp, 86.dp).clip(RoundedCornerShape(18.dp)))
            Label(t.name, 20, Modifier.padding(top = 4.dp, bottom = 6.dp), weight = FontWeight.SemiBold)
            PanelRow("Open", "", requester = first) {
                app.panel = null
                app.open(t)
            }
            PanelRow(if (added) "Remove from top row" else "Add to top row", "") {
                app.togglePin(t)
                added = app.inDock(t)
                app.panel = null
            }
            if (t.open != null) PanelRow("App info", "") {
                app.panel = null
                Apps.info(c, t)
            }
        }
    }
    FocusFirst(first)
}
