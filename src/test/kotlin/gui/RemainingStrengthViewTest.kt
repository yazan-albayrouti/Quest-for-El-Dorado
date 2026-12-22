package gui

import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.gamecomponentviews.TokenView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tests that the tableau shows the card played last with its remaining strength. */
class RemainingStrengthViewTest {

    private val root = RootService()
    private val scene = GameScene(root)
    private val state get() = checkNotNull(root.currentGame).currentState

    private val pioneer = Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val trailblazer = Card(CardColor.GREEN, CardType.TRAILBLAZER, strength = 3, price = 3)

    /** Four neighbouring fields on the rendered board: the start of the first red figure and three fields. */
    private val row: List<HexPosition> = scene.boardFields.keys
        .first { start -> (0..3).all { start.copy(column = start.column + it) in scene.boardFields } }
        .let { start -> List(4) { start.copy(column = start.column + it) } }

    /** Three start fields that touch neither the row nor each other. */
    private val otherStarts: List<HexPosition> = buildList {
        for (cell in scene.boardFields.keys) {
            if (size == 3) break
            if ((row + this).none { it == cell || it.isAdjacentTo(cell) }) add(cell)
        }
    }

    private val tokens: List<TokenView> get() = scene.components.filterIsInstance<TokenView>()
    private val hand: List<CardView>
        get() = scene.components.filterIsInstance<Pane<*>>().flatMap { it.components }.filterIsInstance<CardView>()
    private val fieldViews get() = scene.boardFields.keys.zip(scene.fieldViews).toMap()

    /** The pane with the played card, found by the text of its strength label. */
    private val pane: Pane<*>
        get() = scene.components.filterIsInstance<Pane<*>>().single { pane ->
            pane.components.filterIsInstance<Label>().any { it.text.startsWith("Rest:") }
        }
    private val text: String
        get() = pane.components.filterIsInstance<Label>().single { it.text.startsWith("Rest:") }.text

    /**
     * Starts a game with a row right of the first red figure and the hand pioneer, researcher.
     *
     * @param secondField The field code of the second field in the row. The first is J1, the third J2.
     */
    private fun startGame(secondField: String = "J2") {
        val starts = listOf(row[0]) + otherStarts
        val fields = starts.withIndex().associate { (index, position) -> position to "S${index + 1}" } +
                mapOf(row[1] to "J1", row[2] to secondField, row[3] to "J2")
        root.gameService.startGame(listOf(RED, BLUE), boardFields = fields, startPositions = starts)
        state.currentPlayer.cards = listOf(pioneer, researcher)
        scene.refreshAfterStartGame()
    }

    /** Plays the pioneer, which has the strength 5, onto the first jungle field. */
    private fun playPioneer() {
        click(tokens[0])
        click(hand[0])
        click(fieldViews.getValue(row[1]))
    }

    /** The played card is only shown while strength is left. */
    @Test
    fun testShowsTheRemainingStrengthAfterAMove() {
        startGame()
        assertFalse(pane.isVisible)

        playPioneer()

        assertTrue(pane.isVisible)
        assertEquals("Rest: 4", text)
    }

    /** With nothing left the pane stays hidden. */
    @Test
    fun testIsHiddenWhenNothingIsLeft() {
        startGame()
        click(tokens[0])
        click(hand[1])

        click(fieldViews.getValue(row[1]))

        assertFalse(pane.isVisible)
    }

    /** Spending the remaining strength without a hand card updates the number. */
    @Test
    fun testSpendingTheRestUpdatesTheText() {
        startGame()
        playPioneer()

        click(tokens[0])
        click(fieldViews.getValue(row[2]))

        assertEquals(row[2], state.figurePositions[FigureId(RED, 1)])
        assertTrue(pane.isVisible)
        assertEquals("Rest: 2", text)
    }

    /** The pane disappears when the last strength is spent. */
    @Test
    fun testIsHiddenAfterTheLastStrengthIsSpent() {
        startGame()
        playPioneer()
        click(tokens[0])
        click(fieldViews.getValue(row[2]))

        click(tokens[0])
        click(fieldViews.getValue(row[3]))

        assertEquals(0, state.activeCard?.remainingStrength)
        assertFalse(pane.isVisible)
    }

    /** Selecting another hand card keeps the remaining strength. */
    @Test
    fun testSelectingAnotherCardKeepsIt() {
        startGame()
        playPioneer()

        click(hand[0])

        assertTrue(pane.isVisible)
        assertEquals("Rest: 4", text)
    }

    /** Playing another card replaces the card and its remaining strength. */
    @Test
    fun testPlayingAnotherCardReplacesIt() {
        startGame()
        state.currentPlayer.cards = listOf(pioneer, trailblazer)
        scene.refreshAfterCardPlayed()
        playPioneer()
        assertEquals("Rest: 4", text)

        click(tokens[0])
        click(hand[0])
        click(fieldViews.getValue(row[2]))

        assertTrue(pane.isVisible)
        assertEquals("Rest: 1", text)
    }

    /** The pane disappears when the turn ends. */
    @Test
    fun testEndTurnHidesIt() {
        startGame()
        playPioneer()

        root.gameService.endTurn()

        assertFalse(pane.isVisible)
    }

    /** Paying for rubble plays another card, so the card and its strength disappear from the tableau. */
    @Test
    fun testPayingRubbleHidesIt() {
        startGame(secondField = "R1")
        playPioneer()
        assertTrue(pane.isVisible)

        click(tokens[0])
        click(hand[0])
        click(fieldViews.getValue(row[2]))

        assertEquals(row[2], state.figurePositions[FigureId(RED, 1)])
        assertNull(state.activeCard)
        assertFalse(pane.isVisible)
    }

    /** Paying for a base camp plays another card, so the card and its strength disappear from the tableau. */
    @Test
    fun testPayingBaseCampHidesIt() {
        startGame(secondField = "C1")
        playPioneer()
        assertTrue(pane.isVisible)

        click(tokens[0])
        click(hand[0])
        click(fieldViews.getValue(row[2]))

        assertEquals(row[2], state.figurePositions[FigureId(RED, 1)])
        assertNull(state.activeCard)
        assertFalse(pane.isVisible)
    }

    /** Clearing a rubble blockade plays another card, so the card and its strength disappear from the tableau. */
    @Test
    fun testClearingARubbleBlockadeHidesIt() {
        val starts = listOf(row[0]) + otherStarts
        val fields = starts.withIndex().associate { (index, position) -> position to "S${index + 1}" } +
                mapOf(row[1] to "J1", row[2] to "J2")
        root.gameService.startGame(
            listOf(RED, BLUE), boardFields = fields, startPositions = starts,
            boardTiles = mapOf(row[1] to 1, row[2] to 2)
        )
        state.currentPlayer.cards = listOf(pioneer, researcher)
        scene.refreshAfterStartGame()
        playPioneer()
        assertTrue(pane.isVisible)
        state.blockades.add(Blockade(1, "R1", boardBefore = 1))

        root.gameService.clearBlockade(listOf(researcher), FigureId(RED, 1), row[2])

        assertNull(state.activeCard)
        assertFalse(pane.isVisible)
    }

    /** Sends a left click through the normal mouse callback of a component. */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }
}