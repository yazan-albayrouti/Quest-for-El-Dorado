package service

import entity.Blockade
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Tests [ActionCardService.nativeTargets].
 *
 * The test board is one row: the first red figure stands in the middle, with a field on one side
 * and a blockade with a field behind it on the other side. The other figures start far away in another row.
 */
class NativeTargetsTest {

    private val start = HexPosition(1, 0)
    private val next = HexPosition(0, 0)
    private val behind = HexPosition(2, 0)
    private val otherStarts = List(3) { HexPosition(2 * it, 4) }

    private val redFigure = FigureId(RED, 1)
    private val secondRedFigure = FigureId(RED, 2)
    private val blueFigure = FigureId(BLUE, 1)

    private val rootService = RootService()
    private val service = rootService.actionCardService
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState

    /** Starts a game with the given codes for the field next to the figure and the field behind the blockade. */
    private fun startGame(nextCode: String = "J1", behindCode: String = "J1") {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = (otherStarts + start).associateWith { "J1" } + mapOf(next to nextCode, behind to behindCode),
            startPositions = listOf(start) + otherStarts,
            blockadeCount = 1,
            boardTiles = mapOf(next to 1, start to 1, behind to 2)
        )
        state.blockades.clear()
        state.blockades.add(Blockade(number = 6, fieldCode = "R2", boardBefore = 1))
    }

    /** The free neighbour and the field behind the blockade can be chosen, for one figure or for all. */
    @Test
    fun testFreeFieldAndBlockade() {
        startGame()

        assertEquals(setOf(next, behind), service.nativeTargets(redFigure))
        assertEquals(setOf(next, behind), service.nativeTargets())
        assertTrue(service.nativeTargets(secondRedFigure).isEmpty())
    }

    /** It does not matter what a field costs, also rubble and base camps can be chosen. */
    @Test
    fun testCostDoesNotMatter() {
        for (code in listOf("J5", "W3", "V4", "R3", "C3", "Z1")) {
            startGame(nextCode = code)

            assertEquals(setOf(next, behind), service.nativeTargets(redFigure), code)
        }
    }

    /** Mountains and El Dorado itself are no targets, also not a mountain behind the blockade. */
    @Test
    fun testForbiddenFields() {
        for (code in listOf("M", "E")) {
            startGame(nextCode = code)
            assertEquals(setOf(behind), service.nativeTargets(redFigure), code)
        }

        startGame(behindCode = "M")
        assertEquals(setOf(next), service.nativeTargets(redFigure))
    }

    /** A field with a figure, also an own one, is no target. */
    @Test
    fun testOccupiedField() {
        for (figure in listOf(blueFigure, secondRedFigure)) {
            startGame()
            state.figurePositions[figure] = next

            assertEquals(setOf(behind), service.nativeTargets(redFigure))
        }
    }

    /** The figures of the other players have no targets. */
    @Test
    fun testFigureOfAnotherPlayer() {
        startGame()
        state.figurePositions[redFigure] = otherStarts[0]
        state.figurePositions[blueFigure] = start

        assertTrue(service.nativeTargets(blueFigure).isEmpty())
        assertTrue(service.nativeTargets().isEmpty())
    }

    /** Without a running game there are no targets. */
    @Test
    fun testNeedsARunningGame() {
        assertTrue(service.nativeTargets().isEmpty())
    }
}
