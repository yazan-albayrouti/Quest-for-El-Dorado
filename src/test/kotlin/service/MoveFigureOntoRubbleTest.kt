package service

import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Tests rubble movement, card payment and the atomicity of [GameService.moveFigureOntoRubble]. */
class MoveFigureOntoRubbleTest {
    private val rootService = RootService()
    private val service = rootService.gameService
    private val game get() = assertNotNull(rootService.currentGame)
    private val state get() = game.currentState
    private val red = FigureId(RED, 1)
    private val secondRed = FigureId(RED, 2)
    private val blue = FigureId(BLUE, 1)
    private val redStart = HexPosition(0, 0)
    private val jungle = HexPosition(1, 0)
    private val rubbleAfterJungle = HexPosition(2, 0)
    private val rubbleOne = HexPosition(0, 1)
    private val rubbleTwo = HexPosition(-1, 1)
    private val secondRedRubble = HexPosition(-1, 3)
    private val blueRubble = HexPosition(1, 3)
    private val goal = HexPosition(-1, 0)
    private val green = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)
    private val sailor = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, isOneTime = true)

    /** Starts a two-player game with four figures and known hand, draw and discard cards. */
    @BeforeTest
    fun setUp() {
        startGame()
    }

    /** Starts the standard board, allowing the first rubble code to be replaced for validation tests. */
    private fun startGame(rubbleCode: String = "R1") {
        val starts = listOf(redStart, HexPosition(0, 3), HexPosition(0, 2), HexPosition(0, 5))
        val board = starts.associateWith { "J1" } + mapOf(
            jungle to "J1", rubbleAfterJungle to "R1", rubbleOne to rubbleCode,
            rubbleTwo to "R2", secondRedRubble to "R1", blueRubble to "R1", goal to "Z"
        )
        service.startGame(listOf(RED, BLUE), boardFields = board, startPositions = starts)
        state.currentPlayer.cards = listOf(green, sailor)
        state.currentPlayer.discardStack.add(Card(CardColor.YELLOW, CardType.TRAVELER))
    }

    /** Pays for R1 with one card and moves only the selected figure. */
    @Test
    fun testMovesOnlySelectedFigureWithOneCard() {
        val before = state.clone()

        service.moveFigureOntoRubble(red, rubbleOne, listOf(sailor))

        assertPayment(before, red, rubbleOne, listOf(sailor), listOf(green))
    }

    /** Counts both cards for R2 regardless of their different colors and strengths. */
    @Test
    fun testPaysWithDifferentColorsAndStrengths() {
        val before = state.clone()

        service.moveFigureOntoRubble(red, rubbleTwo, listOf(green, sailor))

        assertPayment(before, red, rubbleTwo, listOf(green, sailor), emptyList())
    }

    /** Allows two equal cards when they are different instances in the hand. */
    @Test
    fun testPaysWithTwoIdenticalCards() {
        val secondGreen = green.copy()
        state.currentPlayer.cards = listOf(green, secondGreen)
        val before = state.clone()

        service.moveFigureOntoRubble(red, rubbleTwo, listOf(green, secondGreen))

        assertPayment(before, red, rubbleTwo, listOf(green, secondGreen), emptyList())
    }

    /** Lets the incoming player pay with their own hand after the turn changes. */
    @Test
    fun testMovesIncomingPlayersFigure() {
        service.endTurn()
        state.currentPlayer.cards = listOf(sailor)
        val before = state.clone()

        service.moveFigureOntoRubble(blue, blueRubble, listOf(sailor))

        assertPayment(before, blue, blueRubble, listOf(sailor), emptyList())
    }

    /** Plays a compass for R1 without drawing cards and discards it normally at turn end. */
    @Test
    fun testPaysWithCompassWithoutActivatingIt() {
        val player = state.currentPlayer
        player.cards = listOf(compass)
        val before = state.clone()

        service.moveFigureOntoRubble(red, rubbleOne, listOf(compass))

        assertPayment(before, red, rubbleOne, listOf(compass), emptyList())
        service.endTurn()
        // the end of the turn fills the empty hand with the 4 cards of the draw stack,
        // then the empty draw stack is refilled from the discard stack
        assertEquals(before.currentPlayer.drawStack, player.cards)
        assertSameCards(before.currentPlayer.discardStack + compass, player.drawStack)
        assertTrue(player.discardStack.isEmpty())
        assertTrue(player.playedCards.isEmpty())
    }

    /** Keeps both a one-time card and a regular card for the discard phase after paying for R2. */
    @Test
    fun testPaysR2WithOneTimeCardAndRegularCard() {
        val player = state.currentPlayer
        player.cards = listOf(compass, sailor)
        val before = state.clone()

        service.moveFigureOntoRubble(red, rubbleTwo, listOf(compass, sailor))

        assertPayment(before, red, rubbleTwo, listOf(compass, sailor), emptyList())
        service.endTurn()
        assertEquals(before.currentPlayer.drawStack, player.cards)
        assertSameCards(before.currentPlayer.discardStack + listOf(compass, sailor), player.drawStack)
        assertTrue(player.discardStack.isEmpty())
        assertTrue(player.playedCards.isEmpty())
    }

    /** Accepts a fresh hand card for rubble after a strength-two card was played on J1. */
    @Test
    fun testPaysWithFreshCardAfterNormalMove() {
        service.moveFigureWithCard(green, red, jungle)
        val before = state.clone()
        assertEquals(listOf(sailor), before.currentPlayer.cards)
        assertEquals(listOf(green), before.currentPlayer.playedCards)

        service.moveFigureOntoRubble(red, rubbleAfterJungle, listOf(sailor))

        assertPayment(before, red, rubbleAfterJungle, listOf(sailor), emptyList())
        assertEquals(2, game.undoStack.size)
    }

    /** Saves the entire pre-move state once, clears redo and notifies views after both changes. */
    @Test
    fun testRecordsAtomicMoveAndRefreshesAfterPayment() {
        service.moveFigureWithCard(green, red, jungle)
        val before = state.clone()
        game.redoStack.add(before.clone())
        val events = mutableListOf<String>()
        service.addRefreshable(object : Refreshable {
            /** Observes the complete action from the figure callback. */
            override fun refreshAfterFigureMoved(figure: FigureId) {
                assertEquals(red, figure)
                assertEquals(rubbleAfterJungle, state.figurePositions[figure])
                assertTrue(state.currentPlayer.cards.isEmpty())
                assertEquals(listOf(green, sailor), state.currentPlayer.playedCards)
                events.add("figure")
            }

            /** Records a single refresh for the changed hand. */
            override fun refreshAfterCardPlayed() {
                events.add("hand")
            }
            /** Records that the views hear about the dropped strength. */
            override fun refreshAfterRemainingStrengthChanged() {
                events.add("strength")
            }
        })

        service.moveFigureOntoRubble(red, rubbleAfterJungle, listOf(sailor))

        assertEquals(listOf("figure", "hand", "strength"), events)
        assertEquals(2, game.undoStack.size)
        assertStateEquals(before, game.undoStack.last())
        assertTrue(game.redoStack.isEmpty())
    }

    /** Rejects an empty selection for R1. */
    @Test
    fun testRejectsR1WithoutCards() = assertRejected(red, rubbleOne, emptyList())

    /** Rejects paying for R2 with only one card. */
    @Test
    fun testRejectsR2WithOnlyOneCard() = assertRejected(red, rubbleTwo, listOf(green))

    /** Rejects overpaying for R1. */
    @Test
    fun testRejectsTooManyCards() = assertRejected(red, rubbleOne, listOf(green, sailor))

    /** Rejects a card absent from the hand. */
    @Test
    fun testRejectsMissingHandCard() = assertRejected(red, rubbleOne, listOf(compass))

    /** Rejects paying twice with the same physical card. */
    @Test
    fun testRejectsRepeatedCardInstance() = assertRejected(red, rubbleTwo, listOf(green, green))

    /** Rejects remaining strength as payment, even if an equal fresh card is still in hand. */
    @Test
    fun testRejectsCardAlreadyPlayedForNormalMovement() {
        state.currentPlayer.cards = listOf(green, green.copy())
        service.moveFigureWithCard(green, red, jungle)

        assertRejected(red, rubbleAfterJungle, listOf(green))
    }

    /** Rejects a card already paid for rubble when another figure of the same player moves. */
    @Test
    fun testRejectsReusingRubblePaymentWithAnotherFigure() {
        service.moveFigureOntoRubble(red, rubbleOne, listOf(green))

        assertRejected(secondRed, secondRedRubble, listOf(green))
    }

    /** Rejects an opposing figure even when it is next to rubble. */
    @Test
    fun testRejectsOpposingFigure() = assertRejected(blue, blueRubble, listOf(green))

    /** Rejects a rubble field two steps away. */
    @Test
    fun testRejectsNonAdjacentRubble() = assertRejected(red, rubbleAfterJungle, listOf(green))

    /** Rejects rubble occupied by any other figure. */
    @Test
    fun testRejectsOccupiedRubble() {
        state.figurePositions[blue] = rubbleOne

        assertRejected(red, rubbleOne, listOf(green))
    }

    /** Rejects a destination outside the board. */
    @Test
    fun testRejectsMissingField() = assertRejected(red, HexPosition(0, -1), listOf(green))

    /** Rejects an unknown figure belonging to the active player. */
    @Test
    fun testRejectsUnknownFigure() = assertRejected(FigureId(RED, 3), rubbleOne, listOf(green))

    /** Rejects movement of a figure that has reached El Dorado. */
    @Test
    fun testRejectsArrivedFigure() {
        service.moveFigure(red, goal)

        assertRejected(red, rubbleOne, listOf(green))
    }

    /** Rejects landscape fields when the caller specifically requests rubble payment. */
    @Test
    fun testRejectsNormalLandscape() = assertRejected(red, jungle, listOf(green))

    /** Rejects field codes outside the supported R1 and R2 format. */
    @Test
    fun testRejectsInvalidRubbleCodes() {
        for (code in listOf("R", "R0", "R3", "R01", "RX")) {
            startGame(code)

            assertRejected(red, rubbleOne, listOf(green))
        }
    }

    /** Rejects movement without a running game. */
    @Test
    fun testRejectsMoveWithoutRunningGame() {
        val emptyRoot = RootService()
        assertNull(emptyRoot.currentGame)

        assertFailsWith<IllegalStateException> {
            emptyRoot.gameService.moveFigureOntoRubble(red, rubbleOne, listOf(green))
        }

        assertNull(emptyRoot.currentGame)
    }

    /** The case from the rules: a card enters a jungle field, another card pays rubble, the rest is gone. */
    @Test
    fun testRemainingStrengthIsLostAfterPayingRubble() {
        service.moveFigureWithCard(green, red, jungle)
        assertNotNull(state.activeCard)

        service.moveFigureOntoRubble(red, rubbleAfterJungle, listOf(sailor))

        assertNull(state.activeCard)
        assertFailsWith<IllegalArgumentException> { service.moveFigureWithRemainingStrength(red, jungle) }
        assertEquals(rubbleAfterJungle, state.figurePositions[red])
    }

    /** It does not matter which figure pays: the other figure's rubble drops the strength as well. */
    @Test
    fun testPayingRubbleWithTheOtherFigureDropsTheActiveCard() {
        service.moveFigureWithCard(green, red, jungle)

        service.moveFigureOntoRubble(secondRed, secondRedRubble, listOf(sailor))

        assertNull(state.activeCard)
    }

    /** A rejected payment keeps the active card. */
    @Test
    fun testRejectedRubblePaymentKeepsTheActiveCard() {
        service.moveFigureWithCard(green, red, jungle)
        val before = assertNotNull(state.activeCard)

        assertRejected(red, rubbleAfterJungle, emptyList())

        assertEquals(before, state.activeCard)
    }

    /** The state saved for undo still holds the active card that is dropped. */
    @Test
    fun testUndoHistoryKeepsTheDroppedActiveCard() {
        service.moveFigureWithCard(green, red, jungle)
        val before = assertNotNull(state.activeCard)

        service.moveFigureOntoRubble(red, rubbleAfterJungle, listOf(sailor))

        assertEquals(before, game.undoStack.last().activeCard)
    }

    /** Without an active card nobody is told about the strength. */
    @Test
    fun testPayingRubbleWithoutActiveCardTellsNobodyAboutTheStrength() {
        var calls = 0
        service.addRefreshable(object : Refreshable {
            override fun refreshAfterRemainingStrengthChanged() {
                calls++
            }
        })

        service.moveFigureOntoRubble(red, rubbleOne, listOf(sailor))

        assertEquals(0, calls)
    }

    /** Checks exact card consumption, delayed discard and independent figure positions. */
    private fun assertPayment(
        before: GameState,
        figure: FigureId,
        target: HexPosition,
        payment: List<Card>,
        remainingHand: List<Card>
    ) {
        val player = state.currentPlayer
        assertEquals(before.figurePositions + (figure to target), state.figurePositions)
        assertEquals(remainingHand, player.cards)
        assertEquals(before.currentPlayer.playedCards + payment, player.playedCards)
        payment.forEachIndexed { index, card ->
            assertSame(card, player.playedCards[before.currentPlayer.playedCards.size + index])
        }
        assertEquals(before.currentPlayer.discardStack, player.discardStack)
        assertEquals(before.currentPlayer.drawStack, player.drawStack)
    }

    /** Checks that rejection preserves the live state, both history stacks and refresh counts. */
    private fun assertRejected(figure: FigureId, target: HexPosition, payment: List<Card>) {
        val before = state.clone()
        if (game.redoStack.isEmpty()) game.redoStack.add(before.clone())
        val undo = game.undoStack.map { it.clone() }
        val redo = game.redoStack.map { it.clone() }
        val liveState = state
        val observer = object : Refreshable {
            var calls = 0

            /** Counts unexpected movement notifications. */
            override fun refreshAfterFigureMoved(figure: FigureId) { calls++ }

            /** Counts unexpected hand notifications. */
            override fun refreshAfterCardPlayed() { calls++ }
        }
        service.addRefreshable(observer)

        assertFailsWith<IllegalArgumentException> { service.moveFigureOntoRubble(figure, target, payment) }

        assertSame(liveState, state)
        assertStateEquals(before, state)
        assertEquals(undo.size, game.undoStack.size)
        assertEquals(redo.size, game.redoStack.size)
        undo.zip(game.undoStack).forEach { (expected, actual) -> assertStateEquals(expected, actual) }
        redo.zip(game.redoStack).forEach { (expected, actual) -> assertStateEquals(expected, actual) }
        assertEquals(0, observer.calls)
    }

    /** Compares the state including player properties outside the data class constructors. */
    private fun assertStateEquals(expected: GameState, actual: GameState) {
        assertEquals(expected, actual)
        assertEquals(expected.currentPlayerIndex, actual.currentPlayerIndex)
        expected.players.zip(actual.players).forEach { (before, after) ->
            assertEquals(before.coins, after.coins)
            assertEquals(before.drawStack, after.drawStack)
            assertEquals(before.discardStack, after.discardStack)
            assertEquals(before.playedCards, after.playedCards)
        }
    }

    /** Asserts that both lists contain the same cards, ignoring their order. */
    private fun <T> assertSameCards(expected: List<T>, actual: List<T>) =
        assertEquals(expected.groupingBy { it }.eachCount(), actual.groupingBy { it }.eachCount())
}
