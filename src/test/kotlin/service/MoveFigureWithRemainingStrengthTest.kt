package service

import entity.ActiveCard
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tests [GameService.moveFigureWithRemainingStrength]. */
class MoveFigureWithRemainingStrengthTest {

    private val root = RootService()
    private val state get() = checkNotNull(root.currentGame).currentState
    private val red = FigureId(RED, 1)
    private val secondRed = FigureId(RED, 2)
    private val secondStart = HexPosition(0, 4)
    private val secondTarget = HexPosition(1, 4)

    private val pioneer = Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5)
    private val adventurer = Card(CardColor.WHITE, CardType.ADVENTURER, strength = 4, price = 4)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    /** The fields of the test row. Cell 0 is the start of the first red figure. */
    private fun cell(index: Int) = HexPosition(index, 0)

    /**
     * Starts a game on a row of fields right of the start of the first red figure.
     *
     * @param terrain The field codes of the row, from left to right.
     */
    private fun startGame(vararg terrain: String) {
        // the other start fields lie far away from the row
        val starts = listOf(cell(0), HexPosition(0, 2), secondStart, HexPosition(0, 6))
        val fields = starts.withIndex().associate { (index, position) -> position to "S${index + 1}" } +
                terrain.withIndex().associate { (index, code) -> cell(index + 1) to code } +
                (secondTarget to "J1")
        root.gameService.startGame(listOf(RED, BLUE), boardFields = fields, startPositions = starts)
        state.currentPlayer.cards = listOf(researcher)
    }

    /**
     * Gives the first red figure the strength that is left of [card], as if it had been played before.
     *
     * @param terrain The terrain type of the first move with the card.
     */
    private fun givePool(card: Card, remaining: Int, terrain: Char, figure: FigureId = red) {
        state.activeCard = ActiveCard(card, figure, terrain, remaining)
    }

    /** Function that calls the move, better to look at */
    private fun move(target: Int) = root.gameService.moveFigureWithRemainingStrength(red, cell(target))

    /** The remaining strength pays the field, and the card stays the active one. */
    @Test
    fun testPaysTheFieldWithTheRemainingStrength() {
        startGame("J1")
        givePool(pioneer, 4, 'J')

        root.gameService.moveFigureWithRemainingStrength(red, cell(1))

        assertEquals(cell(1), state.figurePositions[red])
        assertEquals(ActiveCard(pioneer, red, 'J', 3), state.activeCard)
    }

    /** Several moves in a row use up the strength, and a move after that is rejected. */
    @Test
    fun testSeveralMovesUseUpTheStrength() {
        startGame("J1", "J2", "J2", "J1")
        givePool(pioneer, 5, 'J')

        root.gameService.moveFigureWithRemainingStrength(red, cell(1))
        assertEquals(4, state.activeCard?.remainingStrength)
        root.gameService.moveFigureWithRemainingStrength(red, cell(2))
        assertEquals(2, state.activeCard?.remainingStrength)
        root.gameService.moveFigureWithRemainingStrength(red, cell(3))
        assertEquals(0, state.activeCard?.remainingStrength)

        assertFailsWith<IllegalArgumentException> { root.gameService.moveFigureWithRemainingStrength(red, cell(4)) }
        assertEquals(cell(3), state.figurePositions[red])
    }

    /** A field that needs exactly what is left can be entered. */
    @Test
    fun testExactStrengthIsEnough() {
        startGame("J2")
        givePool(pioneer, 2, 'J')

        root.gameService.moveFigureWithRemainingStrength(red, cell(1))

        assertEquals(cell(1), state.figurePositions[red])
        assertEquals(0, state.activeCard?.remainingStrength)
    }

    /** A field that needs more than what is left is rejected and nothing changes. */
    @Test
    fun testNotEnoughStrengthChangesNothing() {
        startGame("J3")
        givePool(pioneer, 2, 'J')

        assertFailsWith<IllegalArgumentException> { root.gameService.moveFigureWithRemainingStrength(red, cell(1)) }

        assertEquals(cell(0), state.figurePositions[red])
        assertEquals(2, state.activeCard?.remainingStrength)
        assertEquals(ActiveCard(pioneer, red, 'J', 2), state.activeCard)
    }

    /** A white card keeps to the terrain type of its first move, so it can go on over the same type only. */
    @Test
    fun testWhiteCardOnlyFitsTheTerrainOfItsFirstMove() {
        startGame("V1", "J1", "V1")
        givePool(adventurer, 3, 'V')

        assertFailsWith<IllegalArgumentException> { move(2) }
        assertEquals(cell(0), state.figurePositions[red])
        assertEquals(3, state.activeCard?.remainingStrength)

        move(1)
        assertEquals(cell(1), state.figurePositions[red])
        assertEquals(2, state.activeCard?.remainingStrength)
    }

    /** A colored card only fits its own terrain, also for what is left of it. */
    @Test
    fun testColoredCardOnlyFitsItsOwnTerrain() {
        startGame("W1")
        givePool(pioneer, 4, 'J')

        assertFailsWith<IllegalArgumentException> { root.gameService.moveFigureWithRemainingStrength(red, cell(1)) }

        assertEquals(cell(0), state.figurePositions[red])
        assertEquals(4, state.activeCard?.remainingStrength)
    }

    /** Rubble and base camps have their own payment, so the remaining strength can not enter them. */
    @Test
    fun testOnlyTerrainFieldsCanBeEntered() {
        for ((code, terrain) in listOf("R1" to 'R', "C1" to 'C')) {
            startGame(code)
            givePool(adventurer, 4, terrain)

            assertFailsWith<IllegalArgumentException> {
                root.gameService.moveFigureWithRemainingStrength(red, cell(1))
            }

            assertEquals(cell(0), state.figurePositions[red])
            assertEquals(4, state.activeCard?.remainingStrength)
        }
    }

    /** A figure that arrives in El Dorado loses the strength that is left. */
    @Test
    fun testArrivalDropsTheRemainingStrength() {
        startGame("Z")
        givePool(pioneer, 4, 'J')

        move(1)

        assertTrue(red in state.arrivedFigures)
        assertNull(state.figurePositions[red])
        assertNull(state.activeCard)
    }

    /** No hand card is used: the hand stays the same and nothing is played. */
    @Test
    fun testHandCardsStayUntouched() {
        startGame("J1")
        givePool(pioneer, 4, 'J')

        root.gameService.moveFigureWithRemainingStrength(red, cell(1))

        assertEquals(listOf(researcher), state.currentPlayer.cards)
        assertTrue(state.currentPlayer.playedCards.isEmpty())
    }

    /** Without a card that was played before there is nothing to spend. */
    @Test
    fun testWithoutAPlayedCardIsRejected() {
        startGame("J1")

        assertFailsWith<IllegalArgumentException> { root.gameService.moveFigureWithRemainingStrength(red, cell(1)) }

        assertEquals(cell(0), state.figurePositions[red])
    }

    /** The strength before the move is saved for undo, so undo gets it back. */
    @Test
    fun testSavesTheStrengthBeforeTheMoveForUndo() {
        startGame("J1")
        givePool(pioneer, 4, 'J')

        root.gameService.moveFigureWithRemainingStrength(red, cell(1))

        val undo = checkNotNull(root.currentGame).undoStack
        assertEquals(1, undo.size)
        assertEquals(4, undo.last().activeCard?.remainingStrength)
        assertEquals(ActiveCard(pioneer, red, 'J', 4), undo.last().activeCard)
    }

    /** The remaining strength belongs to the figure that played the card, the other figure can not use it. */
    @Test
    fun testOtherFigureCanNotUseTheRemainingStrength() {
        startGame("J1")
        givePool(pioneer, 4, 'J')

        assertFailsWith<IllegalArgumentException> {
            root.gameService.moveFigureWithRemainingStrength(secondRed, secondTarget)
        }

        assertEquals(secondStart, state.figurePositions[secondRed])
        assertEquals(ActiveCard(pioneer, red, 'J', 4), state.activeCard)
    }

    /** The views are told when the strength is lost on arrival. */
    @Test
    fun testViewsAreToldWhenArrivalDropsTheStrength() {
        var calls = 0
        root.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterRemainingStrengthChanged() {
                calls++
            }
        })
        startGame("Z")
        givePool(pioneer, 4, 'J')

        move(1)

        assertEquals(1, calls)
    }

    /** The views hear about the changed strength once per successful move, and not about a rejected one. */
    @Test
    fun testViewsAreTold() {
        var calls = 0
        root.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterRemainingStrengthChanged() {
                calls++
            }
        })
        startGame("J3", "J1")
        givePool(pioneer, 2, 'J')

        assertFailsWith<IllegalArgumentException> { root.gameService.moveFigureWithRemainingStrength(red, cell(1)) }
        assertEquals(0, calls)

        givePool(pioneer, 3, 'J')
        root.gameService.moveFigureWithRemainingStrength(red, cell(1))
        assertEquals(1, calls)
    }

    /** Without a running game the move is rejected. */
    @Test
    fun testNoGameRunning() {
        assertFailsWith<IllegalStateException> { root.gameService.moveFigureWithRemainingStrength(red, cell(1)) }
    }
}