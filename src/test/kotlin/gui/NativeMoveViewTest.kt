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
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests how the player chooses a field or a blockade for the native on the board.
 */
class NativeMoveViewTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    private val native = Card(CardColor.PURPLE, CardType.NATIVE, price = 5)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val redFigure = FigureId(RED, 1)
    private val secondRedFigure = FigureId(RED, 2)

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState
    private val targets: Set<HexPosition> get() = rootService.actionCardService.nativeTargets()

    /** The hexagon of every field, in the order of the fields. */
    private val fields: Map<HexPosition, HexagonView>
        get() = scene.boardFields.keys.zip(scene.components.flatMap { parts(it) }.filterIsInstance<HexagonView>())
            .toMap()

    private val handViews: List<CardView>
        get() = scene.components.filterIsInstance<Pane<*>>()
            .first { pane -> pane.components.isNotEmpty() && pane.components.all { it is CardView } }
            .components.filterIsInstance<CardView>()

    /** The button above the tableau, it is called "Abbrechen" while a field is chosen. */
    private val playButton: Button
        get() = scene.components.filterIsInstance<Button>().single { it.text in listOf("Karte spielen", "Abbrechen") }

    /** Starts a game for two with a native and a researcher in the hand of the first player. */
    @BeforeTest
    fun startGame() {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions,
            blockadeCount = scene.blockadeCount,
            boardTiles = scene.boardTiles
        )
        state.currentPlayer.cards = listOf(native, researcher)
        scene.refreshAfterCardPlayed()
    }

    /** Every part of a view, also the ones inside panes. */
    private fun parts(view: ComponentView): List<ComponentView> =
        listOf(view) + ((view as? Pane<*>)?.components?.flatMap { parts(it) } ?: emptyList())

    private fun click(view: ComponentView) =
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))

    /** Selects the native and clicks the button above the tableau. */
    private fun playNative() {
        click(handViews[0])
        click(playButton)
    }

    /** The fields that can be chosen and the own figures stay bright, all others get dark. */
    @Test
    fun testTargetsStayBright() {
        playNative()

        val own = state.figurePositions.filterKeys { it.color == RED }.values
        for ((position, view) in fields) {
            assertEquals(position in targets || position in own, view.opacity == 1.0, "$position")
        }
        assertEquals("Abbrechen", playButton.text)
        assertTrue(scene.errorLabel.text.startsWith("Klicke auf ein helles Feld"))
    }

    /** A click on a bright field moves the figure next to it, and the board looks as usual again. */
    @Test
    fun testClickOnAFieldPlaysTheCard() {
        playNative()
        val target = rootService.actionCardService.nativeTargets(redFigure)
            .first { it !in rootService.actionCardService.nativeTargets(secondRedFigure) }

        click(fields.getValue(target))

        assertEquals(target, state.figurePositions[redFigure])
        assertEquals(listOf(researcher), state.currentPlayer.cards)
        assertTrue(fields.values.all { it.opacity == 1.0 })
        assertFalse(playButton.isVisible)
        assertEquals("", scene.errorLabel.text)
    }

    /** A dark field can not be chosen, and the choice goes on. */
    @Test
    fun testDarkFieldIsRejected() {
        playNative()
        val before = state.clone()

        click(fields.getValue(scene.boardFields.keys.first { it !in targets }))

        assertEquals(before, state)
        assertEquals("Dieses Feld kannst du nicht erreichen.", scene.errorLabel.text)
        assertEquals("Abbrechen", playButton.text)
    }

    /** The second click on the button cancels, and the card stays in the hand. */
    @Test
    fun testCancel() {
        playNative()
        assertTrue(fields.values.any { it.opacity < 1.0 })

        click(playButton)

        assertTrue(fields.values.all { it.opacity == 1.0 })
        assertEquals("Karte spielen", playButton.text)
        assertEquals(listOf(native, researcher), state.currentPlayer.cards)
    }

    /** If both figures could enter the same field, the player has to select one of them first. */
    @Test
    fun testTwoFiguresNextToTheSameField() {
        val target = scene.boardFields.entries.first { (position, code) ->
            code.startsWith("J") && scene.boardTiles[position] == 0 && neighbours(position).size >= 2
        }.key
        val (first, second) = neighbours(target)
        rootService.currentGame?.currentState?.figurePositions?.putAll(
            mapOf(redFigure to first, secondRedFigure to second)
        )
        playNative()

        click(fields.getValue(target))
        assertEquals("Wähle zuerst die Figur aus, die ziehen soll.", scene.errorLabel.text)

        // the tokens are added in the order of the figure positions
        val index = state.figurePositions.keys.indexOf(secondRedFigure)
        click(scene.components.filterIsInstance<TokenView>()[index])
        click(fields.getValue(target))

        assertEquals(target, state.figurePositions[secondRedFigure])
        assertEquals(first, state.figurePositions[redFigure])
    }

    /** The free jungle fields of the start board next to a field. */
    private fun neighbours(position: HexPosition): List<HexPosition> =
        scene.boardFields.filter { (other, code) ->
            code.startsWith("J") && scene.boardTiles[other] == 0 && other.isAdjacentTo(position)
        }.keys.toList()

    /** A click on a blockade next to the figure clears it, and the figure stays. */
    @Test
    fun testClickOnABlockadeClearsIt() {
        val blockade: Blockade = state.blockades.first { it.boardBefore == 1 }
        val place = scene.boardFields.keys.first { position ->
            scene.boardTiles[position] == 1 && scene.boardFields[position] != "M" &&
                scene.boardFields.keys.any { rootService.gameService.blockadeBetween(position, it) == blockade }
        }
        state.figurePositions[redFigure] = place
        // only the views of the blockades are turned and can be clicked
        val blockadeViews = scene.components.filterIsInstance<Label>()
            .filter { it.rotation != 0.0 && it.onMouseClicked != null }
        playNative()
        val bright = blockadeViews.single { it.opacity == 1.0 }

        click(bright)

        assertFalse(blockade in state.blockades)
        assertEquals(listOf(blockade), state.currentPlayer.collectedBlockades)
        assertEquals(place, state.figurePositions[redFigure])
        assertTrue(blockadeViews.all { it.opacity == 1.0 })
    }

    /** Another selected card, the open shop and the end of the turn end the choice. */
    @Test
    fun testOtherActionsEndTheChoice() {
        val actions = listOf(
            { click(handViews[1]) },
            { click(scene.components.filterIsInstance<Button>().first { it.text == "Markt" }) },
            { rootService.gameService.endTurn() }
        )
        for (action in actions) {
            startGame()
            playNative()
            assertTrue(fields.values.any { it.opacity < 1.0 })

            action()

            assertTrue(fields.values.all { it.opacity == 1.0 })
        }
    }

    /** Without any target the board stays as it is and the player is told why. */
    @Test
    fun testNoTarget() {
        val mountain = scene.boardFields.keys.first { scene.boardFields[it] == "M" }
        rootService.currentGame = checkNotNull(rootService.currentGame).copy(boardFields = mapOf(mountain to "M"))

        playNative()

        assertEquals("Gerade ist kein Nachbarfeld frei.", scene.errorLabel.text)
        assertEquals("Karte spielen", playButton.text)
        assertTrue(fields.values.all { it.opacity == 1.0 })
    }
}
