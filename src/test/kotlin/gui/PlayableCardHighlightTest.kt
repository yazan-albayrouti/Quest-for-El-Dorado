package gui

import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.GameState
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
import tools.aqua.bgw.visual.ImageVisual
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Exercises the hand highlight through the rendered scene and its normal click and refresh callbacks. */
class PlayableCardHighlightTest {

    /** Provides the game actions that drive the scene. */
    private val root = RootService()
    /** Renders the board and hand used by the click tests. */
    private val scene = GameScene(root)

    /** A card for the jungle. */
    private val green = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    /** A card for the river or the river blockade. */
    private val blue = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)

    /** A card for the village. */
    private val yellow = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)

    /** Positions already assigned to a test corridor in the rendered grid. */
    private val usedPositions = mutableSetOf<HexPosition>()

    /** The first red figure's start, jungle, river and goal. */
    private val redPath = reserveRow(4)

    /** The second red figure's start and adjacent village. */
    private val otherRedPath = reserveRow(2)

    /** The first blue figure's start and adjacent river. */
    private val bluePath = reserveRow(2)

    /** The second blue figure's isolated start. */
    private val otherBlueStart = reserveRow(1).single()

    /** The game state set up for the scenario. */
    private val state: GameState get() = checkNotNull(root.currentGame).currentState

    /** Figure tokens in their start order before any figure arrives. */
    private val tokens: List<TokenView> get() = scene.components.filterIsInstance<TokenView>()

    /** Current hand fan views in hand order. */
    private val hand: List<CardView>
        get() = scene.components.filterIsInstance<Pane<*>>().flatMap { it.components }.filterIsInstance<CardView>()

    /** Checks the full visible hand and the change of focus between the two red figures. */
    @Test
    fun testHighlightsBothOwnFiguresAndTracksSelectionAndDeselection() {
        startGame()
        val firstRed = tokens[0]
        val opponent = tokens[1]
        val secondRed = tokens[2]
        assertHighlights(true, false, true)

        click(firstRed)
        assertHighlights(true, false, false)
        click(secondRed)
        assertHighlights(false, false, true)
        click(opponent)
        assertHighlights(false, false, true)
        click(secondRed)

        assertEquals(1.0, secondRed.scaleX)
        assertHighlights(true, false, true)
    }

    /** A dimmed card can be selected and stays lifted through a figure-only update. */
    @Test
    fun testDimmedCardStaysSelectableAndKeepsItsPoseWhenHighlightChanges() {
        startGame()
        val dimmed = hand[1]
        val restingY = dimmed.posY
        assertHighlights(true, false, true)

        click(dimmed)
        val selectedY = dimmed.posY
        val selectedRotation = dimmed.rotation
        val selectedScale = dimmed.scaleX
        click(tokens[2])

        assertSame(dimmed, hand[1])
        assertTrue(selectedY < restingY)
        assertTrue(selectedScale > 1.0)
        assertEquals(selectedY, dimmed.posY)
        assertEquals(selectedRotation, dimmed.rotation)
        assertEquals(selectedScale, dimmed.scaleX)
        assertHighlights(false, false, true)
        click(dimmed)
        assertEquals(restingY, dimmed.posY)
    }

    /** A dimmed action card keeps its description and selection through a figure-only update. */
    @Test
    fun testDimmedActionCardShowsItsDescriptionAndRetainsSelection() {
        startGame()
        val compass = Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
        state.currentPlayer.cards = listOf(green, compass)
        scene.refreshAfterCardPlayed()
        val actionView = hand[1]
        val panel = scene.components.filterIsInstance<CardInfoPanel>().single()
        assertHighlights(true, false)

        click(actionView)
        checkNotNull(actionView.onMouseEntered)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
        click(tokens[2])

        assertSame(actionView, hand[1])
        assertTrue(actionView.scaleX > 1.0)
        assertEquals("Kompass", panel.shownInfo?.name)
        assertHighlights(false, false)

        scene.refreshAfterCardPlayed()

        assertNull(panel.shownInfo)
        assertSame(actionView, hand[1])
        assertTrue(actionView.scaleX > 1.0)
        assertHighlights(false, false)
    }

    /** A paid move consumes the played card and highlights the river card at the new position. */
    @Test
    fun testRefreshesAfterMovingWithACard() {
        startGame()
        assertHighlights(true, false, true)
        val fieldViews = scene.boardFields.keys.zip(scene.fieldViews).toMap()
        click(tokens[0])
        click(hand[0])

        click(fieldViews.getValue(redPath[1]))

        assertEquals(redPath[1], state.figurePositions[FigureId(RED, 1)])
        assertEquals(listOf(blue, yellow), state.currentPlayer.cards)
        assertHighlights(true, true)
    }

    /** Arrival displays the token in El Dorado and stops highlighting cards for that figure. */
    @Test
    fun testRefreshesAfterArrivalWithoutAHandChange() {
        startGame()
        val red = FigureId(RED, 1)
        root.gameService.moveFigure(red, redPath[1])
        root.gameService.moveFigure(red, redPath[2])
        val before = hand
        val arrivingToken = tokens.first()
        assertHighlights(true, false, true)

        root.gameService.moveFigure(red, redPath[3])

        assertEquals(4, tokens.size)
        assertTrue(arrivingToken in tokens)
        assertNull(arrivingToken.onMouseClicked)
        assertTrue(red in state.arrivedFigures)
        assertEquals(before, hand)
        assertHighlights(false, false, true)
    }

    /** The incoming player's cards are highlighted even when the previous player had selected a figure. */
    @Test
    fun testRefreshesForTheNextPlayer() {
        startGame()
        click(tokens[0])
        assertHighlights(true, false, false)

        root.gameService.endTurn()

        assertEquals(BLUE, state.currentPlayer.color)
        assertHighlights(false, false, true)
        assertEquals(listOf(green, yellow, blue), state.currentPlayer.cards)
    }

    /** The next own turn highlights newly drawn cards according to their movement options. */
    @Test
    fun testHighlightsDrawnCardsOnTheNextOwnTurn() {
        startGame()
        val outgoing = state.currentPlayer
        val drawn = listOf(green, blue, green.copy())
        outgoing.cards = listOf(yellow)
        outgoing.drawStack.clear()
        outgoing.drawStack.addAll(drawn)
        scene.refreshAfterCardPlayed()
        assertHighlights(true)

        repeat(2) { root.gameService.endTurn() }

        assertSame(outgoing, state.currentPlayer)
        assertEquals(listOf(yellow) + drawn, outgoing.cards)
        assertHighlights(true, true, false, true)
    }

    /** Selling a card can leave too few cards to enter neighboring rubble. */
    @Test
    fun testSellingUpdatesTheRemainingCards() {
        startGame(firstTerrain = "R2")
        state.currentPlayer.cards = listOf(green, blue)
        scene.refreshAfterCardPlayed()
        assertHighlights(true, true)

        root.gameService.sellCards(setOf(0))

        assertEquals(listOf(blue), state.currentPlayer.cards)
        assertHighlights(false)
    }

    /** Clicking a blockade with a dimmed payment card exposes the move behind it. */
    @Test
    fun testClearingABlockadeHighlightsTheNewlyReachableTerrain() {
        startGame(blocked = true)
        click(tokens[0])
        assertHighlights(false, false, false)
        val blockadeView = scene.components.filterIsInstance<Label>().single {
            (it.visual as? ImageVisual)?.path == "blockades.png"
        }
        click(hand[1])

        click(blockadeView)

        assertTrue(state.blockades.isEmpty())
        assertEquals(listOf(green, yellow), state.currentPlayer.cards)
        assertHighlights(true, false)
    }

    /**
     * Starts the game on known screen positions with deterministic terrain and hands.
     *
     * @param firstTerrain The field adjacent to the first red figure.
     * @param blocked Whether to put a river blockade in front of the first red figure.
     */
    private fun startGame(firstTerrain: String = "J1", blocked: Boolean = false) {
        val starts = listOf(redPath.first(), bluePath.first(), otherRedPath.first(), otherBlueStart)
        val fields = starts.withIndex().associate { (index, position) -> position to "S" + (index + 1) } + mapOf(
            redPath[1] to firstTerrain, redPath[2] to "W1", redPath[3] to "Z",
            otherRedPath[1] to "V1", bluePath[1] to "W1"
        )
        val tiles = if (blocked) mapOf(redPath[0] to 1, redPath[1] to 2) else emptyMap()
        root.gameService.startGame(listOf(RED, BLUE), boardFields = fields, startPositions = starts, boardTiles = tiles)
        if (blocked) state.blockades.add(Blockade(1, "W1", boardBefore = 1))
        state.players[0].cards = listOf(green, blue, yellow)
        state.players[1].cards = listOf(green.copy(), yellow.copy(), blue.copy())
        scene.refreshAfterStartGame()
    }

    /**
     * Finds consecutive rendered cells that do not touch any previously reserved corridor.
     *
     * @param length The number of neighboring cells required.
     * @return The reserved positions from left to right.
     */
    private fun reserveRow(length: Int): List<HexPosition> {
        val fields = scene.boardFields.keys
        val path = fields.asSequence()
            .map { start -> List(length) { start.copy(column = start.column + it) } }
            .first { row ->
                row.all { cell -> cell in fields && usedPositions.none { it == cell || it.isAdjacentTo(cell) } }
            }
        usedPositions.addAll(path)
        return path
    }

    /**
     * Checks each card's actual opacity, with the expected number of rendered cards.
     *
     * @param playable Whether each card in hand order should be highlighted.
     */
    private fun assertHighlights(vararg playable: Boolean) {
        assertEquals(playable.size, hand.size)
        for ((view, bright) in hand.zip(playable.toList())) {
            assertEquals(if (bright) 1.0 else 0.8, view.opacity)
        }
    }

    /**
     * Sends a left click through the component's normal mouse callback.
     *
     * @param view The component to click.
     */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }
}
