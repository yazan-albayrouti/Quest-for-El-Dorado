package entity

import org.junit.jupiter.api.Assertions.assertEquals
import kotlin.test.Test

class PlayerTest {

    /**
     * Tests the initialization and properties of a [Player] instance.
     * This test checks that the [Player] is correctly initialized with the specified color, type and cards
     * as well as the default value for coins.
     * It also verifies that the [Player]s properties for coins can be modified after initialization.
     */
    @Test
    fun testPlayerInitialization() {

        val card1 = Card(
            color = CardColor.WHITE,
            type = CardType.ADVENTURER
        )
        val cards = listOf(card1)

        val player = Player(
            color = PlayerColor.WHITE,
            type = PlayerType.LOCAL,
            cards = cards
        )

        assertEquals(PlayerColor.WHITE, player.color)
        assertEquals(PlayerType.LOCAL, player.type)
        assertEquals(1, player.cards.size)
        assertEquals(0.0, player.coins)

        player.coins++

        assertEquals(1.0, player.coins)
    }
}