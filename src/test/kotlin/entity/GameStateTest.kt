package entity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import kotlin.test.Test

class GameStateTest {


    /**
     * Tests the initialization and properties of a [GameState] instance.
     * This test checks that the [GameState] is correctly initialized with the specified list of players,
     * as well as the default value for currentPlayerIndex.
     * It also verifies that the [GameState]s properties for currentPlayerIndex can be modified after
     * initialization.
     */
    @Test
    fun testGameStateInitialization() {
        val card1 = Card(CardColor.BLUE, CardType.ADVENTURER)
        val card2 = Card(CardColor.GREEN, CardType.ADVENTURER)
        val cards1 = listOf(card1, card2)
        val cards2 = listOf(card2, card1)

        val player1 = Player(PlayerColor.WHITE, PlayerType.LOCAL, cards1)
        val player2 = Player(PlayerColor.RED, PlayerType.REMOTE, cards2)

        val gameState = GameState(listOf(player1, player2), shopSlots = mutableListOf(), shopSupply = mutableListOf())

        assertEquals(2, gameState.players.size)
        assertEquals(0, gameState.currentPlayerIndex)
        assertEquals(player1, gameState.currentPlayer)
        assertTrue(gameState.shopSlots.isEmpty())
        assertTrue(gameState.shopSupply.isEmpty())

        gameState.currentPlayerIndex++

        assertEquals(1, gameState.currentPlayerIndex)
        assertEquals(player2, gameState.currentPlayer)
    }

    /**
     * Tests the `nextPlayer` method of the [GameState] class.
     * This test checks that the method correctly sets the current player to the next player.
     */
    @Test
    fun testNextPlayer() {
        val card1 = Card(CardColor.BLUE, CardType.ADVENTURER)
        val card2 = Card(CardColor.GREEN, CardType.ADVENTURER)
        val cards1 = listOf(card1, card2)
        val cards2 = listOf(card2, card1)

        val player1 = Player(PlayerColor.WHITE, PlayerType.LOCAL, cards1)
        val player2 = Player(PlayerColor.RED, PlayerType.REMOTE, cards2)

        val gameState = GameState(listOf(player1, player2), shopSlots = mutableListOf(), shopSupply = mutableListOf())

        assertEquals(player1, gameState.currentPlayer)

        gameState.nextPlayer()

        assertEquals(player2, gameState.currentPlayer)

        gameState.nextPlayer()

        assertEquals(player1, gameState.currentPlayer)
    }
}