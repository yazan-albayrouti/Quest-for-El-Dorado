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
import tools.aqua.bgw.components.gamecomponentviews.HexagonView
import tools.aqua.bgw.components.gamecomponentviews.TokenView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import tools.aqua.bgw.visual.ImageVisual
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests how the player clears a blockade in the [GameScene] with clicks on the figure, the hand cards
 * and the blockade. The first red figure stands in front of the blockade between the boards 1 and 2.
 */
class ClearBlockadeViewTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    private val greenTwo = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)
    private val yellowOne = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val blueOne = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    /** The views of the blockades that are still on the board. */
    private val blockadeViews: List<Label>
        get() = scene.components.filterIsInstance<Label>()
            .filter { (it.visual as? ImageVisual)?.path == "blockades.png" }

    /** The texts of all labels that lie directly on the scene. */
    private val texts: List<String> get() = scene.components.filterIsInstance<Label>().map { it.text }

    /** The hexagon of every field; the scene adds them in the order of the fields. */
    private val fieldViews: Map<HexPosition, HexagonView>
        get() = scene.boardFields.keys.zip(scene.fieldViews).toMap()

    /** The hand cards in the fan from left to right. */
    private val handViews: List<CardView>
        get() = scene.components.filterIsInstance<Pane<*>>().flatMap { it.components }
            .filterIsInstance<CardView>().filter { it.onMouseClicked != null }

    /**
     * Starts a two-player game on the displayed track with 4 blockades whose conditions are known:
     * jungle 2, rubble 2, river 1 and village 1.
     */
    @BeforeTest
    fun startGame() {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions,
            blockadeCount = scene.blockadeCount,
            boardTiles = scene.boardTiles
        )
        state.blockades.clear()
        state.blockades.addAll(
            listOf(Blockade(5, "J2", 1), Blockade(6, "R2", 2), Blockade(4, "W1", 3), Blockade(2, "V1", 4))
        )
        state.figurePositions[FigureId(RED, 1)] = fieldsAt(1).first
        // the scene shows the prepared game as if it had been started like this
        scene.refreshAfterStartGame()
    }

    /**
     * Finds two neighbouring fields in front of and behind a blockade that a figure can stand on.
     *
     * @param boardBefore The board in front of the blockade.
     *
     * @return The field in front of the blockade and the field behind it.
     */
    private fun fieldsAt(boardBefore: Int): Pair<HexPosition, HexPosition> {
        val boards = scene.boardTiles
        return boards.filterValues { it == boardBefore }.keys.firstNotNullOf { from ->
            boards.filterValues { it == boardBefore + 1 }.keys.firstOrNull { from.isAdjacentTo(it) }
                ?.let { Pair(from, it) }
        }
    }

    /**
     * Clicks a component with the left mouse button.
     *
     * @param view The component to click.
     */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }

    /**
     * Measures how far the two neighbouring fields at a connection are apart, compared to two fields
     * that touch each other.
     *
     * @param boardBefore The board in front of the connection.
     *
     * @return 1 if the two boards touch each other, more if there is a gap between them.
     */
    private fun distanceAt(boardBefore: Int): Double {
        val (from, to) = fieldsAt(boardBefore)
        val first = fieldViews.getValue(from)
        val second = fieldViews.getValue(to)
        val touching = sqrt(3.0) * first.size
        return hypot(second.posX - first.posX, second.posY - first.posY) / touching
    }

    /** Selects the first red figure. */
    private fun selectFigure() = click(scene.components.filterIsInstance<TokenView>().first())

    /**
     * Gives the current player these hand cards and shows them.
     *
     * @param cards The new hand cards.
     */
    private fun giveHand(vararg cards: Card) {
        state.currentPlayer.cards = cards.toList()
        scene.refreshAfterCardPlayed()
    }

    /**
     * A fitting card clears the clicked blockade: only this blockade disappears, the others keep their places,
     * and the number of collected blockades of the player goes up.
     */
    @Test
    fun testClickClearsTheBlockade() {
        giveHand(greenTwo, yellowOne)
        val others = blockadeViews.drop(1)
        assertEquals(2, texts.count { it == "0" })

        selectFigure()
        click(handViews[0])
        click(blockadeViews[0])

        assertEquals(others, blockadeViews)
        assertEquals(3, state.blockades.size)
        assertEquals(1, handViews.size)
        assertEquals(1, texts.count { it == "1" })
        assertEquals(1, texts.count { it == "0" })
    }

    /**
     * Clearing a blockade closes its gap, so the two boards touch each other again. The gaps of the other blockades
     * stay open, the goal does not move, and the figure moves together with its field.
     */
    @Test
    fun testClearingClosesTheGap() {
        giveHand(greenTwo)
        val goal = fieldViews.getValue(scene.boardFields.entries.first { it.value == "E" }.key)
        val goalBefore = Pair(goal.posX, goal.posY)
        val field = fieldViews.getValue(fieldsAt(1).first)
        val figure = scene.components.filterIsInstance<TokenView>().first()
        val offsetBefore = Pair(figure.posX - field.posX, figure.posY - field.posY)
        assertTrue((1..4).all { distanceAt(it) > 1.2 })

        selectFigure()
        click(handViews[0])
        click(blockadeViews[0])

        assertEquals(1.0, distanceAt(1), 0.001)
        assertTrue((2..4).all { distanceAt(it) > 1.2 })
        assertEquals(goalBefore, Pair(goal.posX, goal.posY))
        assertEquals(offsetBefore.first, figure.posX - field.posX, 0.001)
        assertEquals(offsetBefore.second, figure.posY - field.posY, 0.001)
    }

    /**
     * A new game has all its blockades again, so the closed gaps open again.
     */
    @Test
    fun testNewGameOpensTheGapsAgain() {
        giveHand(greenTwo)
        rootService.gameService.clearBlockade(listOf(greenTwo), FigureId(RED, 1), fieldsAt(1).second)
        assertEquals(1.0, distanceAt(1), 0.001)

        startGame()

        assertTrue((1..4).all { distanceAt(it) > 1.2 })
    }

    /**
     * Two selected cards clear a rubble blockade with strength 2, one card is not enough.
     */
    @Test
    fun testTwoCardsClearARubbleBlockade() {
        state.figurePositions[FigureId(RED, 1)] = fieldsAt(2).first
        giveHand(yellowOne, blueOne)

        selectFigure()
        click(handViews[0])
        click(blockadeViews[1])
        assertEquals(4, blockadeViews.size)
        assertTrue("Barrikade: genau 2 beliebige Handkarte(n) nötig." in texts)

        click(handViews[1])
        click(blockadeViews[1])
        assertEquals(3, blockadeViews.size)
        assertTrue(handViews.isEmpty())
    }

    /**
     * A card that does not fit leaves the blockade on the board and tells the player what is needed.
     */
    @Test
    fun testWrongCardShowsTheCondition() {
        giveHand(yellowOne)

        selectFigure()
        click(handViews[0])
        click(blockadeViews[0])

        assertEquals(4, blockadeViews.size)
        assertTrue("Barrikade: eine Karte mit Machete 2 nötig." in texts)
    }

    /**
     * Without a selected figure, or with a figure that stands somewhere else, the player gets a hint.
     */
    @Test
    fun testFigureHasToBeSelectedAndNextToTheBlockade() {
        giveHand(greenTwo)

        click(blockadeViews[0])
        assertTrue("Wähle zuerst eine Figur aus." in texts)

        selectFigure()
        click(blockadeViews[3])
        assertTrue("Deine Figur muss direkt vor der Barrikade stehen." in texts)
        assertEquals(4, blockadeViews.size)
    }
}
