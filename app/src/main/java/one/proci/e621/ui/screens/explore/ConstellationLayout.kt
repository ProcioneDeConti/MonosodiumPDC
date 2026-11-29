package one.proci.e621.ui.screens.explore

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** A star to place. [radius] is in the same (dp-like) world units as the result. */
data class LayoutNode(val name: String, val radius: Float)

/** A spring between two stars that wants them [length] apart, centre to centre. */
data class LayoutEdge(val a: String, val b: String, val length: Float)

/**
 * Small deterministic force-directed pass: a spring per edge, repulsion between every pair, a
 * hard no-overlap push, and a weak pull toward the origin.
 *
 * Stars already in [previous] are **pinned**: they never move, so growing the sky can't reshuffle
 * it under the user's finger. New stars start one rest-length out from the star they're linked to
 * (at a hash-seeded angle) and settle around it. The same input always gives the same output.
 */
fun layoutConstellation(
    nodes: List<LayoutNode>,
    edges: List<LayoutEdge>,
    previous: Map<String, Offset>,
    iterations: Int = 200,
    minGap: Float = 6f,
): Map<String, Offset> {
    if (nodes.isEmpty()) return emptyMap()
    val index = HashMap<String, Int>(nodes.size * 2)
    nodes.forEachIndexed { i, n -> index[n.name] = i }
    val n = nodes.size
    val xs = FloatArray(n)
    val ys = FloatArray(n)
    val pinned = BooleanArray(n)
    val radius = FloatArray(n) { nodes[it].radius }
    val placed = BooleanArray(n)

    nodes.forEachIndexed { i, node ->
        previous[node.name]?.let {
            xs[i] = it.x; ys[i] = it.y; pinned[i] = true; placed[i] = true
        }
    }
    val validEdges = edges.mapNotNull { e ->
        val a = index[e.a] ?: return@mapNotNull null
        val b = index[e.b] ?: return@mapNotNull null
        if (a == b) null else Triple(a, b, e.length)
    }

    // Seed positions: breadth-first out from whatever is already placed, so each new star starts
    // next to its anchor. A graph with nothing placed starts its first star at the origin.
    if (placed.none { it }) placed[0] = true
    var progress = true
    while (progress) {
        progress = false
        for ((a, b, len) in validEdges) {
            val (from, to) = when {
                placed[a] && !placed[b] -> a to b
                placed[b] && !placed[a] -> b to a
                else -> continue
            }
            val angle = angleFor(nodes[to].name)
            xs[to] = xs[from] + cos(angle) * len
            ys[to] = ys[from] + sin(angle) * len
            placed[to] = true
            progress = true
        }
    }
    // Stars with no link to anything placed: a loose ring around the origin.
    for (i in 0 until n) if (!placed[i]) {
        val angle = angleFor(nodes[i].name)
        val r = 160f + (hash(nodes[i].name) and 0x3f)
        xs[i] = cos(angle) * r; ys[i] = sin(angle) * r
        placed[i] = true
    }
    if (pinned.all { it }) return nodes.associate { it.name to Offset(xs[index[it.name]!!], ys[index[it.name]!!]) }

    val fx = FloatArray(n)
    val fy = FloatArray(n)
    for (step in 0 until iterations) {
        val cooling = 1f - step.toFloat() / iterations
        fx.fill(0f); fy.fill(0f)
        // Pairwise repulsion + overlap push.
        for (i in 0 until n) for (j in i + 1 until n) {
            if (pinned[i] && pinned[j]) continue
            var dx = xs[j] - xs[i]
            var dy = ys[j] - ys[i]
            var d2 = dx * dx + dy * dy
            if (d2 < 0.01f) {
                // Coincident: nudge apart along a name-seeded direction.
                val ang = angleFor(nodes[i].name + nodes[j].name)
                dx = cos(ang); dy = sin(ang); d2 = 1f
            }
            val d = sqrt(d2)
            val ux = dx / d
            val uy = dy / d
            var push = REPULSION / d2
            val clear = radius[i] + radius[j] + minGap
            if (d < clear) push += (clear - d) * 0.5f
            fx[i] -= ux * push; fy[i] -= uy * push
            fx[j] += ux * push; fy[j] += uy * push
        }
        for ((a, b, len) in validEdges) {
            val dx = xs[b] - xs[a]
            val dy = ys[b] - ys[a]
            val d = max(sqrt(dx * dx + dy * dy), 0.1f)
            val pull = (d - len) * SPRING
            val ux = dx / d
            val uy = dy / d
            fx[a] += ux * pull; fy[a] += uy * pull
            fx[b] -= ux * pull; fy[b] -= uy * pull
        }
        for (i in 0 until n) {
            if (pinned[i]) continue
            fx[i] -= xs[i] * CENTRE_PULL
            fy[i] -= ys[i] * CENTRE_PULL
            val limit = MAX_STEP * cooling + 0.5f
            val m = sqrt(fx[i] * fx[i] + fy[i] * fy[i])
            val scale = if (m > limit) limit / m else 1f
            xs[i] += fx[i] * scale
            ys[i] += fy[i] * scale
        }
    }
    resolveOverlaps(n, xs, ys, radius, pinned, minGap)
    return nodes.associate { node -> index[node.name]!!.let { node.name to Offset(xs[it], ys[it]) } }
}

/** A few rounds of pure collision separation so the final sky has no overlapping stars. */
private fun resolveOverlaps(n: Int, xs: FloatArray, ys: FloatArray, r: FloatArray, pinned: BooleanArray, gap: Float) {
    repeat(60) {
        var moved = false
        for (i in 0 until n) for (j in i + 1 until n) {
            if (pinned[i] && pinned[j]) continue
            var dx = xs[j] - xs[i]
            var dy = ys[j] - ys[i]
            var d = sqrt(dx * dx + dy * dy)
            val clear = r[i] + r[j] + gap
            if (d >= clear) continue
            if (d < 0.01f) { dx = 1f; dy = 0f; d = 1f }
            val overlap = clear - d + 0.01f
            val ux = dx / d
            val uy = dy / d
            when {
                pinned[i] -> { xs[j] += ux * overlap; ys[j] += uy * overlap }
                pinned[j] -> { xs[i] -= ux * overlap; ys[i] -= uy * overlap }
                else -> {
                    xs[i] -= ux * overlap / 2; ys[i] -= uy * overlap / 2
                    xs[j] += ux * overlap / 2; ys[j] += uy * overlap / 2
                }
            }
            moved = true
        }
        if (!moved) return
    }
}

/** Stable per-name hash (String.hashCode is stable on the JVM, but spread it a little). */
internal fun hash(s: String): Int {
    var h = s.hashCode()
    h = h xor (h ushr 16)
    h *= 0x45d9f3b
    h = h xor (h ushr 16)
    return h and 0x7fffffff
}

private fun angleFor(name: String): Float = (hash(name) % 3600) / 3600f * (2f * Math.PI.toFloat())

private const val REPULSION = 900f
private const val SPRING = 0.06f
private const val CENTRE_PULL = 0.002f
private const val MAX_STEP = 14f
