package one.proci.e621.ui.screens.explore

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A star's entrance: it springs out from [from] (its parent's spot, world units) to its layout position. */
class Appear(val from: Offset, val progress: Animatable<Float, AnimationVector1D>)

/** A star that just left the sky, kept long enough to fade out where it was. */
class Leaving(val node: StarNode, val progress: Animatable<Float, AnimationVector1D>)

/**
 * Everything that moves in the sky. Diffing each new [ExploreState] against the last one gives
 * the entrances, exits, link draw-ins/retracts and select pops; [clock] drives twinkle and drift.
 * The canvas reads all of it in its draw lambda, so motion redraws without recomposing.
 *
 * With [reduced] (system animator scale 0) everything snaps: no clock, no springs.
 */
@Stable
class ConstellationMotion(val reduced: Boolean, private val scope: CoroutineScope) {
    val clock = mutableLongStateOf(0L)
    val appear = mutableStateMapOf<String, Appear>()
    val leaving = mutableStateMapOf<String, Leaving>()
    val links = mutableStateMapOf<Pair<String, String>, Animatable<Float, AnimationVector1D>>()
    val pops = mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()
    /** 0 → 1 as a picked star floats forward to the front of the sky. */
    val lift = mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()

    private var last: ExploreState? = null
    private var lastPlaced: Map<String, StarNode> = emptyMap()
    private var lastSelected: Set<String> = emptySet()

    fun sync(state: ExploreState) {
        if (state === last) return
        val previous = last
        last = state
        if (previous == null || previous.generation != state.generation) {
            appear.clear(); leaving.clear(); links.clear(); pops.clear(); lift.clear()
            lastPlaced = emptyMap(); lastSelected = emptySet()
        }

        val placed = state.nodes.filterValues { it.position.isSpecified }

        // Entrances, staggered in the order the stars were born.
        val arrivals = placed.values.filter { it.name !in appear }.sortedBy { it.born }
        arrivals.forEachIndexed { i, node ->
            leaving.remove(node.name)
            val parent = node.weights.maxByOrNull { it.value }?.key?.let { placed[it] ?: lastPlaced[it] }
            val from = parent?.position ?: node.position
            val anim = Animatable(if (reduced) 1f else 0f)
            appear[node.name] = Appear(from, anim)
            if (!reduced) scope.launch {
                delay(STAGGER_MS * i.coerceAtMost(MAX_STAGGERED))
                anim.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
            }
        }

        // Exits: fade where they stood.
        for ((name, node) in lastPlaced) {
            if (name in state.nodes) continue
            appear.remove(name)
            pops.remove(name)
            if (reduced) continue
            val anim = Animatable(1f)
            leaving[name] = Leaving(node, anim)
            scope.launch {
                anim.animateTo(0f, tween(EXIT_MS))
                if (leaving[name]?.progress === anim) leaving.remove(name)
            }
        }

        // Links draw in from the earlier pick toward the new one, and retract when dropped.
        val wanted = state.links.toSet()
        for (link in wanted) {
            val anim = links.getOrPut(link) { Animatable(if (reduced) 1f else 0f) }
            // targetValue guards against restarting an in-flight draw-in on every unrelated state change.
            if (!reduced && anim.targetValue != 1f) scope.launch {
                anim.animateTo(1f, tween(LINK_IN_MS, easing = FastOutSlowInEasing))
            }
        }
        for ((link, anim) in links.toMap()) {
            if (link in wanted) continue
            if (reduced) { links.remove(link); continue }
            if (anim.targetValue == 0f && anim.isRunning) continue
            scope.launch {
                anim.animateTo(0f, tween(LINK_OUT_MS, easing = FastOutSlowInEasing))
                if (link !in (last?.links?.toSet() ?: emptySet())) links.remove(link)
            }
        }

        // Select pop + sparkle burst.
        val selected = state.nodes.values.filter { it.selection == Selection.SELECTED }.mapTo(HashSet()) { it.name }
        if (!reduced) for (name in selected - lastSelected) {
            val anim = Animatable(0f)
            pops[name] = anim
            scope.launch {
                anim.animateTo(1f, tween(POP_MS, easing = LinearEasing))
                if (pops[name] === anim) pops.remove(name)
            }
        }
        for (name in lastSelected - selected) pops.remove(name)

        // Picked stars float to the front; dropped ones sink back to their own depth.
        for (name in selected - lastSelected) {
            val anim = lift.getOrPut(name) { Animatable(if (reduced) 1f else 0f) }
            if (reduced) scope.launch { anim.snapTo(1f) } else scope.launch {
                anim.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessVeryLow))
            }
        }
        for (name in lastSelected - selected) {
            val anim = lift[name] ?: continue
            if (reduced || name !in state.nodes) { lift.remove(name); continue }
            scope.launch {
                anim.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow))
                if (anim.targetValue == 0f && lift[name] === anim) lift.remove(name)
            }
        }

        lastPlaced = placed
        lastSelected = selected
    }

    /** Brightness wobble in [0, 1] for [name] at [timeMs]: each star has its own 2.5–5 s period. */
    fun twinkle(name: String, timeMs: Long): Float {
        if (reduced) return 0.5f
        val h = hash(name)
        val period = 2500f + (h % 2500)
        val phase = (h ushr 8) % 1000 / 1000f * 2f * PI.toFloat()
        return 0.5f + 0.5f * sin(timeMs / period * 2f * PI.toFloat() + phase)
    }

    /** This star's depth in −1 (far) … 1 (near): its own seeded depth, lifted toward the front when picked. */
    fun depthOf(node: StarNode): Float {
        if (node.isHub) return 0f
        val own = (hash(node.name + "#z") % 2000) / 1000f - 1f
        val home = own * 0.85f
        val l = lift[node.name]?.value ?: 0f
        return home + (1f - home) * l
    }

    /** The whole sky's slow perspective sway (radians), a 28 s back-and-forth. */
    fun sway(timeMs: Long): Float =
        if (reduced) 0f else SWAY_RAD * sin(timeMs / SWAY_PERIOD_MS * 2f * PI.toFloat())

    /** Tiny Lissajous hang (in dp, ±[DRIFT_DP]) so the stars float rather than freeze. */
    fun drift(name: String, timeMs: Long): Offset {
        if (reduced) return Offset.Zero
        val h = hash(name + "~")
        val px = 8000f + (h % 6000)
        val py = 8000f + ((h ushr 12) % 6000)
        val phase = (h ushr 4) % 628 / 100f
        val t = timeMs * 2f * PI.toFloat()
        return Offset(sin(t / px + phase), cos(t / py + phase * 1.7f)) * DRIFT_DP
    }

    companion object {
        const val DRIFT_DP = 3f
        private const val SWAY_RAD = 0.09f
        private const val SWAY_PERIOD_MS = 28000f
        private const val STAGGER_MS = 30L
        private const val MAX_STAGGERED = 24
        private const val EXIT_MS = 360
        private const val LINK_IN_MS = 560
        private const val LINK_OUT_MS = 320
        const val POP_MS = 680
    }
}

/** True when the system animator duration scale is 0 ("Remove animations"). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
fun rememberConstellationMotion(state: ExploreState, reduced: Boolean = rememberReducedMotion()): ConstellationMotion {
    val scope = rememberCoroutineScope()
    val motion = remember(reduced) { ConstellationMotion(reduced, scope) }
    // Applied before this frame draws, so a new star never flashes at full size first.
    SideEffect { motion.sync(state) }
    LaunchedEffect(motion) {
        if (motion.reduced) return@LaunchedEffect
        while (true) withInfiniteAnimationFrameMillis { motion.clock.longValue = it }
    }
    return motion
}
