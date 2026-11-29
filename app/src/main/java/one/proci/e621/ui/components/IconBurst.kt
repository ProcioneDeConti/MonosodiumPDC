package one.proci.e621.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Immutable
private class BurstParticle(
    val angle: Float,
    val travel: Float,
    val size: Float,
    val spin: Float,
    val color: Color,
)

/**
 * A little celebratory splash: each time [trigger] changes to a new non-zero value, [count] copies
 * of [icon] fly out from the centre of this element, spin, and fade. Drawn over the element's own
 * content and outside its bounds, so put it *before* any clip in the modifier chain, and give the
 * element a zIndex if later siblings would otherwise paint over the particles.
 *
 * [rise] drifts every particle upward as it goes (thumbs float; stars just scatter).
 */
@Composable
fun Modifier.iconBurst(
    trigger: Int,
    icon: ImageVector,
    colors: List<Color>,
    count: Int = 10,
    particleSize: Dp = 14.dp,
    reach: Dp = 40.dp,
    rise: Dp = 0.dp,
): Modifier {
    val painter = rememberVectorPainter(icon)
    val progress = remember { Animatable(1f) }
    val density = LocalDensity.current
    val sizePx = with(density) { particleSize.toPx() }
    val reachPx = with(density) { reach.toPx() }
    val risePx = with(density) { rise.toPx() }
    val particles = remember(trigger, count, colors) {
        val random = Random(trigger * 7919 + count)
        List(count) { i ->
            BurstParticle(
                angle = (2 * PI * i / count).toFloat() + (random.nextFloat() - 0.5f) * 0.6f,
                travel = reachPx * (0.65f + random.nextFloat() * 0.5f),
                size = sizePx * (0.7f + random.nextFloat() * 0.6f),
                spin = (random.nextFloat() - 0.5f) * 360f,
                color = colors[random.nextInt(colors.size)],
            )
        }
    }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 750, easing = LinearEasing))
    }
    return drawWithContent {
        drawContent()
        val t = progress.value
        if (t >= 1f) return@drawWithContent
        // Fast out, then coasting: the burst pops and the particles drift to a stop.
        val out = 1f - (1f - t) * (1f - t) * (1f - t)
        val scale = if (t < 0.15f) t / 0.15f * 1.15f else 1.15f - 0.45f * (t - 0.15f) / 0.85f
        val alpha = if (t < 0.55f) 1f else 1f - (t - 0.55f) / 0.45f
        val start = size.minDimension * 0.3f
        val cx = size.width / 2f
        val cy = size.height / 2f
        particles.forEach { p ->
            val r = start + p.travel * out
            val s = p.size * scale
            val x = cx + cos(p.angle) * r - s / 2f
            val y = cy + sin(p.angle) * r - risePx * t - s / 2f
            translate(x, y) {
                rotate(p.spin * t, pivot = androidx.compose.ui.geometry.Offset(s / 2f, s / 2f)) {
                    with(painter) {
                        draw(Size(s, s), alpha = alpha.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(p.color))
                    }
                }
            }
        }
    }
}
