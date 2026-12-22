package service

import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import entity.PlayerColor.WHITE
import entity.PlayerColor.YELLOW
import entity.PlayerType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Tests for the function [GameService.startGame].
 */
class StartGameTest {

    private val starts = List(4) { HexPosition(it, 0) }
    private val startFields = starts.withIndex().associate { (index, position) -> position to "S${index + 1}" }
    private val redFigure = FigureId(RED, 1)

    /**
     * Small helper that counts how often the start game refresh was called.
     */
    private class TestRefreshable : Refreshable {
        var startGameCalls = 0

        /** Counts the new games published by the service. */
        override fun refreshAfterStartGame() {
            startGameCalls++
        }
    }

    /**
     * Starting a game with 2 players creates both players in the right order with the right deck.
     */
    @Test
    fun testStartGameWithTwoPlayers() {
        val rootService = RootService()
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)

        rootService.gameService.startGame(
            listOf(RED, BLUE),
            listOf(PlayerType.LOCAL, PlayerType.BOT)
        )

        val game = assertNotNull(rootService.currentGame)
        val players = game.currentState.players
        assertEquals(2, players.size)
        assertEquals(RED, players[0].color)
        assertEquals(PlayerType.LOCAL, players[0].type)
        assertEquals(BLUE, players[1].color)
        assertEquals(PlayerType.BOT, players[1].type)
        assertEquals(0, game.currentState.currentPlayerIndex)
        assertEquals(1, refreshable.startGameCalls)
    }

    /** Gives each of the two players exactly two figures of their own color. */
    @Test
    fun testAssignsTwoFiguresOfEachPlayerColor() {
        val rootService = RootService()
        assertNull(rootService.currentGame)

        rootService.gameService.startGame(listOf(RED, BLUE), List(2) { PlayerType.LOCAL }, startFields, starts)

        val state = assertNotNull(rootService.currentGame).currentState
        val figuresByColor = state.figurePositions.keys.groupingBy { it.color }.eachCount()
        assertEquals(state.players.associate { it.color to 2 }, figuresByColor)
    }

    /** Assigns four distinct positions using S1 and S3 for the first player and S2 and S4 for the second. */
    @Test
    fun testAssignsTheNumberedTwoPlayerStartFieldsInTurnOrder() {
        val rootService = RootService()
        val colors = listOf(WHITE, YELLOW)
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)
        assertNull(rootService.currentGame)

        rootService.gameService.startGame(colors, boardFields = startFields, startPositions = starts)

        val state = assertNotNull(rootService.currentGame).currentState
        assertEquals(colors, state.players.map { it.color })
        assertTrue(state.players.all { it.type == PlayerType.LOCAL })
        assertEquals(WHITE, state.currentPlayer.color)
        assertEquals(
            mapOf(
                FigureId(WHITE, 1) to starts[0], FigureId(YELLOW, 1) to starts[1],
                FigureId(WHITE, 2) to starts[2], FigureId(YELLOW, 2) to starts[3]
            ),
            state.figurePositions
        )
        assertEquals(1, refreshable.startGameCalls)
    }

    /** Places one figure per player on S1 to S3 and leaves S4 free in a three-player game. */
    @Test
    fun testPlacesOneFigurePerPlayerWithThreePlayers() {
        val rootService = RootService()
        val colors = listOf(RED, BLUE, WHITE)
        assertNull(rootService.currentGame)

        rootService.gameService.startGame(colors, List(3) { PlayerType.LOCAL }, startFields, starts)

        val state = assertNotNull(rootService.currentGame).currentState
        assertEquals(colors.map { FigureId(it, 1) }.zip(starts.take(3)).toMap(), state.figurePositions)
    }

    /** Places one figure per player on S1 to S4 in a four-player game. */
    @Test
    fun testPlacesOneFigurePerPlayerWithFourPlayers() {
        val rootService = RootService()
        val colors = listOf(RED, BLUE, WHITE, YELLOW)
        assertNull(rootService.currentGame)

        rootService.gameService.startGame(colors, List(4) { PlayerType.LOCAL }, startFields, starts)

        val state = assertNotNull(rootService.currentGame).currentState
        assertEquals(colors.map { FigureId(it, 1) }.zip(starts).toMap(), state.figurePositions)
    }

    /** A two-player board setup with just three start fields cannot replace the running game. */
    @Test
    fun testRejectsMissingFourthStartField() {
        assertInvalidStart(startFields, starts.take(3))
    }

    /** The two figures of a player cannot share a start field. */
    @Test
    fun testRejectsSharedStartField() {
        assertInvalidStart(startFields, starts.take(3) + starts[1])
    }

    /** Even the last start position must refer to an existing board field. */
    @Test
    fun testRejectsStartFieldOutsideTheBoard() {
        assertInvalidStart(startFields - starts.last(), starts)
    }

    /** A mountain cannot serve as the second figure's start field. */
    @Test
    fun testRejectsMountainAsStartField() {
        assertInvalidStart(startFields + (starts.last() to "M"), starts)
    }

    /** A goal cannot serve as the second figure's start field. */
    @Test
    fun testRejectsGoalAsStartField() {
        assertInvalidStart(startFields + (starts.last() to "Z"), starts)
    }

    /** Starting a fresh game restores the arrived figure to its original field and resets the history. */
    @Test
    fun testRestoresAllFiguresAndClearsArrivalsOnRestart() {
        val rootService = RootService()
        val colors = listOf(RED, BLUE)
        val types = List(2) { PlayerType.LOCAL }
        val goal = HexPosition(0, 1)
        val board = startFields + (goal to "Z")
        rootService.gameService.startGame(colors, types, board, starts)
        val oldGame = assertNotNull(rootService.currentGame)
        val originalPositions = oldGame.currentState.figurePositions.toMap()
        rootService.gameService.moveFigure(redFigure, goal)
        oldGame.redoStack.add(oldGame.currentState.clone())
        assertEquals(originalPositions - redFigure, oldGame.currentState.figurePositions)
        assertEquals(setOf(redFigure), oldGame.currentState.arrivedFigures)

        rootService.gameService.startGame(colors, types, board, starts)

        val newGame = assertNotNull(rootService.currentGame)
        assertEquals(originalPositions, newGame.currentState.figurePositions)
        assertTrue(newGame.currentState.arrivedFigures.isEmpty())
        assertTrue(newGame.undoStack.isEmpty())
        assertTrue(newGame.redoStack.isEmpty())
        assertEquals(originalPositions - redFigure, oldGame.currentState.figurePositions)
    }

    /** Replaces a two-player figure assignment with three single figures on a fresh start. */
    @Test
    fun testReplacesTwoPlayerFiguresWhenStartingThreePlayerGame() {
        val rootService = RootService()
        val gameService = rootService.gameService
        gameService.startGame(listOf(RED, BLUE), boardFields = startFields, startPositions = starts)
        val previousGame = assertNotNull(rootService.currentGame)
        val previousPositions = previousGame.currentState.figurePositions.toMap()
        assertEquals(4, previousPositions.size)

        gameService.startGame(listOf(WHITE, BLUE, YELLOW), boardFields = startFields, startPositions = starts)

        val state = assertNotNull(rootService.currentGame).currentState
        assertEquals(
            mapOf(FigureId(WHITE, 1) to starts[0], FigureId(BLUE, 1) to starts[1], FigureId(YELLOW, 1) to starts[2]),
            state.figurePositions
        )
        assertEquals(previousPositions, previousGame.currentState.figurePositions)
    }

    /** Rejects a duplicate local color without replacing, modifying or refreshing the running game. */
    @Test
    fun testRejectsDuplicateColorsWithoutChangingRunningGame() {
        val rootService = RootService()
        val gameService = rootService.gameService
        gameService.startGame(listOf(RED, BLUE), boardFields = startFields, startPositions = starts)
        val previousGame = assertNotNull(rootService.currentGame)
        val previousState = previousGame.currentState.clone()
        val refreshable = TestRefreshable()
        gameService.addRefreshable(refreshable)

        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, RED), boardFields = startFields, startPositions = starts)
        }

        assertSame(previousGame, rootService.currentGame)
        assertEquals(previousState, previousGame.currentState)
        assertEquals(previousState.currentPlayerIndex, previousGame.currentState.currentPlayerIndex)
        assertEquals(0, refreshable.startGameCalls)
    }

    /**
     * Verifies that an invalid board setup leaves the running game intact and sends no refresh.
     *
     * @param board The fields supplied to the rejected game setup.
     * @param requestedStarts The start positions supplied to the rejected game setup.
     */
    private fun assertInvalidStart(board: Map<HexPosition, String>, requestedStarts: List<HexPosition>) {
        val rootService = RootService()
        val colors = listOf(RED, BLUE)
        val types = List(2) { PlayerType.LOCAL }
        rootService.gameService.startGame(colors, types, startFields, starts)
        val original = assertNotNull(rootService.currentGame)
        val stateBefore = original.currentState.clone()
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.startGame(colors, types, board, requestedStarts)
        }

        assertSame(original, rootService.currentGame)
        assertEquals(stateBefore, original.currentState)
        assertEquals(0, refreshable.startGameCalls)
    }

    /**
     * Every player has 4 hand cards, 4 cards in the draw stack and an empty discard stack.
     * Together the cards are 1 sailor, 3 researchers and 4 travelers.
     */
    @Test
    fun testStartDeckOfEveryPlayer() {
        val rootService = RootService()
        rootService.gameService.startGame(
            listOf(RED, BLUE, WHITE, YELLOW),
            listOf(PlayerType.LOCAL, PlayerType.LOCAL, PlayerType.LOCAL, PlayerType.LOCAL)
        )

        val players = assertNotNull(rootService.currentGame).currentState.players
        assertEquals(4, players.size)
        for (player in players) {
            assertEquals(4, player.cards.size)
            assertEquals(4, player.drawStack.size)
            assertTrue(player.discardStack.isEmpty())

            val allCards = player.cards + player.drawStack
            assertEquals(1, allCards.count { it.type == CardType.SAILOR })
            assertEquals(3, allCards.count { it.type == CardType.RESEARCHER })
            assertEquals(4, allCards.count { it.type == CardType.TRAVELER })
            assertTrue(allCards.all { it.strength == 1 })
        }
    }

    /**
     * A game needs at least 2 and at most 4 players.
     */
    @Test
    fun testStartGameWithWrongNumberOfPlayers() {
        val gameService = RootService().gameService

        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED), listOf(PlayerType.LOCAL))
        }
        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(
                listOf(RED, BLUE, WHITE, YELLOW, RED),
                List(5) { PlayerType.LOCAL }
            )
        }
    }

    /**
     * Every player needs a color and a type, so both lists must have the same size.
     */
    @Test
    fun testStartGameWithDifferentListSizes() {
        val gameService = RootService().gameService

        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(
                listOf(RED, BLUE),
                listOf(PlayerType.LOCAL)
            )
        }
    }

    /**
     * Two players can not have the same color.
     */
    @Test
    fun testStartGameWithSameColorTwice() {
        val gameService = RootService().gameService

        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(
                listOf(RED, RED),
                listOf(PlayerType.LOCAL, PlayerType.LOCAL)
            )
        }
    }

    /**
     * The entered names belong to the players in the same order as the colors, without spaces around them.
     */
    @Test
    fun testStartGameKeepsPlayerNames() {
        val rootService = RootService()

        rootService.gameService.startGame(listOf(RED, BLUE, WHITE), playerNames = listOf("Taha", " Yazan ", "Lea"))

        val players = assertNotNull(rootService.currentGame).currentState.players
        assertEquals(listOf("Taha", "Yazan", "Lea"), players.map { it.name })
    }

    /**
     * A game started without names gives every player the name of its color.
     */
    @Test
    fun testStartGameUsesColorNameWithoutNames() {
        val rootService = RootService()

        rootService.gameService.startGame(listOf(BLUE, WHITE))

        val players = assertNotNull(rootService.currentGame).currentState.players
        assertEquals(listOf("Blau", "Weiß"), players.map { it.name })
    }

    /**
     * The name of a color and a single letter are names like every other name.
     */
    @Test
    fun testStartGameAcceptsColorNamesAndSingleLetters() {
        val rootService = RootService()

        rootService.gameService.startGame(listOf(RED, YELLOW), playerNames = listOf("Rot", "A"))

        val players = assertNotNull(rootService.currentGame).currentState.players
        assertEquals(listOf("Rot", "A"), players.map { it.name })
    }

    /**
     * Two players can not have the same name, no matter how it is written, and every player needs a name.
     * A name that is empty or only has spaces stops the start of the game.
     */
    @Test
    fun testStartGameRejectsWrongNames() {
        val gameService = RootService().gameService

        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, BLUE), playerNames = listOf("Taha", "taha"))
        }
        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, BLUE, WHITE), playerNames = listOf("Taha", "Lea"))
        }
        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, BLUE), playerNames = listOf("Taha", ""))
        }
        assertFailsWith<IllegalArgumentException> {
            gameService.startGame(listOf(RED, BLUE), playerNames = listOf("Taha", "   "))
        }
    }
}
