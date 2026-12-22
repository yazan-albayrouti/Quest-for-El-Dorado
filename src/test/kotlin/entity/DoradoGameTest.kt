package entity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import kotlin.test.Test

class DoradoGameTest {


    /**
     * Tests the initialization and properties of a [DoradoGame] instance.
     * This test checks that the [DoradoGame] is correctly initialized with the
     * specified [GameState], and that the undo and redo stacks are empty upon initialization.
     */
    @Test
    fun testDoradoGameInitialization() {
        val card1 = Card(CardColor.BLUE, CardType.ADVENTURER)
        val card2 = Card(CardColor.GREEN, CardType.ADVENTURER)
        val cards1 = listOf(card1, card2)
        val cards2 = listOf(card2, card1)

        val player1 = Player(PlayerColor.WHITE, PlayerType.LOCAL, cards1)
        val player2 = Player(PlayerColor.RED, PlayerType.REMOTE, cards2)

        val gameState = GameState(listOf(player1, player2), shopSlots = mutableListOf(), shopSupply = mutableListOf())
        val doradoGame = DoradoGame(gameState)

        assertEquals(gameState, doradoGame.currentState)
        assertTrue(doradoGame.redoStack.isEmpty())
        assertTrue(doradoGame.undoStack.isEmpty())
    }
}