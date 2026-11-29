package one.proci.e621

import one.proci.e621.ui.screens.detail.tileReveal
import org.junit.Assert.assertEquals
import org.junit.Test

class TileRevealTest {
    @Test
    fun hiddenWhenCollapsed() {
        for (i in 0..30) assertEquals(0f, tileReveal(0f, i), 0f)
    }

    @Test
    fun everyTileFullyShownWhenOpen() {
        // The delay cap keeps even long posts' last tiles from stopping part-way.
        for (i in 0..30) assertEquals(1f, tileReveal(1f, i), 1e-6f)
    }

    @Test
    fun laterTilesLagEarlierOnes() {
        val p = 0.5f
        for (i in 0..9) {
            assert(tileReveal(p, i) >= tileReveal(p, i + 1)) { "tile $i should be at least as revealed as ${i + 1}" }
        }
        assert(tileReveal(p, 0) > tileReveal(p, 9))
    }
}
