package com.jonas.maomovie

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * Cursor virtual leve para Android TV: quando ligado, o D-pad move um ponto na
 * tela e o botão central injeta um toque no ponto atual (via dispatchTouchEvent
 * no decorView). O modo é opt-in e fica desligado no player — quando desligado
 * nenhum evento de tecla é consumido, preservando foco/scroll nativos.
 */
@Composable
fun TvCursorHost(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { findActivity(context) }
    val density = LocalDensity.current
    val stepPx = remember(density) { with(density) { 64.dp.toPx() } }

    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var windowOrigin by remember { mutableStateOf(Offset.Zero) }
    var cursor by remember { mutableStateOf(Offset.Zero) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(enabled, bounds) {
        if (!enabled) {
            initialized = false
        } else if (!initialized && bounds.width > 0 && bounds.height > 0) {
            cursor = Offset(bounds.width / 2f, bounds.height / 2f)
            initialized = true
        }
    }

    fun clampMove(dx: Float, dy: Float) {
        val maxX = (bounds.width - 1).coerceAtLeast(1).toFloat()
        val maxY = (bounds.height - 1).coerceAtLeast(1).toFloat()
        cursor = Offset(
            (cursor.x + dx).coerceIn(0f, maxX),
            (cursor.y + dy).coerceIn(0f, maxY),
        )
    }

    fun tapAtCursor() {
        val view = activity?.window?.decorView ?: return
        val x = windowOrigin.x + cursor.x
        val y = windowOrigin.y + cursor.y
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(now, now + 60L, MotionEvent.ACTION_UP, x, y, 0)
        runCatching {
            view.dispatchTouchEvent(down)
            view.dispatchTouchEvent(up)
        }
        down.recycle()
        up.recycle()
        DebugLog.d("Cursor", "tap x=${x.roundToInt()} y=${y.roundToInt()}")
    }

    fun handleKey(event: KeyEvent): Boolean {
        if (!enabled) return false
        val key = event.key
        val isMove = key == Key.DirectionUp || key == Key.DirectionDown ||
            key == Key.DirectionLeft || key == Key.DirectionRight
        val isClick = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
        if (!isMove && !isClick) return false
        if (event.type == KeyEventType.KeyDown) {
            when (key) {
                Key.DirectionUp -> clampMove(0f, -stepPx)
                Key.DirectionDown -> clampMove(0f, stepPx)
                Key.DirectionLeft -> clampMove(-stepPx, 0f)
                Key.DirectionRight -> clampMove(stepPx, 0f)
                else -> if (event.nativeKeyEvent.repeatCount == 0) tapAtCursor()
            }
        }
        return true
    }

    val keyModifier = if (enabled) {
        Modifier.onPreviewKeyEvent { event -> handleKey(event) }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(keyModifier)
            .onSizeChanged { bounds = it }
            .onGloballyPositioned { coords ->
                windowOrigin = coords.localToWindow(Offset.Zero)
            },
    ) {
        content()
        if (enabled) {
            val radiusDp = 11.dp
            val radiusPx = with(density) { radiusDp.toPx() }
            Canvas(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (cursor.x - radiusPx).roundToInt(),
                            (cursor.y - radiusPx).roundToInt(),
                        )
                    }
                    .size(radiusDp * 2)
                    .zIndex(100f),
            ) {
                val r = size.minDimension / 2f
                drawCircle(Color.Black, radius = r)
                drawCircle(Color.White, radius = r - 2f)
                drawCircle(Color(0xFF9D4EDD), radius = r - 6f)
            }
        }
    }
}

private fun findActivity(context: Context): Activity? {
    var ctx: Context? = context
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
