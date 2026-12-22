package entity

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests the blockades a [Player] collects by crossing them first.
 */
class CollectedBlockadesTest {

    /** A blockade that lies between the boards 2 and 3. */
    private val blockade = Blockade(number = 5, fieldCode = "J2", boardBefore = 2)

    /**
     * Creates a player with an empty hand.
     *
     * @return A new local red player.
     */
    private fun createPlayer() = Player(PlayerColor.RED, PlayerType.LOCAL, emptyList())

    /**
     * A new player has not collected any blockade yet.
     */
    @Test
    fun testNewPlayerHasNoBlockades() {
        assertTrue(createPlayer().collectedBlockades.isEmpty())
    }

    /**
     * A blockade knows the connection it lies on: between [Blockade.boardBefore] and the next board.
     */
    @Test
    fun testBlockadeKnowsItsConnection() {
        assertEquals(5, blockade.number)
        assertEquals("J2", blockade.fieldCode)
        assertEquals(2, blockade.boardBefore)
    }

    /**
     * A cloned player has the same collected blockades, and collecting another blockade later
     * only changes the original player, so undo can go back to the old state.
     */
    @Test
    fun testCloneKeepsCollectedBlockadesApart() {
        val player = createPlayer()
        player.collectedBlockades.add(blockade)

        val clone = player.clone()
        player.collectedBlockades.add(Blockade(number = 1, fieldCode = "J1", boardBefore = 1))

        assertEquals(listOf(blockade), clone.collectedBlockades)
        assertEquals(2, player.collectedBlockades.size)
    }

    /**
     * A cloned game state copies the players with their collected blockades.
     */
    @Test
    fun testGameStateCloneCopiesCollectedBlockades() {
        val player = createPlayer()
        player.collectedBlockades.add(blockade)
        val state = GameState(
            players = listOf(player, Player(PlayerColor.BLUE, PlayerType.LOCAL, emptyList())),
            shopSlots = mutableListOf(),
            shopSupply = mutableListOf()
        )

        val clone = state.clone()

        assertEquals(listOf(blockade), clone.players[0].collectedBlockades)
        assertTrue(clone.players[1].collectedBlockades.isEmpty())
    }
}
