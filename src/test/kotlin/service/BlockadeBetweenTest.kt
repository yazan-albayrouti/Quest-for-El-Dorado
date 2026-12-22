package service

import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Tests how [GameService.blockadeBetween] finds the blockade that lies between two neighbouring fields.
 *
 * The test board is one row of fields. From left to right they belong to the start board 0,
 * the board 1 (two fields), the board 2 and the board 3. The start fields lie in another row on the start board.
 * With 2 blockades, the first lies between the boards 1 and 2 and the second between the boards 2 and 3.
 */
class BlockadeBetweenTest {

    private val startBoardField = HexPosition(0, 0)
    private val firstFieldOfBoard1 = HexPosition(1, 0)
    private val lastFieldOfBoard1 = HexPosition(2, 0)
    private val fieldOfBoard2 = HexPosition(3, 0)
    private val fieldOfBoard3 = HexPosition(4, 0)

    /** The start fields lie two rows below the track, so they touch none of its fields. */
    private val startFields = List(4) { HexPosition(it, 2) }

    private val boardFields =
        listOf(startBoardField, firstFieldOfBoard1, lastFieldOfBoard1, fieldOfBoard2, fieldOfBoard3)
            .associateWith { "J1" } + startFields.associateWith { "S1" }

    private val boardTiles = mapOf(
        startBoardField to 0,
        firstFieldOfBoard1 to 1,
        lastFieldOfBoard1 to 1,
        fieldOfBoard2 to 2,
        fieldOfBoard3 to 3
    ) + startFields.associateWith { 0 }

    /**
     * Starts a two-player game on the test board with 2 blockades.
     *
     * @return The [RootService] with the started game.
     */
    private fun startGame(): RootService {
        val rootService = RootService()
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = boardFields,
            startPositions = startFields,
            blockadeCount = 2,
            boardTiles = boardTiles
        )
        return rootService
    }

    /**
     * A step from the board 1 to the board 2 crosses the first blockade, and the way back crosses it as well.
     */
    @Test
    fun testStepBetweenTwoBoardsCrossesTheirBlockade() {
        val gameService = startGame().gameService

        val forward = assertNotNull(gameService.blockadeBetween(lastFieldOfBoard1, fieldOfBoard2))
        val backward = assertNotNull(gameService.blockadeBetween(fieldOfBoard2, lastFieldOfBoard1))

        assertEquals(1, forward.boardBefore)
        assertEquals(forward, backward)
    }

    /**
     * Each connection has its own blockade: the step from the board 2 to the board 3 crosses the second one.
     */
    @Test
    fun testEachConnectionHasItsOwnBlockade() {
        val gameService = startGame().gameService

        val blockade = assertNotNull(gameService.blockadeBetween(fieldOfBoard2, fieldOfBoard3))

        assertEquals(2, blockade.boardBefore)
    }

    /**
     * There is no blockade between the start board and the first terrain board, inside a board,
     * or between two fields that are not neighbours.
     */
    @Test
    fun testOtherStepsCrossNoBlockade() {
        val gameService = startGame().gameService

        assertNull(gameService.blockadeBetween(startBoardField, firstFieldOfBoard1))
        assertNull(gameService.blockadeBetween(firstFieldOfBoard1, lastFieldOfBoard1))
        assertNull(gameService.blockadeBetween(firstFieldOfBoard1, fieldOfBoard2))
    }

    /**
     * When the blockade has left the board, the step between the boards crosses no blockade anymore.
     */
    @Test
    fun testRemovedBlockadeNoLongerBlocks() {
        val rootService = startGame()
        val state = assertNotNull(rootService.currentGame).currentState

        state.blockades.removeAll { it.boardBefore == 1 }

        assertNull(rootService.gameService.blockadeBetween(lastFieldOfBoard1, fieldOfBoard2))
    }

    /**
     * Without a running game there is no board to look at.
     */
    @Test
    fun testNoGameIsAnError() {
        assertFailsWith<IllegalStateException> {
            RootService().gameService.blockadeBetween(lastFieldOfBoard1, fieldOfBoard2)
        }
    }

    /**
     * The boards can only name fields that are on the board.
     */
    @Test
    fun testBoardOfUnknownFieldIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            RootService().gameService.startGame(
                playerColors = listOf(RED, BLUE),
                boardFields = boardFields,
                startPositions = startFields,
                boardTiles = boardTiles + (HexPosition(9, 9) to 1)
            )
        }
    }
}
