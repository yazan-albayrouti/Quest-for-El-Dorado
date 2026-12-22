package gui

/**
 * The place of one hand card in the shop.
 *
 * @property x The left edge of the card.
 * @property y The upper edge of the card.
 * @property width The width of the card.
 * @property height The height of the card.
 */
internal data class CardPlace(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Arranges the hand cards in the shop so that any number of cards fits into the same area.
 *
 * Every number of cards has its own arrangement in rows, see [ARRANGEMENTS]. The cards never overlap.
 * They have their full size as long as possible and only become as small as needed.
 * Every row and the whole arrangement are centered in the area.
 *
 * @property x The left edge of the area.
 * @property y The upper edge of the area.
 * @property width The width of the area.
 * @property height The height of the area.
 * @property cardWidth The full width of a card.
 * @property cardHeight The full height of a card.
 */
internal class HandCardLayout(
    private val x: Int,
    private val y: Int,
    private val width: Int,
    private val height: Int,
    private val cardWidth: Int,
    private val cardHeight: Int
) {

    /**
     * Finds the places of all cards, row by row from left to right.
     *
     * @param count The number of hand cards.
     *
     * @return One place for every card, an empty list without cards.
     */
    fun arrange(count: Int): List<CardPlace> {
        val rows = rowsFor(count)
        if (rows.isEmpty()) return emptyList()

        val columns = rows.max()
        val scale = minOf(
            1.0,
            (width - MIN_GAP * (columns + 1)).toDouble() / (columns * cardWidth),
            (height - MIN_GAP * (rows.size + 1)).toDouble() / (rows.size * cardHeight)
        )
        val placeWidth = (cardWidth * scale).toInt()
        val placeHeight = (cardHeight * scale).toInt()
        val gapX = minOf(MAX_GAP, (width - columns * placeWidth) / (columns + 1))
        val gapY = minOf(MAX_GAP, (height - rows.size * placeHeight) / (rows.size + 1))

        val top = y + (height - rows.size * placeHeight - (rows.size - 1) * gapY) / 2
        return rows.flatMapIndexed { row, cards ->
            val left = x + (width - cards * placeWidth - (cards - 1) * gapX) / 2
            List(cards) { column ->
                CardPlace(
                    left + column * (placeWidth + gapX), top + row * (placeHeight + gapY), placeWidth, placeHeight
                )
            }
        }
    }

    /**
     * Finds out how many cards lie in each row.
     *
     * @param count The number of hand cards.
     *
     * @return The number of cards in every row from top to bottom.
     */
    private fun rowsFor(count: Int): List<Int> {
        if (count < ARRANGEMENTS.size) return ARRANGEMENTS[count]

        // so many cards are very rare: rows of 5, the last row holds the rest
        return List((count + LONG_ROW - 1) / LONG_ROW) { row -> minOf(LONG_ROW, count - row * LONG_ROW) }
    }

    /** The arrangements and the space between the cards. */
    private companion object {
        /** The number of cards in each row for 0, 1, 2 and up to 12 hand cards. */
        val ARRANGEMENTS = listOf(
            emptyList(),
            listOf(1),
            listOf(2),
            listOf(2, 1),
            listOf(2, 2),
            listOf(3, 2),
            listOf(3, 3),
            listOf(2, 3, 2),
            listOf(3, 2, 3),
            listOf(3, 3, 3),
            listOf(3, 4, 3),
            listOf(4, 3, 4),
            listOf(4, 4, 4)
        )

        /** The number of cards in a row if there are more cards than in the [ARRANGEMENTS]. */
        const val LONG_ROW = 5

        /** The smallest and the biggest space between two cards. */
        const val MIN_GAP = 7
        const val MAX_GAP = 14
    }
}
