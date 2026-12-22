package service

import entity.Blockade
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.LeaderboardEntry
import entity.Player
import entity.PlayerColor
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import entity.PlayerColor.WHITE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/**
 * Tests for the function [GameService.endGame].
 */
class EndGameTest {

    private val rootService = RootService()

    /** Remembers every ranking that the game end refresh was called with. */
    private val refreshable = TestRefreshable()

    /** The state of the running game. */
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState

    /**
     * Small helper that remembers the rankings of the game end refresh.
     */
    private class TestRefreshable : Refreshable {
        val rankings = mutableListOf<List<Player>>()

        override fun refreshAfterGameEnd(ranking: List<Player>) {
            rankings.add(ranking)
        }
    }

    /**
     * Starts a game without a board with three players and puts every figure on its own field.
     */
    private fun startGame() {
        rootService.gameService.startGame(listOf(RED, BLUE, WHITE))
        for ((row, color) in listOf(RED, BLUE, WHITE).withIndex()) {
            state.figurePositions[FigureId(color, 1)] = HexPosition(0, row)
        }
        rootService.gameService.addRefreshable(refreshable)
    }

    /**
     * Lets the figure of a player arrive in El Dorado after all figures that have arrived before.
     *
     * @param color The color of the player.
     */
    private fun arrive(color: PlayerColor) {
        state.figurePositions.remove(FigureId(color, 1))
        state.arrivedFigures.add(FigureId(color, 1))
    }

    /**
     * The only arrived player is the whole ranking, the refresh is called once and the game stays in the root service.
     */
    @Test
    fun testEndGameNotifiesWinner() {
        startGame()
        arrive(BLUE)

        rootService.gameService.endGame()

        assertEquals(1, refreshable.rankings.size)
        assertSame(state.players[1], refreshable.rankings.single().single())
        assertNotNull(rootService.currentGame)
    }

    /**
     * The ranking follows the rules one after the other: the most blockades first, then the highest number.
     * The order of arrival does not matter here, because blue arrived last.
     */
    @Test
    fun testEndGameRanksByBlockades() {
        startGame()
        arrive(RED)
        arrive(WHITE)
        arrive(BLUE)
        state.players[0].collectedBlockades.add(Blockade(2, "V1", boardBefore = 2))
        state.players[1].collectedBlockades.add(Blockade(3, "R1", boardBefore = 3))
        state.players[1].collectedBlockades.add(Blockade(4, "W1", boardBefore = 4))
        state.players[2].collectedBlockades.add(Blockade(5, "J2", boardBefore = 5))

        rootService.gameService.endGame()

        assertEquals(listOf(BLUE, WHITE, RED), refreshable.rankings.single().map { it.color })
    }

    /**
     * A player who did not arrive gets no place, even with the most blockades.
     */
    @Test
    fun testEndGameRanksOnlyArrivedPlayers() {
        startGame()
        arrive(RED)
        arrive(WHITE)
        state.players[1].collectedBlockades.add(Blockade(6, "R2", boardBefore = 5))

        rootService.gameService.endGame()

        assertEquals(listOf(RED, WHITE), refreshable.rankings.single().map { it.color })
    }

    /**
     * Without blockades the player who arrived first gets the better place, not the first one in the turn order.
     */
    @Test
    fun testEndGameRanksByArrival() {
        startGame()
        arrive(WHITE)
        arrive(BLUE)
        arrive(RED)

        rootService.gameService.endGame()

        assertEquals(listOf(WHITE, BLUE, RED), refreshable.rankings.single().map { it.color })
    }

    /**
     * The winner of the game gets one win in the leaderboard, the other players get none.
     */
    @Test
    fun testEndGameAddsWinToLeaderboard() {
        startGame()
        arrive(RED)
        arrive(WHITE)
        state.players[2].collectedBlockades.add(Blockade(1, "J1", boardBefore = 1))

        rootService.gameService.endGame()

        assertEquals(listOf(LeaderboardEntry("Weiß", 1)), rootService.leaderboardService.entries())
    }

    /**
     * As long as nobody has brought all figures to El Dorado, the game can not end.
     */
    @Test
    fun testEndGameWithoutArrivedPlayer() {
        startGame()

        assertFailsWith<IllegalStateException> { rootService.gameService.endGame() }
        assertEquals(0, refreshable.rankings.size)
    }

    /**
     * Without a running game there is nothing to end.
     */
    @Test
    fun testEndGameWithoutGame() {
        assertFailsWith<IllegalStateException> { rootService.gameService.endGame() }
    }
}
