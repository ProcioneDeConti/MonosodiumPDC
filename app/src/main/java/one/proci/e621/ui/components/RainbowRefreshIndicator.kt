@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package one.proci.e621.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/** Distinct flag-style ROYGBIV stripes - shared with the easter egg card in ui/screens/grid/EasterEgg.kt. */
val RainbowStripeColors = listOf(
    Color(0xFFFF0000), Color(0xFFFF7F00), Color(0xFFFFFF00), Color(0xFF00FF00),
    Color(0xFF00BFFF), Color(0xFF4B0082), Color(0xFF8F00FF),
)

/** Alpha of the rainbow-tinted track behind the wavy line indicators. */
private const val TrackAlpha = 0.22f

/**
 * Hard-edged colour stops putting each of the seven [RainbowStripeColors] in its own equal slice,
 * so gradients built from them read as distinct bands, not a blend.
 */
private val RainbowBandStops: Array<Pair<Float, Color>> = RainbowStripeColors.flatMapIndexed { i, c ->
    val n = RainbowStripeColors.size.toFloat()
    listOf(i / n to c, (i + 1) / n to c)
}.toTypedArray()

/**
 * Recolours whatever the content draws (an opaque white Material indicator) with [brush]: the
 * content renders into its own offscreen layer, then [brush] is painted SrcIn so it only shows
 * where the content is, keeping the content's alpha (anti-aliasing, faint tracks).
 */
private fun Modifier.rainbowTint(draw: DrawScope.() -> Unit) =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            draw()
        }

/**
 * Replaces Material3's default pull-to-refresh indicator, whose visibility is coupled to the drag
 * gesture's own settle animation and can occasionally stay on screen if [isRefreshing] flips back
 * to false before that animation finishes (most noticeable on very fast responses). This one is
 * driven directly by [isRefreshing], so it always hides the instant a refresh completes - while
 * still popping down from above like the platform indicator, holding a rainbow [RainbowSpinner].
 */
@Composable
fun RainbowRefreshIndicator(isRefreshing: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = isRefreshing,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
        ) {
            RainbowSpinner(modifier = Modifier.size(48.dp))
        }
    }
}

/**
 * The app's standard indeterminate spinner: Material 3 Expressive's [LoadingIndicator] (a shape
 * that morphs through the expressive polygon set while spinning), painted with seven ROYGBIV
 * wedges from [RainbowStripeColors] that slowly turn against the shape's own rotation.
 */
@Composable
fun RainbowSpinner(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "rainbowSpinner")
    val rotation by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(animation = tween(3200, easing = LinearEasing)),
        label = "rainbowSpinnerWedges",
    )
    val brush = remember { Brush.sweepGradient(*RainbowBandStops) }
    LoadingIndicator(
        color = Color.White,
        modifier = modifier.rainbowTint {
            // A circle reaching the corners, so the rotated wedges always cover the whole layer.
            rotate(rotation) {
                drawCircle(
                    brush = brush,
                    radius = hypot(size.width, size.height) / 2f,
                    blendMode = BlendMode.SrcIn,
                )
            }
        },
    )
}

/**
 * The app's loading stripe, on Material 3 Expressive's [LinearWavyProgressIndicator]. The stroke
 * is capped at the indicator's height, so thin bars (3-4dp) draw flat and taller ones (8dp+) wave.
 * Indeterminate (no [progress]): ROYGBIV bands, each [bandWidth] wide, repeating along the line
 * and sliding steadily right. Determinate: the seven bands span the full width as a fixed
 * red-to-violet meter, revealed up to the current fraction. Either way the track is a faint
 * version of the same rainbow.
 */
@Composable
fun RainbowLinearIndicator(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    bandWidth: Dp = 24.dp,
) {
    BoxWithConstraints(modifier) {
        // Callers set an explicit height (or none, taking the Material default); a merely bounded
        // max height is the parent's, not ours.
        val height = if (constraints.hasFixedHeight) maxHeight else WavyProgressIndicatorDefaults.LinearContainerHeight
        val width = if (constraints.hasBoundedWidth) maxWidth else WavyProgressIndicatorDefaults.LinearContainerWidth
        val stroke = with(LocalDensity.current) { Stroke(width = minOf(4.dp, height).toPx(), cap = StrokeCap.Round) }
        val indicatorModifier = Modifier.size(width, height)
        val track = Color.White.copy(alpha = TrackAlpha)
        if (progress != null) {
            val meter = remember { Brush.horizontalGradient(*RainbowBandStops) }
            LinearWavyProgressIndicator(
                progress = progress,
                color = Color.White,
                trackColor = track,
                stroke = stroke,
                trackStroke = stroke,
                // No gap or end dot: against the faint rainbow track they read as breaks in the line.
                gapSize = 0.dp,
                stopSize = 0.dp,
                modifier = indicatorModifier.rainbowTint {
                    drawRect(brush = meter, blendMode = BlendMode.SrcIn)
                },
            )
        } else {
            val transition = rememberInfiniteTransition(label = "rainbowLinear")
            val phase by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(animation = tween(1200, easing = LinearEasing)),
                label = "rainbowLinearPhase",
            )
            LinearWavyProgressIndicator(
                color = Color.White,
                trackColor = track,
                stroke = stroke,
                trackStroke = stroke,
                gapSize = 0.dp,
                modifier = indicatorModifier.rainbowTint {
                    // One repeating hard-stop gradient rather than a rect per band: separate rects
                    // leave anti-aliased seams where the white underneath shows through.
                    val period = bandWidth.toPx() * RainbowStripeColors.size
                    val start = phase * period
                    drawRect(
                        brush = Brush.horizontalGradient(
                            *RainbowBandStops,
                            startX = start,
                            endX = start + period,
                            tileMode = TileMode.Repeated,
                        ),
                        blendMode = BlendMode.SrcIn,
                    )
                },
            )
        }
    }
}
