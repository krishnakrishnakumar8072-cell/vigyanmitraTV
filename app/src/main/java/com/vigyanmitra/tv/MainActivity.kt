package com.vigyanmitra.tv

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var app: AppState
    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { app.loadFiles() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = AppState(applicationContext, lifecycleScope) {
            permission.launch(
                if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
                else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            )
        }
        setContent { Root(app) }
    }

    /** Apps may have been installed or removed while another app was open. */
    override fun onResume() {
        super.onResume()
        app.refresh()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        if (down) app.travel.read(e.keyCode)
        val quick = when (e.keyCode) {
            KeyEvent.KEYCODE_PROG_RED -> Apps.YOUTUBE
            KeyEvent.KEYCODE_PROG_GREEN -> Apps.WEB
            KeyEvent.KEYCODE_PROG_YELLOW -> Apps.FILES
            KeyEvent.KEYCODE_PROG_BLUE -> Apps.PRIME
            else -> null
        }
        if (quick != null) {
            if (down && e.repeatCount == 0) app.open(quick)
            return true
        }
        if (e.keyCode == KeyEvent.KEYCODE_MENU) {
            if (down && e.repeatCount == 0) app.panel = if (app.panel == null) Panel.Control else null
            return true
        }
        return super.dispatchKeyEvent(e)
    }
}

@Composable
private fun Root(app: AppState) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdrop = remember { Backdrop() }
    val list = rememberLazyListState()
    val settings = app.settings
    val home = app.screen == Screen.Home
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 60 } }

    // The large picture: newest videos while YouTube has the focus, otherwise the wallpaper.
    var turn by remember { mutableIntStateOf(0) }
    val featured = app.videos.filter { !it.short }.ifEmpty { app.videos }.take(5)
    val hero = if (home && app.dockFocus == Apps.YOUTUBE && featured.isNotEmpty()) featured[turn % featured.size] else null
    LaunchedEffect(hero != null, app.panel != null, scrolled) {
        while (hero != null && app.panel == null && !scrolled) {
            delay(9_000)
            turn++
        }
    }
    val now = rememberNow()
    val wallpaper = remember(now, settings.wallpaper, settings.slides) { Wallpapers.pick(settings.wallpaper, settings.slides) }
    LaunchedEffect(hero?.id, wallpaper.file) {
        val scene = (if (hero != null) Pictures.scene(c, hero.wide) ?: Pictures.scene(c, hero.thumb) else null)
            ?: Pictures.scene(c, "asset:wall/${wallpaper.file}.jpg")
        if (scene != null) backdrop.show(scene, if (settings.calm) 200 else 900)
    }

    BackHandler(enabled = app.panel != null || !home || scrolled) {
        if (app.panel != null) app.panel = null
        else if (!home) app.screen = Screen.Home
        else scope.launch {
            list.animateScrollToItem(0)
            app.dock.firstOrNull()?.let { runCatching { app.focusOf(it.id).requestFocus() } }
        }
    }

    // Brings the focus back to the same card after a panel or another screen closes.
    LaunchedEffect(home, app.panel == null, app.tiles.isEmpty()) {
        if (!home || app.panel != null || app.tiles.isEmpty()) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        if (app.lastFocus.isEmpty() || runCatching { app.focusOf(app.lastFocus).requestFocus() }.isFailure) {
            app.dock.firstOrNull()?.let { runCatching { app.focusOf(it.id).requestFocus() } }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val soft by animateFloatAsState(
            if (app.screen == Screen.Files || home && scrolled) 1f else 0f, tween(if (settings.calm) 120 else 420), label = "soft",
        )
        CompositionLocalProvider(
            LocalBackdrop provides backdrop,
            LocalScreen provides screen,
            LocalTravel provides app.travel,
            LocalCalm provides settings.calm,
            LocalContrast provides settings.contrast,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                backdrop.draw(this, Offset.Zero, screen, blurred = false)
                if (soft > 0f) backdrop.draw(this, Offset.Zero, screen, blurred = true, alpha = soft)
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.28f),
                        0.3f to Color.Black.copy(alpha = 0.04f + 0.22f * soft),
                        1f to Color.Black.copy(alpha = 0.55f),
                    ),
                )
                if (hero != null) drawRect(
                    Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.65f to Color.Transparent),
                )
            }
            CompositionLocalProvider(LocalActive provides (app.panel == null)) {
                when (app.screen) {
                    Screen.Home -> if (app.tiles.isNotEmpty()) HomeScreen(app, list, hero)
                    Screen.Files -> FilesScreen(app)
                    Screen.Clock -> ClockScreen(app)
                }
            }
            val shade by animateFloatAsState(if (app.panel != null) 0.38f else 0f, tween(260), label = "shade")
            if (shade > 0f) Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black.copy(alpha = shade)) }
            AnimatedVisibility(
                visible = app.panel == Panel.Control,
                enter = if (settings.calm) fadeIn(tween(200)) else fadeIn(tween(260)) + slideInHorizontally(tween(380)) { it / 4 },
                exit = if (settings.calm) fadeOut(tween(200)) else fadeOut(tween(200)) + slideOutHorizontally(tween(260)) { it / 4 },
            ) {
                CompositionLocalProvider(LocalActive provides (app.panel == Panel.Control)) { ControlCenter(app) }
            }
            (app.panel as? Panel.Menu)?.let { AppMenu(app, it.tile) }
        }
    }
}
