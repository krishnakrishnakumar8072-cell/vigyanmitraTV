package com.vigyanmitra.tv

import android.view.KeyEvent as Keys
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/** Last arrow pressed on the remote. A card leans in this direction when the focus arrives. */
class Travel {
    var x = 0f
    var y = 0f
    fun read(key: Int) {
        x = if (key == Keys.KEYCODE_DPAD_LEFT) -1f else if (key == Keys.KEYCODE_DPAD_RIGHT) 1f else 0f
        y = if (key == Keys.KEYCODE_DPAD_UP) -1f else if (key == Keys.KEYCODE_DPAD_DOWN) 1f else 0f
    }
}

val LocalTravel = staticCompositionLocalOf { Travel() }
val LocalCalm = staticCompositionLocalOf { false }
/** False for everything under an open panel, so that the focus cannot leave the panel. */
val LocalActive = staticCompositionLocalOf { true }

fun isOk(key: Int) = key == Keys.KEYCODE_DPAD_CENTER || key == Keys.KEYCODE_ENTER ||
    key == Keys.KEYCODE_NUMPAD_ENTER || key == Keys.KEYCODE_BUTTON_A

/** A tvOS-style card: it rises, leans towards the movement and a band of light crosses it. */
@Composable
fun FocusCard(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 18.dp,
    lift: Float = 1.12f,
    requester: FocusRequester? = null,
    onLongClick: (() -> Unit)? = null,
    onFocus: () -> Unit = {},
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val travel = LocalTravel.current
    val calm = LocalCalm.current
    val active = LocalActive.current
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onLongClick)
    var focused by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val leanX = remember { Animatable(0f) }
    val leanY = remember { Animatable(0f) }
    val sheen = remember { Animatable(1f) }
    val scale by animateFloatAsState(
        targetValue = if (!focused) 1f else if (pressed) 1f + (lift - 1f) * 0.4f else lift,
        animationSpec = if (calm) spring(1f, Spring.StiffnessHigh) else spring(0.68f, 380f),
        label = "lift",
    )
    val shape = RoundedCornerShape(radius)

    fun lean() {
        if (calm) return
        scope.launch {
            leanX.snapTo(travel.x * 11f)
            leanX.animateTo(0f, spring(0.42f, 130f))
        }
        scope.launch {
            leanY.snapTo(-travel.y * 9f)
            leanY.animateTo(0f, spring(0.42f, 130f))
        }
        scope.launch {
            sheen.snapTo(0f)
            sheen.animateTo(1f, spring(1f, 45f))
        }
    }

    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationY = leanX.value
                rotationX = leanY.value
                cameraDistance = 10f * density
                shadowElevation = ((scale - 1f) / (lift - 1f)).coerceIn(0f, 1f) * 26.dp.toPx()
                this.shape = shape
                clip = false
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                onClick { click(); true }
            }
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged {
                val now = it.isFocused
                if (now && !focused) {
                    lean()
                    onFocus()
                }
                if (!now) pressed = false
                focused = now
            }
            .onKeyEvent { e ->
                val k = e.nativeKeyEvent
                if (!isOk(k.keyCode)) return@onKeyEvent false
                if (k.action == Keys.ACTION_DOWN) {
                    if (k.repeatCount == 0) {
                        pressed = true
                        held = false
                    } else if (pressed && !held && k.eventTime - k.downTime > 500) {
                        hold?.let {
                            held = true
                            pressed = false
                            it()
                        }
                    }
                } else if (k.action == Keys.ACTION_UP && pressed) {
                    pressed = false
                    if (!held) click()
                }
                true
            }
            .focusable(enabled = active)
            .pointerInput(active) {
                if (active) detectTapGestures(onLongPress = { hold?.invoke() }, onTap = { click() })
            },
    ) {
        Box(
            Modifier
                .clip(shape)
                .drawWithContent {
                    drawContent()
                    if (focused) {
                        // The band of light, moving with the direction of the focus.
                        val p = if (travel.x < 0f) 1f - sheen.value else sheen.value
                        val middle = size.width * (-0.5f + 2f * p)
                        drawRect(
                            Brush.linearGradient(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.34f * (1f - sheen.value)),
                                1f to Color.Transparent,
                                start = Offset(middle - size.width * 0.4f, 0f),
                                end = Offset(middle + size.width * 0.4f, size.height),
                            ),
                        )
                        drawRect(
                            Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f), 0.5f to Color.Transparent),
                        )
                        rim(radius.toPx(), 0.9f)
                    }
                },
        ) { content(focused) }
    }
}

@Composable
fun Label(
    text: String,
    size: Int,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    weight: FontWeight = FontWeight.Medium,
    lines: Int = 1,
    align: TextAlign = TextAlign.Start,
    shadow: Boolean = false,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            lineHeight = (size * 1.25f).sp,
            fontWeight = weight,
            textAlign = align,
            shadow = if (shadow) Shadow(Color(0x99000000), Offset(0f, 2f), 10f) else null,
        ),
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}
