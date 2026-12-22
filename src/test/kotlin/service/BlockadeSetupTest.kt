package service

import entity.Blockade
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * Tests how [GameService.startGame] chooses the blockades for the board connections.
 */
class BlockadeSetupTest {

    /** The number and condition of the 6 blockades of the game box, as they are printed on the real blockades. */
    private val allBlockades = setOf(
        Pair(1, "J1"),
        Pair(2, "V1"),
        Pair(3, "R1"),
        Pair(4, "W1"),
        Pair(5, "J2"),
        Pair(6, "R2")
    )

    /**
     * Returns the number and condition of each blockade, without the connection it lies on.
     *
     * @param blockades The blockades of a game.
     *
     * @return The number and condition of each blockade, in the same order.
     */
    private fun printedOn(blockades: List<Blockade>): List<Pair<Int, String>> =
        blockades.map { Pair(it.number, it.fieldCode) }

    /**
     * Starts a two-player game without a board and the given number of blockades.
     *
     * @param blockadeCount How many blockades are placed.
     *
     * @return The [RootService] with the started game.
     */
    private fun startGame(blockadeCount: Int): RootService {
        val rootService = RootService()
        rootService.gameService.startGame(listOf(RED, BLUE), blockadeCount = blockadeCount)
        return rootService
    }

    /**
     * Returns the blockades of the running game.
     *
     * @param rootService The [RootService] with a started game.
     *
     * @return The blockades in the order of the board connections.
     */
    private fun blockadesOf(rootService: RootService): List<Blockade> =
        assertNotNull(rootService.currentGame).currentState.blockades

    /**
     * With 4 board connections, 4 different blockades of the game box are placed.
     */
    @Test
    fun testFourBlockadesAreChosenFromTheBox() {
        val blockades = blockadesOf(startGame(4))

        assertEquals(4, blockades.size)
        assertEquals(4, blockades.map { it.number }.distinct().size)
        assertTrue(allBlockades.containsAll(printedOn(blockades)))
    }

    /**
     * Every blockade lies on its own connection. The start board 0 has no blockade,
     * so the blockades lie between the boards 1 and 2, 2 and 3, 3 and 4, and 4 and 5.
     */
    @Test
    fun testEveryBlockadeLiesOnItsOwnConnection() {
        val blockades = blockadesOf(startGame(4))

        assertEquals(listOf(1, 2, 3, 4), blockades.map { it.boardBefore })
    }

    /**
     * When all 6 blockades are used, every blockade has the number and condition of the real blockade.
     */
    @Test
    fun testAllSixBlockadesHaveTheRightConditions() {
        val blockades = blockadesOf(startGame(6))

        assertEquals(allBlockades, printedOn(blockades).toSet())
    }

    /**
     * A game without board connections has no blockades, which is also the default.
     */
    @Test
    fun testNoBlockadesByDefault() {
        val rootService = RootService()
        rootService.gameService.startGame(listOf(RED, BLUE))

        assertTrue(blockadesOf(rootService).isEmpty())
    }

    /**
     * The blockades are shuffled, so not every game uses the same blockades in the same order.
     */
    @Test
    fun testBlockadesAreShuffled() {
        val orders = List(30) { blockadesOf(startGame(4)).map { it.number } }.toSet()

        assertTrue(orders.size > 1)
    }

    /**
     * There are only 6 blockades, so asking for more or for a negative number is not possible.
     */
    @Test
    fun testInvalidBlockadeCountIsRejected() {
        val gameService = RootService().gameService

        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, BLUE), blockadeCount = 7)
        }
        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, BLUE), blockadeCount = -1)
        }
    }

    /**
     * A cloned game state has its own list of blockades with the same content.
     */
    @Test
    fun testCloneCopiesTheBlockades() {
        val state = assertNotNull(startGame(4).currentGame).currentState

        val clone = state.clone()

        assertEquals(state.blockades, clone.blockades)
        assertNotSame(state.blockades, clone.blockades)
    }
}
