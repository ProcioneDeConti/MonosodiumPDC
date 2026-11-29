package one.proci.e621

import one.proci.e621.ui.screens.detail.bento.BentoCell
import one.proci.e621.ui.screens.detail.bento.BentoRow
import one.proci.e621.ui.screens.detail.bento.TileSpec
import one.proci.e621.ui.screens.detail.bento.TileWidth.Full
import one.proci.e621.ui.screens.detail.bento.TileWidth.Narrow
import one.proci.e621.ui.screens.detail.bento.TileWidth.Wide
import one.proci.e621.ui.screens.detail.bento.layoutBento
import org.junit.Assert.assertEquals
import org.junit.Test

class BentoLayoutTest {
    private fun row(vararg cells: Pair<String, Int>) = BentoRow(cells.map { BentoCell(it.first, it.second) })

    private val artist = TileSpec("artist", Wide)
    private val score = TileSpec("score", Narrow)
    private val favorites = TileSpec("favorites", Narrow)
    private val species = TileSpec("species", Wide)
    private val comments = TileSpec("comments", Wide)
    private val file = TileSpec("file", Narrow)
    private val pool = TileSpec("pool", Full)
    private val tags = TileSpec("tags", Full)
    private val more = TileSpec("more", Full)

    @Test
    fun everyTilePresent_zigZags() {
        val rows = layoutBento(listOf(artist, score, favorites, species, comments, file, pool, tags, more))
        assertEquals(
            listOf(
                row("artist" to 2, "score" to 1),
                row("favorites" to 1, "species" to 2),
                row("comments" to 2, "file" to 1),
                row("pool" to 3),
                row("tags" to 3),
                row("more" to 3),
            ),
            rows,
        )
    }

    @Test
    fun noSpecies_favoritesPairsWithComments() {
        val rows = layoutBento(listOf(artist, score, favorites, comments, file, more))
        assertEquals(
            listOf(
                row("artist" to 2, "score" to 1),
                row("favorites" to 1, "comments" to 2),
                row("file" to 3),
                row("more" to 3),
            ),
            rows,
        )
    }

    @Test
    fun noArtist_twoNarrowsCantShareARow() {
        val rows = layoutBento(listOf(score, favorites, species, more))
        assertEquals(
            listOf(
                row("score" to 3),
                // The first paired row, so wide goes on the left.
                row("species" to 2, "favorites" to 1),
                row("more" to 3),
            ),
            rows,
        )
    }

    @Test
    fun oddLeftover_beforeFullTile_goesFullWidthInPlace() {
        val rows = layoutBento(listOf(artist, score, comments, pool, file))
        assertEquals(
            listOf(
                row("artist" to 2, "score" to 1),
                row("comments" to 3),
                row("pool" to 3),
                row("file" to 3),
            ),
            rows,
        )
    }

    @Test
    fun onlyFull_oneRowEach() {
        assertEquals(
            listOf(row("pool" to 3), row("tags" to 3), row("more" to 3)),
            layoutBento(listOf(pool, tags, more)),
        )
    }

    @Test
    fun empty() {
        assertEquals(emptyList<BentoRow<String>>(), layoutBento(emptyList<TileSpec<String>>()))
    }
}
