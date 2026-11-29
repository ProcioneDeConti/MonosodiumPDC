package one.proci.e621

import androidx.compose.ui.geometry.Offset
import one.proci.e621.ui.screens.explore.LayoutEdge
import one.proci.e621.ui.screens.explore.LayoutNode
import one.proci.e621.ui.screens.explore.layoutConstellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ConstellationLayoutTest {

    private fun ring(count: Int): Pair<List<LayoutNode>, List<LayoutEdge>> {
        val nodes = listOf(LayoutNode("seed", 16f)) + (1..count).map { LayoutNode("tag$it", 4f + it % 9) }
        val edges = (1..count).map { LayoutEdge("seed", "tag$it", 80f + it * 6f) }
        return nodes to edges
    }

    @Test fun emptyGraph() {
        assertEquals(emptyMap<String, Offset>(), layoutConstellation(emptyList(), emptyList(), emptyMap()))
    }

    @Test fun singleNodeSitsAtOrigin() {
        val out = layoutConstellation(listOf(LayoutNode("a", 10f)), emptyList(), emptyMap())
        assertEquals(1, out.size)
        assertTrue(hypot(out.getValue("a").x, out.getValue("a").y) < 1f)
    }

    @Test fun sameInputSameOutput() {
        val (nodes, edges) = ring(20)
        val pin = mapOf("seed" to Offset.Zero)
        assertEquals(layoutConstellation(nodes, edges, pin), layoutConstellation(nodes, edges, pin))
    }

    @Test fun pinnedStarsNeverMove() {
        val (nodes, edges) = ring(20)
        val first = layoutConstellation(nodes, edges, mapOf("seed" to Offset.Zero))
        // Grow the sky off tag3 and lay out again with everything from round one pinned.
        val grown = nodes + (1..15).map { LayoutNode("new$it", 5f) }
        val grownEdges = edges + (1..15).map { LayoutEdge("tag3", "new$it", 90f) }
        val second = layoutConstellation(grown, grownEdges, first)
        first.forEach { (name, pos) -> assertEquals(pos, second.getValue(name)) }
        assertEquals(grown.size, second.size)
    }

    @Test fun noOverlapsAboveMinimumGap() {
        val (nodes, edges) = ring(40)
        val gap = 6f
        val out = layoutConstellation(nodes, edges, mapOf("seed" to Offset.Zero), minGap = gap)
        val r = nodes.associate { it.name to it.radius }
        val names = out.keys.toList()
        for (i in names.indices) for (j in i + 1 until names.size) {
            val a = out.getValue(names[i])
            val b = out.getValue(names[j])
            val d = hypot(a.x - b.x, a.y - b.y)
            assertTrue("${names[i]}/${names[j]} overlap: $d", d >= r.getValue(names[i]) + r.getValue(names[j]) + gap - 0.05f)
        }
    }

    @Test fun strongerLinksSitCloser() {
        val nodes = listOf(LayoutNode("seed", 16f), LayoutNode("near", 6f), LayoutNode("far", 6f))
        val edges = listOf(LayoutEdge("seed", "near", 70f), LayoutEdge("seed", "far", 240f))
        val out = layoutConstellation(nodes, edges, mapOf("seed" to Offset.Zero))
        val near = out.getValue("near").getDistance()
        val far = out.getValue("far").getDistance()
        assertTrue("near=$near far=$far", near < far)
    }
}
