package com.vigyanmitra.tv

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Movies, videos and songs from the TV and USB drives, under a tvOS-style glass tab bar. */
@Composable
fun FilesScreen(app: AppState) {
    val c = LocalContext.current
    var shelf by remember { mutableStateOf(Shelf.Movies) }
    val tabs = remember { Shelf.entries.associateWith { FocusRequester() } }
    val all = app.files
    val shown = all.orEmpty().filter { it.shelf == shelf }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 28.dp, bottom = 8.dp)) {
            Box(Modifier.matchParentSize().liquidGlass(26.dp))
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in Shelf.entries) FocusCard(
                    label = s.title,
                    onClick = { app.loadFiles() },
                    radius = 20.dp,
                    lift = 1.06f,
                    requester = tabs.getValue(s),
                    onFocus = { shelf = s },
                ) { on ->
                    Row(
                        Modifier.height(40.dp)
                            .background(if (on) Color.White else if (s == shelf) Color(0x38FFFFFF) else Color.Transparent)
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Label(s.title, 17, color = if (on) Color(0xFF0C0E14) else Color.White, weight = FontWeight.SemiBold) }
                }
            }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 60.dp), contentAlignment = Alignment.Center) {
                Label(
                    if (all == null) "Looking for files…"
                    else "No ${shelf.title.lowercase()} yet.\nConnect a USB drive, or allow file access when the TV asks. Press OK on a tab to look again.",
                    20, lines = 4, align = TextAlign.Center, shadow = true,
                )
            }
        } else LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 56.dp, end = 56.dp, top = 18.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(shown, key = { _, f -> f.uri.toString() }) { i, f ->
                FileCard(f, if (i < COLUMNS) Modifier.focusProperties { up = tabs.getValue(shelf) } else Modifier) {
                    Playlist.set(shown, i)
                    c.startActivity(Intent(c, PlayerActivity::class.java))
                }
            }
        }
    }
    FocusFirst(tabs.getValue(Shelf.Movies))
}

private const val COLUMNS = 4

@Composable
private fun FileCard(f: MediaFile, modifier: Modifier, onClick: () -> Unit) {
    val picture = rememberPicture(if (f.shelf == Shelf.Songs) null else f.id.toString())
    Column {
        FocusCard(f.title, onClick, modifier) {
            Box(
                Modifier.fillMaxWidth().height(110.dp).background(Brush.linearGradient(listOf(Color(0xFF2B7F93), Color(0xFF3B2F6B)))),
                contentAlignment = Alignment.Center,
            ) {
                if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Image(painterResource(f.shelf.icon), null, Modifier.size(38.dp), colorFilter = ColorFilter.tint(Color(0xD9FFFFFF)))
            }
        }
        Label(f.title, 15, Modifier.padding(top = 11.dp), shadow = true)
        Label(listOf(f.length, f.size, f.folder).filter { it.isNotEmpty() }.joinToString("  •  "), 13, color = Color(0xFFCBD0DC), weight = FontWeight.Normal, shadow = true)
    }
}
