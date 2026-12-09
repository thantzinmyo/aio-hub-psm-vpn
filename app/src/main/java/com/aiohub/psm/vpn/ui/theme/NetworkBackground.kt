package com.aiohub.psm.vpn.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated "network" background (v1.2.0): gold particles drifting
 * slowly across the screen, joined by thin lines when they are close —
 * the constellation / network effect the user asked for, in the app's
 * own gold / black colours (NOT the blue of the reference video he
 * showed). It sits behind the gradient, very subtle (low alpha), so
 * text stays crisp and readable — "ကြည်လင်ပြတ်သားရမယ်" (clear/sharp).
 *
 * Performance: ~40 particles, ~30 fps, and only this Canvas
 * recomposes each frame — the screen content above it never does.
 * The animation pauses when the app goes to the background (lifecycle
 * aware) so it costs no battery while the user is elsewhere.
 */
private data class Particle(
    var x: Float, var y: Float, // normalised 0..1 across the screen
    var vx: Float, var vy: Float, // drift per frame (normalised)
    val r: Float // radius in px
)

@Composable
fun NetworkCanvas(darkTheme: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val dotPx = with(density) { 2.4.dp.toPx() }
    val linkDistPx = with(density) { 110.dp.toPx() }
    val dotColor = if (darkTheme) Gold else GoldDeep
    val lineColor = if (darkTheme) Gold else GoldDeep

    // One stable particle field per composition (not per frame).
    val particles = remember {
        val rnd = Random(System.nanoTime())
        List(42) {
            Particle(
                x = rnd.nextFloat(), y = rnd.nextFloat(),
                vx = (rnd.nextFloat() - 0.5f) * 0.0009f,
                vy = (rnd.nextFloat() - 0.5f) * 0.0009f,
                r = dotPx * (0.7f + rnd.nextFloat() * 0.7f)
            )
        }
    }

    // Pause the animation when the app is in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = event == Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        while (true) {
            delay(33) // ~30 fps — smooth enough for a slow drift
            for (p in particles) {
                p.x += p.vx
                p.y += p.vy
                if (p.x < 0f) { p.x = 0f; p.vx = -p.vx }
                if (p.x > 1f) { p.x = 1f; p.vx = -p.vx }
                if (p.y < 0f) { p.y = 0f; p.vy = -p.vy }
                if (p.y > 1f) { p.y = 1f; p.vy = -p.vy }
            }
            tick++
        }
    }

    Canvas(modifier = modifier) {
        // Reading `tick` here makes this Canvas redraw every frame;
        // it also drives a gentle shimmer on the dots.
        val shimmer = 0.45f + 0.07f * sin(tick * 0.06f)
        val w = size.width
        val h = size.height
        // Lines first (behind the dots).
        for (i in particles.indices) {
            for (j in i + 1 until particles.size) {
                val a = particles[i]
                val b = particles[j]
                val dx = (a.x - b.x) * w
                val dy = (a.y - b.y) * h
                val d = hypot(dx, dy)
                if (d < linkDistPx) {
                    val alpha = (1f - d / linkDistPx) * 0.16f
                    drawLine(
                        color = lineColor.copy(alpha = alpha),
                        start = Offset(a.x * w, a.y * h),
                        end = Offset(b.x * w, b.y * h),
                        strokeWidth = 1f
                    )
                }
            }
        }
        // Dots on top — crisp, not blurred.
        for (p in particles) {
            drawCircle(
                color = dotColor.copy(alpha = shimmer),
                radius = p.r,
                center = Offset(p.x * w, p.y * h)
            )
        }
    }
}
