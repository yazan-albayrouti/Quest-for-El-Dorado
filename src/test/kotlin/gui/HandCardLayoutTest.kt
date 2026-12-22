package gui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests that [HandCardLayout] finds good places for every number of hand cards.
 * The area and the cards have the same sizes as in the shop.
 */
class HandCardLayoutTest {

    private val layout = HandCardLayout(
        x = 1192, y = 44, width = 336, height = 422, cardWidth = 143, cardHeight = 200
    )

    /**
     * Sorts the places of the cards into rows.
     *
     * @param count The number of hand cards.
     *
     * @return The places in every row from top to bottom.
     */
    private fun rowsOf(count: Int): List<List<CardPlace>> = layout.arrange(count).groupBy { it.y }.values.toList()

    /** Without cards there are no places. */
    @Test
    fun testNoCards() {
        assertTrue(layout.arrange(0).isEmpty())
    }

    /** Up to 4 cards have their full size. */
    @Test
    fun testUpToFourCardsHaveTheirFullSize() {
        for (count in 1..4) {
            assertTrue(layout.arrange(count).all { it.width == 143 && it.height == 200 }, "$count cards")
        }
    }

    /** Every usual number of cards has its own arrangement in rows. */
    @Test
    fun testEveryNumberHasItsOwnArrangement() {
        val expected = listOf(
            listOf(1), listOf(2), listOf(2, 1), listOf(2, 2), listOf(3, 2), listOf(3, 3),
            listOf(2, 3, 2), listOf(3, 2, 3), listOf(3, 3, 3), listOf(3, 4, 3), listOf(4, 3, 4), listOf(4, 4, 4)
        )

        for ((index, rows) in expected.withIndex()) {
            assertEquals(rows, rowsOf(index + 1).map { it.size }, "${index + 1} cards")
        }
    }

    /** Every row and the whole arrangement lie in the middle of the area. */
    @Test
    fun testEverythingIsCentered() {
        for (count in 1..MANY_CARDS) {
            val rows = rowsOf(count)
            for (row in rows) {
                val middle = (row.first().x + row.last().x + row.last().width) / 2.0
                assertEquals(1192 + 336 / 2.0, middle, 1.0, "$count cards")
            }
            val middle = (rows.first()[0].y + rows.last()[0].y + rows.last()[0].height) / 2.0
            assertEquals(44 + 422 / 2.0, middle, 1.0, "$count cards")
        }
    }

    /** Every number of cards stays inside the area, so the coins and the buttons below are never covered. */
    @Test
    fun testAllCardsStayInsideTheArea() {
        for (count in 1..MANY_CARDS) {
            val places = layout.arrange(count)

            assertEquals(count, places.size)
            for (place in places) {
                assertTrue(place.x >= 1192 && place.x + place.width <= 1192 + 336, "$count cards: $place")
                assertTrue(place.y >= 44 && place.y + place.height <= 44 + 422, "$count cards: $place")
            }
        }
    }

    /** No card covers another one, so every card can be seen and clicked completely. */
    @Test
    fun testCardsNeverOverlap() {
        for (count in 1..MANY_CARDS) {
            val places = layout.arrange(count)
            for ((index, first) in places.withIndex()) {
                for (second in places.drop(index + 1)) {
                    val apart = first.x + first.width < second.x || second.x + second.width < first.x ||
                        first.y + first.height < second.y || second.y + second.height < first.y
                    assertTrue(apart, "$count cards: $first and $second")
                }
            }
        }
    }

    /** More cards never make the cards bigger, and even many cards can still be recognized. */
    @Test
    fun testCardsShrinkOnlyAsMuchAsNeeded() {
        val widths = (1..MANY_CARDS).map { layout.arrange(it).first().width }

        assertEquals(widths.sortedDescending(), widths)
        assertTrue(widths[7] >= 85, "8 cards are ${widths[7]} wide")
        assertTrue(widths.last() >= 50, "$MANY_CARDS cards are ${widths.last()} wide")
    }

    /** Values that are used in the tests. */
    private companion object {
        /** More hand cards than a player can ever have in practice. */
        const val MANY_CARDS = 24
    }
}
