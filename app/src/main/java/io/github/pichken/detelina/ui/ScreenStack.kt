package io.github.pichken.detelina.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Shows the screen on top. The one below it stays alive, so that it is there at once while swiping
 * back. It is only drawn when it can be seen.
 */
@Composable
fun ScreenStack(model: MainModel, look: Look, effects: Boolean) {
    val stack = model.stack
    val top = stack.lastOrNull()
    BackHandler(enabled = top != null) { model.back() }

    // The screen below stays alive, so its text field would keep the keyboard open
    val focus = LocalFocusManager.current
    LaunchedEffect(top?.key) { focus.clearFocus() }

    Box(Modifier.fillMaxSize()) {
        if (stack.size <= 1) {
            Box(Modifier.fillMaxSize().covered(top)) { HomeView(model) }
        }
        for (screen in stack.takeLast(2)) {
            key(screen.key) { Layer(model, screen, if (screen === top) null else top, look, effects) }
        }
    }
}

/** For a screen with [above] on top of it: not drawn unless that moves, and not read out loud. */
private fun Modifier.covered(above: Screen?): Modifier =
    if (above == null) this else clearAndSetSemantics {}.graphicsLayer {
        alpha = if (above.away > 0f || above.seeThrough) 1f else 0f
    }

@Composable
private fun Layer(model: MainModel, screen: Screen, above: Screen?, look: Look, effects: Boolean) {
    val scope = rememberCoroutineScope()
    val leaving = model.leaving === screen
    LaunchedEffect(leaving) {
        val zooms = screen.seeThrough
        if (leaving) {
            if (zooms) animateZoom(screen.away, 1f) { screen.away = it }
            else animate(screen.away, 1f, animationSpec = tween(180)) { value, _ -> screen.away = value }
            model.pop(screen)
        } else if (screen.away > 0f) {
            if (zooms) animateZoom(screen.away, 0f) { screen.away = it }
            else animate(screen.away, 0f, animationSpec = tween(220)) { value, _ -> screen.away = value }
        }
    }

    // The pages of the viewer use the same swipe
    val swipes = above == null && !leaving && !(screen is GalleryScreen && screen.openNo != null)
    Box(
        Modifier.fillMaxSize()
            // Always there, also to keep touches away from the screen below
            .pointerInput(screen, swipes) {
                if (!swipes) {
                    awaitPointerEventScope { while (true) awaitPointerEvent() }
                }
                val velocity = VelocityTracker()
                fun release(back: Boolean) {
                    if (back) model.back() else scope.launch {
                        animate(screen.away, 0f) { value, _ -> screen.away = value }
                    }
                }
                detectHorizontalDragGestures(
                    onDragStart = { velocity.resetTracking() },
                    onDragEnd = {
                        val speed = velocity.calculateVelocity().x
                        val flung = speed > 900.dp.toPx() && screen.away > 0.03f
                        release(flung || screen.away > 0.35f && speed > -300.dp.toPx())
                    },
                    onDragCancel = { release(false) },
                ) { change, amount ->
                    velocity.addPosition(change.uptimeMillis, change.position)
                    screen.away = (screen.away + amount / size.width).coerceIn(0f, 1f)
                    if (screen.away > 0f) change.consume()
                }
            }
            .covered(above)
            .graphicsLayer {
                // The viewer moves by itself
                if (!screen.seeThrough) translationX = screen.away * size.width
            }
            .background(if (screen.seeThrough) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        if (effects && !screen.seeThrough) Backdrop(look, Modifier.fillMaxSize())
        val active = above == null
        when (screen) {
            is CatalogScreen -> CatalogView(model, screen, active)
            is ThreadScreen -> ThreadView(model, screen, active)
            is GalleryScreen -> GalleryView(model, screen, active)
            else -> Unit
        }
    }
}
