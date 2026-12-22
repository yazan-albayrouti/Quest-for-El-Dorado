package entity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import kotlin.test.Test

class CardTest {


    /**
     * Tests the initialization of a [Card] instance.
     * This test checks that the [Card] is correctly initialized with the specified color, strength,
     * price and isOneTime.
     */
    @Test
    fun testCardInitialization() {
        val card = Card(
            color = CardColor.WHITE,
            type = CardType.ADVENTURER,
            strength = 2,
            price = 3,
            isOneTime = false
        )

        assertEquals(CardColor.WHITE, card.color)
        assertEquals(CardType.ADVENTURER, card.type)
        assertEquals(2, card.strength)
        assertEquals(3, card.price)
        assertFalse(card.isOneTime)
    }
}