package com.vigyanmitra.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Digits = FontFamily(Font(R.font.flip))
private val Settle = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val W = 176
private const val H = 240

/** Full-screen flip clock. The TV stays awake while it is open. */
@Composable
fun ClockScreen(app: AppState) {
    val now = rememberNow()
    val view = LocalView.current
    val focus = remember { FocusRequester() }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val digits = now.text(if (app.settings.h24) "HHmm" else "hhmm")
    // Moves a little every minute, so that no line stays on the same spot of the screen.
    val minute = now.time / 60_000
    val shiftX = ((minute % 5) - 2).toInt() * 6
    val shiftY = ((minute % 3) - 1).toInt() * 8
    Box(
        Modifier.fillMaxSize().focusRequester(focus)
            .onKeyEvent { e ->
                val k = e.nativeKeyEvent
                if (isOk(k.keyCode)) {
                    if (k.action == android.view.KeyEvent.ACTION_UP) app.screen = Screen.Home
                    true
                } else false
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.offset(shiftX.dp, shiftY.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Label(now.text(if (app.settings.h24) "EEEE, d MMMM" else "EEEE, d MMMM   a"), 24, shadow = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FlipDigit(digits[0], app.settings.calm)
                FlipDigit(digits[1], app.settings.calm)
                Column(verticalArrangement = Arrangement.spacedBy(48.dp)) {
                    repeat(2) { Box(Modifier.size(17.dp).background(Color.White, CircleShape)) }
                }
                FlipDigit(digits[2], app.settings.calm)
                FlipDigit(digits[3], app.settings.calm)
            }
        }
    }
    FocusFirst(focus)
}

/** One digit. When it changes, its upper half falls down like the page of a book. */
@Composable
private fun FlipDigit(value: Char, calm: Boolean) {
    var old by remember { mutableStateOf(value) }
    var new by remember { mutableStateOf(value) }
    val turn = remember { Animatable(1f) }
    LaunchedEffect(value) {
        if (value == new) return@LaunchedEffect
        old = new
        turn.snapTo(0f)
        new = value
        turn.animateTo(1f, tween(if (calm) 1 else 560, easing = LinearEasing))
    }
    Box(Modifier.size(W.dp, H.dp)) {
        Half(new, top = true)
        Half(old, top = false)
        val falling = turn.value < 0.45f
        if (falling) Half(old, top = true) { val k = turn.value / 0.45f; -90f * k * k }
        else Half(new, top = false) { 90f * (1f - Settle.transform(((turn.value - 0.45f) / 0.55f).coerceIn(0f, 1f))) }
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(Color(0xB3000000)))
    }
}

@Composable
private fun Half(digit: Char, top: Boolean, angle: () -> Float = { 0f }) {
    val shape = if (top) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    val colors = if (top) listOf(Color(0xFF303848), Color(0xFF1C222F)) else listOf(Color(0xFF262D3C), Color(0xFF141924))
    Box(
        Modifier
            .size(W.dp, (H / 2).dp)
            .offset(y = if (top) 0.dp else (H / 2).dp)
            .graphicsLayer {
                rotationX = angle()
                transformOrigin = TransformOrigin(0.5f, if (top) 1f else 0f)
                cameraDistance = 14f * density
            }
            .clip(shape)
            .background(Brush.verticalGradient(colors))
            .drawWithContent {
                drawContent()
                val dark = kotlin.math.abs(angle()) / 90f * 0.4f
                if (dark > 0f) drawRect(Color.Black.copy(alpha = dark.coerceAtMost(1f)))
            },
    ) {
        Box(
            Modifier.fillMaxWidth()
                .wrapContentHeight(if (top) Alignment.Top else Alignment.Bottom, unbounded = true)
                .height(H.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(digit.toString(), style = TextStyle(color = Color(0xFFF7F9FC), fontSize = 200.sp, fontFamily = Digits))
        }
    }
}
