package service

import entity.Blockade
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.PlayerColor
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import entity.PlayerColor.YELLOW
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Tests how [GameService.findWinner] compares the players who have arrived in El Dorado.
 */
class FindWinnerTest {

    private val rootService = RootService()

    /** The state of the running game. */
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState

    /** The color of the winner, or null if there is none yet. */
    private val winner: PlayerColor? get() = rootService.gameService.findWinner()?.color

    /**
     * Starts a game without a board and puts all figures on fields, so nobody has arrived yet.
     * With two players everyone has two figures, otherwise one.
     *
     * @param colors The colors of the players.
     */
    private fun startGame(vararg colors: PlayerColor) {
        rootService.gameService.startGame(colors.toList())
        val figuresPerPlayer = if (colors.size == 2) 2 else 1
        for ((row, color) in colors.withIndex()) {
            for (number in 1..figuresPerPlayer) {
                state.figurePositions[FigureId(color, number)] = HexPosition(number, row)
            }
        }
    }

    /**
     * Lets a figure arrive in El Dorado after all figures that have arrived before.
     *
     * @param color The color of the figure.
     * @param number The number of the figure.
     */
    private fun arrive(color: PlayerColor, number: Int = 1) {
        state.figurePositions.remove(FigureId(color, number))
        state.arrivedFigures.add(FigureId(color, number))
    }

    /**
     * Gives a player blockades with the given numbers.
     *
     * @param color The color of the player.
     * @param numbers The numbers of the blockades.
     */
    private fun giveBlockades(color: PlayerColor, vararg numbers: Int) {
        state.players.first { it.color == color }.collectedBlockades
            .addAll(numbers.map { Blockade(it, "J1", boardBefore = 1) })
    }

    /**
     * As long as nobody has arrived, there is no winner, no matter how many blockades a player has.
     */
    @Test
    fun testNoWinnerBeforeAnyoneArrives() {
        startGame(RED, BLUE, YELLOW)
        giveBlockades(RED, 1, 2)

        assertNull(winner)
    }

    /**
     * A single arrived player wins, even if another player on the board has more blockades.
     */
    @Test
    fun testOnlyArrivedPlayerWins() {
        startGame(RED, BLUE, YELLOW)
        giveBlockades(RED, 5, 6)
        arrive(BLUE)

        assertEquals(BLUE, winner)
    }

    /**
     * The number of blockades decides first: two low blockades beat the highest one and the earlier arrival.
     */
    @Test
    fun testMostBlockadesWin() {
        startGame(RED, BLUE, YELLOW)
        giveBlockades(RED, 6)
        giveBlockades(BLUE, 1, 2)
        arrive(RED)
        arrive(BLUE)

        assertEquals(BLUE, winner)
    }

    /**
     * With the same number of blockades, the highest blockade number decides, not the order of arrival.
     */
    @Test
    fun testHighestBlockadeNumberBreaksTheTie() {
        startGame(RED, BLUE, YELLOW)
        giveBlockades(RED, 3, 4)
        giveBlockades(BLUE, 1, 5)
        arrive(RED)
        arrive(BLUE)

        assertEquals(BLUE, winner)
    }

    /**
     * If no arrived player has a blockade, the first one to arrive wins, not the first one in the turn order.
     */
    @Test
    fun testFirstArrivalWinsWithoutBlockades() {
        startGame(RED, BLUE, YELLOW)
        arrive(YELLOW)
        arrive(RED)
        arrive(BLUE)

        assertEquals(YELLOW, winner)
    }

    /**
     * With two players, a player has only arrived when both figures have.
     */
    @Test
    fun testTwoPlayersNeedBothFigures() {
        startGame(RED, BLUE)
        arrive(RED, 1)
        assertNull(winner)

        arrive(BLUE, 1)
        arrive(BLUE, 2)
        assertEquals(BLUE, winner)
    }

    /**
     * With two players and no blockades, the second figure tells who arrived first.
     */
    @Test
    fun testLastFigureDecidesWhoArrivedFirst() {
        startGame(RED, BLUE)
        arrive(RED, 1)
        arrive(BLUE, 1)
        arrive(BLUE, 2)
        arrive(RED, 2)

        assertEquals(BLUE, winner)
    }

    /**
     * Without a running game there is no winner to find.
     */
    @Test
    fun testNoGameIsAnError() {
        assertFailsWith<IllegalStateException> { rootService.gameService.findWinner() }
    }
}
