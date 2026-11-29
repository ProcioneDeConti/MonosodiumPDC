package one.proci.e621.ui.screens.detail.bento

/** Width of a bento tile in a 3-column grid. */
enum class TileWidth(val span: Int) { Narrow(1), Wide(2), Full(3) }

data class TileSpec<K>(val kind: K, val width: TileWidth)

/** One cell of a laid-out row; [span] columns out of [BENTO_COLUMNS]. */
data class BentoCell<K>(val kind: K, val span: Int)

data class BentoRow<K>(val cells: List<BentoCell<K>>)

const val BENTO_COLUMNS = 3

/**
 * Lays tiles (already in priority order) out into rows, without reordering them:
 *
 * - A [TileWidth.Full] tile takes a row of its own.
 * - A wide and a narrow tile that are next to each other share a row. The wide one sits on the
 *   left in the 1st, 3rd, 5th... shared row and on the right in the 2nd, 4th..., a zig-zag.
 * - A wide or narrow tile with no partner next to it (another tile of the same width, a full tile
 *   or the end of the list comes first) takes a row of its own at full width.
 */
fun <K> layoutBento(tiles: List<TileSpec<K>>): List<BentoRow<K>> {
    val rows = mutableListOf<BentoRow<K>>()
    var pending: TileSpec<K>? = null
    var pairedRows = 0

    fun solo(tile: TileSpec<K>) {
        rows += BentoRow(listOf(BentoCell(tile.kind, BENTO_COLUMNS)))
    }

    for (tile in tiles) {
        val held = pending
        when {
            tile.width == TileWidth.Full -> {
                held?.let(::solo)
                pending = null
                solo(tile)
            }
            held == null -> pending = tile
            held.width == tile.width -> {
                solo(held)
                pending = tile
            }
            else -> {
                val wide = if (held.width == TileWidth.Wide) held else tile
                val narrow = if (held.width == TileWidth.Wide) tile else held
                val wideCell = BentoCell(wide.kind, TileWidth.Wide.span)
                val narrowCell = BentoCell(narrow.kind, TileWidth.Narrow.span)
                val wideLeft = pairedRows % 2 == 0
                rows += BentoRow(if (wideLeft) listOf(wideCell, narrowCell) else listOf(narrowCell, wideCell))
                pairedRows++
                pending = null
            }
        }
    }
    pending?.let(::solo)
    return rows
}
