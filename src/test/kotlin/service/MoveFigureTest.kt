package service

import entity.FigureId
import entity.HexPosition
import entity.PlayerColor
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import entity.PlayerType
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Acceptance tests for [GameService.moveFigure]. */
class MoveFigureTest {

    /** Root service used to execute and verify movement actions. */
    private lateinit var rootService: RootService

    private val redFigure = FigureId(RED, 1)
    private val blueFigure = FigureId(BLUE, 1)
    private val secondRedFigure = FigureId(RED, 2)
    private val secondBlueFigure = FigureId(BLUE, 2)

    /** The goal used to test arrival and reuse of the same field. */
    private val goal = HexPosition(4, 6)

    /** A part of the golden city El Dorado, which can only be reached over a goal field. */
    private val elDorado = HexPosition(1, 6)

    /** A square fixture with one goal, El Dorado, a missing field at (0, 1) and a mountain at (5, 5). */
    private val boardFields = (0..6).flatMap { row ->
        (0..6).map { column -> HexPosition(column, row) }
    }.associateWith { "J1" } - HexPosition(0, 1) +
        mapOf(HexPosition(5, 5) to "M", goal to "Z", elDorado to "E")

    /** The first red figure starts in an even row for most tests. */
    private val redStart = HexPosition(2, 2)

    /** The first blue figure starts next to the first red figure. */
    private val blueStart = HexPosition(3, 2)

    /** The second pair starts apart from the positions exercised by the adjacency tests. */
    private val secondRedStart = HexPosition(6, 4)
    private val secondBlueStart = HexPosition(6, 5)

    /** Returns the live map of figure positions for state assertions. */
    private val positions get() = checkNotNull(rootService.currentGame).currentState.figurePositions

    /** Starts a fresh two-player game for each movement test. */
    @BeforeTest
    fun setUp() {
        rootService = RootService()
        startGameAt(redStart)
    }

    /** Moves the first figure exactly one step and leaves the other three figures in place. */
    @Test
    fun testMovesOnlyTheSelectedFigure() {
        val target = HexPosition(1, 2)
        val before = positions.toMap()
        assertEquals(redStart, before[redFigure])

        rootService.gameService.moveFigure(redFigure, target)

        assertEquals(before + (redFigure to target), positions)
    }

    /** Rejects moving another player's figure to an otherwise valid destination. */
    @Test
    fun testRejectsMovingAnotherPlayersFigure() {
        val target = HexPosition(4, 2)
        val moveNotifications = mutableListOf<FigureId>()
        rootService.gameService.addRefreshable(object : Refreshable {
            /** Records each figure movement reported by the service. */
            override fun refreshAfterFigureMoved(figure: FigureId) {
                moveNotifications.add(figure)
            }
        })

        assertInvalidMove(blueFigure, target)

        assertTrue(moveNotifications.isEmpty())
    }

    /** Also rejects an otherwise valid move by the inactive player's second figure. */
    @Test
    fun testRejectsMovingAnotherPlayersSecondFigure() {
        val target = HexPosition(6, 6)
        assertEquals(secondBlueStart, positions[secondBlueFigure])

        assertInvalidMove(secondBlueFigure, target)
    }

    /** The right to move passes to the next player when the turn ends. */
    @Test
    fun testOnlyTheNewActivePlayerCanMoveAfterEndingTheTurn() {
        rootService.gameService.endTurn()

        assertInvalidMove(redFigure, HexPosition(1, 2))
        val target = HexPosition(4, 2)
        val before = positions.toMap()
        rootService.gameService.moveFigure(blueFigure, target)

        assertEquals(before + (blueFigure to target), positions)
    }

    /** Checks all six directions from an even offset row. */
    @Test
    fun testMovesInAllDirectionsFromAnEvenRow() {
        val neighbors = listOf(
            HexPosition(1, 2), HexPosition(3, 2), HexPosition(1, 1),
            HexPosition(2, 1), HexPosition(1, 3), HexPosition(2, 3)
        )

        assertAllNeighbors(redStart, neighbors)
    }

    /** Checks all six directions from an odd offset row. */
    @Test
    fun testMovesInAllDirectionsFromAnOddRow() {
        val source = HexPosition(2, 3)
        val neighbors = listOf(
            HexPosition(1, 3), HexPosition(3, 3), HexPosition(2, 2),
            HexPosition(3, 2), HexPosition(2, 4), HexPosition(3, 4)
        )

        assertAllNeighbors(source, neighbors)
    }

    /** Uses the first move's destination as the source of the second move. */
    @Test
    fun testMovesAgainFromTheUpdatedPosition() {
        val middle = HexPosition(2, 3)
        val target = HexPosition(3, 4)

        rootService.gameService.moveFigure(redFigure, middle)
        rootService.gameService.moveFigure(redFigure, target)

        assertEquals(target, positions[redFigure])
    }

    /** Allows an existing adjacent field at the board's edge. */
    @Test
    fun testMovesToAnEdgeField() {
        startGameAt(HexPosition(1, 0))
        val corner = HexPosition(0, 0)

        rootService.gameService.moveFigure(redFigure, corner)

        assertEquals(corner, positions[redFigure])
    }

    /** Rejects a destination exactly two hex steps away. */
    @Test
    fun testRejectsTwoSteps() {
        assertInvalidMove(redFigure, HexPosition(4, 2))
    }

    /** Rejects a distant field that still exists on the board. */
    @Test
    fun testRejectsADistantField() {
        assertInvalidMove(redFigure, HexPosition(6, 6))
    }

    /** Rejects moving to the figure's current position. */
    @Test
    fun testRejectsTheSourceField() {
        assertInvalidMove(redFigure, redStart)
    }

    /** Rejects an adjacent coordinate that has no field on the board. */
    @Test
    fun testRejectsAMissingField() {
        startGameAt(HexPosition(0, 0))

        assertInvalidMove(redFigure, HexPosition(0, 1))
    }

    /** Rejects an adjacent field that is already occupied. */
    @Test
    fun testRejectsAnOccupiedField() {
        assertInvalidMove(redFigure, blueStart)
    }

    /** Applies the occupancy rule to a field occupied by the active player's other figure. */
    @Test
    fun testRejectsAFieldOccupiedByOwnSecondFigure() {
        val occupied = HexPosition(1, 2)
        startGameAt(redStart, secondRed = occupied)
        assertEquals(occupied, positions[secondRedFigure])

        assertInvalidMove(redFigure, occupied)
    }

    /** A free neighboring mountain leaves the game state and both history stacks unchanged. */
    @Test
    fun testRejectsAnAdjacentMountainWithoutChangingStateOrHistory() {
        startGameAt(HexPosition(3, 5))
        rootService.gameService.moveFigure(redFigure, HexPosition(4, 5))
        val game = checkNotNull(rootService.currentGame)
        game.redoStack.add(game.currentState.clone())
        val stateBefore = game.currentState.clone()
        val undoBefore = game.undoStack.map { it.clone() }
        val redoBefore = game.redoStack.map { it.clone() }

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigure(redFigure, HexPosition(5, 5))
        }

        assertEquals(stateBefore, game.currentState)
        assertEquals(undoBefore, game.undoStack)
        assertEquals(redoBefore, game.redoStack)
    }

    /** El Dorado can not be entered like a field, only a goal field leads there. */
    @Test
    fun testRejectsWalkingOntoElDorado() {
        startGameAt(HexPosition(1, 5))
        val before = positions.toMap()

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigure(redFigure, elDorado)
        }

        assertEquals(before, positions)
        assertTrue(checkNotNull(rootService.currentGame).currentState.arrivedFigures.isEmpty())
    }

    /** Reaching the goal records arrival and vacates both the previous field and the goal. */
    @Test
    fun testRecordsArrivalAndRemovesTheFigureFromTheBoard() {
        val start = HexPosition(4, 5)
        startGameAt(start)
        val game = checkNotNull(rootService.currentGame)
        val before = positions.toMap()

        rootService.gameService.moveFigure(redFigure, goal)

        assertEquals(setOf(redFigure), game.currentState.arrivedFigures)
        assertEquals(before - redFigure, positions)
        assertEquals(start, game.undoStack.single().figurePositions[redFigure])
        assertTrue(game.undoStack.single().arrivedFigures.isEmpty())
    }

    /** A finished figure cannot return by targeting a field next to the goal. */
    @Test
    fun testRejectsMovementForAnArrivedFigure() {
        val start = HexPosition(4, 5)
        startGameAt(start)
        rootService.gameService.moveFigure(redFigure, goal)
        val game = checkNotNull(rootService.currentGame)
        val before = game.currentState.clone()

        assertFailsWith<IllegalArgumentException> { rootService.gameService.moveFigure(redFigure, start) }

        assertEquals(before, game.currentState)
        assertEquals(1, game.undoStack.size)
    }

    /** The next figure can move normally and can then enter the same goal. */
    @Test
    fun testLeavesTheGoalFreeForOtherFigures() {
        startGameAt(HexPosition(4, 5), HexPosition(2, 6))
        val game = checkNotNull(rootService.currentGame)
        val neighbor = HexPosition(3, 6)
        rootService.gameService.moveFigure(redFigure, goal)
        val afterFirstArrival = game.currentState.clone()

        rootService.gameService.endTurn()
        rootService.gameService.moveFigure(blueFigure, neighbor)
        assertEquals(afterFirstArrival.figurePositions + (blueFigure to neighbor), positions)
        rootService.gameService.moveFigure(blueFigure, goal)

        assertEquals(setOf(redFigure, blueFigure), game.currentState.arrivedFigures)
        assertEquals(afterFirstArrival.figurePositions - blueFigure, positions)
        assertEquals(setOf(redFigure), afterFirstArrival.arrivedFigures)
    }

    /** Records two arrivals of the same color independently and lets the second figure enter the same goal. */
    @Test
    fun testRecordsArrivalsOfBothFiguresOfOnePlayer() {
        val secondStart = HexPosition(3, 6)
        startGameAt(HexPosition(4, 5), secondRed = secondStart)
        val state = checkNotNull(rootService.currentGame).currentState
        rootService.gameService.moveFigure(redFigure, goal)
        val before = state.clone()
        assertEquals(setOf(redFigure), before.arrivedFigures)
        assertEquals(secondStart, before.figurePositions[secondRedFigure])

        rootService.gameService.moveFigure(secondRedFigure, goal)

        assertEquals(setOf(redFigure, secondRedFigure), state.arrivedFigures)
        assertEquals(before.figurePositions - secondRedFigure, positions)
    }

    /** Rejects a color without a figure in the current game. */
    @Test
    fun testRejectsAnUnknownFigure() {
        assertInvalidMove(FigureId(PlayerColor.YELLOW, 1), HexPosition(1, 2))
    }

    /** Rejects a figure number that the active player was never assigned. */
    @Test
    fun testRejectsAnUnknownFigureOfTheCurrentPlayer() {
        assertInvalidMove(FigureId(RED, 3), HexPosition(1, 2))
    }

    /** Reports a missing game as a state error. */
    @Test
    fun testRejectsMovementWithoutAGame() {
        val gameService = RootService().gameService

        assertFailsWith<IllegalStateException> { gameService.moveFigure(redFigure, redStart) }
    }

    /** Notifies the view once, after the new position is available, and skips rejected moves. */
    @Test
    fun testRefreshesAfterValidMovementOnly() {
        val target = HexPosition(1, 2)
        val refreshes = mutableListOf<Pair<FigureId, HexPosition>>()
        rootService.gameService.addRefreshable(object : Refreshable {
            /** Captures the figure identity and its position when the notification is delivered. */
            override fun refreshAfterFigureMoved(figure: FigureId) {
                refreshes.add(figure to positions.getValue(figure))
            }
        })

        assertInvalidMove(redFigure, HexPosition(4, 2))
        rootService.gameService.moveFigure(redFigure, target)

        assertEquals(listOf(redFigure to target), refreshes)
    }

    /** Moves the second figure independently and reports that specific figure to the view. */
    @Test
    fun testMovesAndRefreshesOnlyTheSecondFigure() {
        val target = HexPosition(5, 4)
        val before = positions.toMap()
        val game = checkNotNull(rootService.currentGame)
        val refreshes = mutableListOf<Pair<FigureId, HexPosition>>()
        rootService.gameService.addRefreshable(object : Refreshable {
            /** Captures the moved figure and its updated field. */
            override fun refreshAfterFigureMoved(figure: FigureId) {
                refreshes.add(figure to positions.getValue(figure))
            }
        })
        assertEquals(secondRedStart, before[secondRedFigure])

        rootService.gameService.moveFigure(secondRedFigure, target)

        assertEquals(before + (secondRedFigure to target), positions)
        assertEquals(before, game.undoStack.single().figurePositions)
        assertEquals(listOf(secondRedFigure to target), refreshes)
    }

    /** Records the old figure positions in an independent game-state snapshot. */
    @Test
    fun testSavesThePreviousPositionInTheUndoState() {
        val game = checkNotNull(rootService.currentGame)
        val target = HexPosition(1, 2)

        rootService.gameService.moveFigure(redFigure, target)

        assertEquals(redStart, game.undoStack.single().figurePositions[redFigure])
        assertEquals(target, positions[redFigure])
    }

    /**
     * Starts the test game with the selected starting positions.
     *
     * @param source The field of the first red figure.
     * @param other The field of the first blue figure.
     * @param secondRed The field of the second red figure.
     */
    private fun startGameAt(
        source: HexPosition,
        other: HexPosition = blueStart,
        secondRed: HexPosition = secondRedStart
    ) {
        rootService.gameService.startGame(
            listOf(RED, BLUE),
            listOf(PlayerType.LOCAL, PlayerType.LOCAL),
            boardFields,
            listOf(source, other, secondRed, secondBlueStart)
        )
    }

    /**
     * Checks each destination against a fresh game so each move starts at the same field.
     *
     * @param source The starting field.
     * @param neighbors The six expected neighboring positions.
     */
    private fun assertAllNeighbors(source: HexPosition, neighbors: List<HexPosition>) {
        for (neighbor in neighbors) {
            startGameAt(source, HexPosition(6, 0))

            rootService.gameService.moveFigure(redFigure, neighbor)

            assertEquals(neighbor, positions[redFigure])
        }
    }

    /**
     * Checks that a rejected movement leaves the turn, figure state and both history stacks intact.
     *
     * @param figure The requested figure.
     * @param target The requested destination.
     */
    private fun assertInvalidMove(figure: FigureId, target: HexPosition) {
        val game = checkNotNull(rootService.currentGame)
        val before = game.currentState.clone()
        val undoBefore = game.undoStack.map { it.clone() }
        val redoBefore = game.redoStack.map { it.clone() }

        assertFailsWith<IllegalArgumentException> { rootService.gameService.moveFigure(figure, target) }

        assertEquals(before, game.currentState)
        assertEquals(before.currentPlayerIndex, game.currentState.currentPlayerIndex)
        assertEquals(undoBefore, game.undoStack)
        assertEquals(redoBefore, game.redoStack)
    }

    /**
     * Allows moving back to a previously visited field.
     */
    @Test
    fun testMovesBackToPreviouslyVisitedField() {
        val previous = redStart
        val neighbor = HexPosition(1, 2)

        rootService.gameService.moveFigure(redFigure, neighbor)
        rootService.gameService.moveFigure(redFigure, previous)

        assertEquals(previous, positions[redFigure])
    }

    /**
     * Rejects a diagonal field that is not adjacent
     * in an even offset row.
     */
    @Test
    fun testRejectsInvalidDiagonalMovement() {
        assertInvalidMove(redFigure, HexPosition(3, 1))
    }

    /** The movement entry point without a payment cannot be used to enter rubble. */
    @Test
    fun testRejectsUnpaidRubbleMovement() {
        val target = HexPosition(1, 2)
        val game = checkNotNull(rootService.currentGame)
        rootService.currentGame = game.copy(boardFields = game.boardFields + (target to "R1"))

        assertInvalidMove(redFigure, target)
    }

    /** An adjacent base camp requires a hand payment even through the card-free movement entry point. */
    @Test
    fun testRejectsUnpaidBaseCampMovement() {
        val target = HexPosition(1, 2)
        val game = checkNotNull(rootService.currentGame)
        val campGame = game.copy(boardFields = game.boardFields + (target to "C1"))
        rootService.currentGame = campGame
        val before = campGame.currentState.clone()
        campGame.undoStack.add(before.clone())
        campGame.redoStack.add(before.clone())

        assertInvalidMove(redFigure, target)

        val player = campGame.currentState.currentPlayer
        assertEquals(before.currentPlayer.coins, player.coins)
        assertEquals(before.currentPlayer.drawStack, player.drawStack)
        assertEquals(before.currentPlayer.discardStack, player.discardStack)
        assertEquals(before.currentPlayer.playedCards, player.playedCards)
    }

    /**
     * Tests that the second blue figure can move after the turn
     * switches to blue, while all other figures remain unchanged.
     */
    @Test
    fun testMovesOnlyTheSecondBlueFigureAfterEndingTurn() {
        // Arrange
        rootService.gameService.endTurn()
        val game = checkNotNull(rootService.currentGame)
        assertEquals(BLUE, game.currentState.currentPlayer.color)

        val before = positions.toMap()
        val target = HexPosition(6, 6)

        // Act
        rootService.gameService.moveFigure(secondBlueFigure, target)

        // Assert
        assertEquals(before + (secondBlueFigure to target), positions)
    }
}
