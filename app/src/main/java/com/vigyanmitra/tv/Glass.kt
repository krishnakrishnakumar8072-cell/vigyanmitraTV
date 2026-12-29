package com.vigyanmitra.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** One full-screen picture, with a small blurred copy that the glass looks through. */
class Scene(val sharp: ImageBitmap, val blurred: ImageBitmap)

/**
 * The picture behind everything. Glass surfaces draw the blurred copy at their own place on the screen, so they show
 * a true frosted view of what is behind them. This works on every Android version and costs one bitmap per surface.
 */
@Stable
class Backdrop {
    var scene by mutableStateOf<Scene?>(null)
        private set
    private var before by mutableStateOf<Scene?>(null)
    private val fade = Animatable(1f)

    suspend fun show(next: Scene, millis: Int) {
        if (next === scene) return
        before = scene
        fade.snapTo(if (before == null) 1f else 0f)
        scene = next
        fade.animateTo(1f, tween(millis))
        before = null
    }

    /** @param at place of the surface on the screen. @param zoom above 1 bends the picture like a thick lens. */
    fun draw(scope: DrawScope, at: Offset, screen: Size, blurred: Boolean, zoom: Float = 1f, alpha: Float = 1f) {
        val now = scene ?: return
        val old = before
        if (old != null) scope.cover(if (blurred) old.blurred else old.sharp, at, screen, zoom, alpha)
        scope.cover(if (blurred) now.blurred else now.sharp, at, screen, zoom, alpha * if (old == null) 1f else fade.value)
    }

    private fun DrawScope.cover(image: ImageBitmap, at: Offset, screen: Size, zoom: Float, alpha: Float) {
        if (screen.width <= 0f || alpha <= 0f) return
        val s = max(screen.width / image.width, screen.height / image.height)
        val w = image.width * s
        val h = image.height * s
        val middle = Offset(size.width / 2, size.height / 2)
        val left = (screen.width - w) / 2 - at.x
        val top = (screen.height - h) / 2 - at.y
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(
                (middle.x + (left - middle.x) * zoom).roundToInt(),
                (middle.y + (top - middle.y) * zoom).roundToInt(),
            ),
            dstSize = IntSize((w * zoom).roundToInt(), (h * zoom).roundToInt()),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }
}

val LocalBackdrop = staticCompositionLocalOf { Backdrop() }
val LocalScreen = staticCompositionLocalOf { Size.Zero }
/** High contrast: glass becomes nearly solid. */
val LocalContrast = staticCompositionLocalOf { false }

/** Liquid glass: frosted lens, soft inner light and a bright rim. */
@Composable
fun Modifier.liquidGlass(radius: Dp, bright: Float = 0f, dim: Float = 0f): Modifier {
    val backdrop = LocalBackdrop.current
    val screen = LocalScreen.current
    val contrast = LocalContrast.current
    var at by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { at = it.positionInRoot() }
        .clip(RoundedCornerShape(radius))
        .drawWithContent {
            backdrop.draw(this, at, screen, blurred = true, zoom = 1.05f)
            if (contrast) drawRect(Color(0xD90A0D16))
            drawRect(Color.Black.copy(alpha = 0.16f + dim))
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.20f + 0.22f * bright),
                    0.45f to Color.White.copy(alpha = 0.08f + 0.18f * bright),
                    1f to Color.White.copy(alpha = 0.12f + 0.18f * bright),
                ),
            )
            drawContent()
            rim(radius.toPx(), 0.55f + 0.4f * bright)
        }
}

/** Light that runs around the edge: strongest at the top left, and again at the bottom right. */
fun DrawScope.rim(radius: Float, light: Float) {
    val line = 1.dp.toPx()
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = light.coerceIn(0f, 1f)),
            0.35f to Color.White.copy(alpha = 0.10f),
            0.65f to Color.White.copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = light.coerceIn(0f, 1f) * 0.6f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(radius - line / 2),
        style = Stroke(line),
    )
}
