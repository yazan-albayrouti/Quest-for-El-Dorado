package gui

import entity.FigureId
import entity.PlayerColor
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import entity.PlayerColor.WHITE
import entity.PlayerColor.YELLOW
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
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Tests how the board scene refreshes its tokens when starting a game or moving a figure. */
class GameSceneFigureRefreshTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    /** Renders exactly one token per figure when the service starts a two-player game. */
    @Test
    fun testShowsFourTokensAfterStartingTwoPlayerGame() {
        assertTrue(scene.components.none { it is TokenView })
        assertEquals(
            listOf("S1", "S2", "S3", "S4"),
            scene.numberedStartPositions.map(scene.boardFields::getValue)
        )

        startGame(listOf(YELLOW, WHITE))

        assertEquals(4, scene.components.count { it is TokenView })
    }

    /** Replaces the previous tokens without rebuilding the board when the same scene starts a new game. */
    @Test
    fun testReplacesTwoPlayerTokensWhenStartingThreePlayerGame() {
        startGame(listOf(RED, BLUE))
        val previousTokens = scene.components.filterIsInstance<TokenView>()
        assertEquals(4, previousTokens.size)

        startGame(listOf(WHITE, BLUE, YELLOW))

        val currentTokens = scene.components.filterIsInstance<TokenView>()
        assertEquals(3, currentTokens.size)
        assertTrue(currentTokens.none { it in previousTokens })
    }

    /** Keeps the displayed tokens when the service rejects a game with duplicate player colors. */
    @Test
    fun testKeepsDisplayedTokensWhenStartIsRejected() {
        startGame(listOf(RED, BLUE))
        val previousTokens = scene.components.filterIsInstance<TokenView>()
        assertEquals(4, previousTokens.size)

        assertFailsWith<IllegalArgumentException> { startGame(listOf(RED, RED)) }

        assertEquals(previousTokens, scene.components.filterIsInstance<TokenView>())
    }

    /** Keeps the selection after overpayment and refreshes the token and hand when the retry succeeds. */
    @Test
    fun testRetriesBaseCampPaymentWithTheSelectedFigureAndCards() {
        val camp = scene.boardFields.entries.first { it.value == "C1" }.key
        val start = scene.boardFields.entries.first { (position, code) ->
            position.isAdjacentTo(camp) && code.first() in "JWV"
        }.key
        rootService.gameService.startGame(
            listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = listOf(start) + scene.numberedStartPositions.drop(1)
        )
        val game = checkNotNull(rootService.currentGame)
        val state = game.currentState
        val figure = FigureId(RED, 1)
        val token = scene.components.filterIsInstance<TokenView>().first()
        val fields = scene.boardFields.keys.zip(scene.fieldViews).toMap()
        val campView = fields.getValue(camp)
        val offsetX = token.posX - fields.getValue(start).posX
        val offsetY = token.posY - fields.getValue(start).posY
        val fan = scene.components.filterIsInstance<Pane<*>>().single { pane ->
            pane.components.any { it is CardView }
        }
        val views = fan.components.filterIsInstance<CardView>()
        val selected = state.currentPlayer.cards.first()
        val before = state.clone()

        click(token)
        click(views[0])
        click(views[1])
        click(campView)

        val error = scene.components.filterIsInstance<Label>().single { "genau 1 Handkarte" in it.text }
        assertEquals(before, state)
        assertTrue(game.undoStack.isEmpty())
        assertTrue(game.redoStack.isEmpty())
        assertEquals(views, fan.components.toList())

        click(views[1])
        click(campView)

        assertEquals(camp, state.figurePositions[figure])
        assertEquals(campView.posX + offsetX, token.posX, 0.001)
        assertEquals(campView.posY + offsetY, token.posY, 0.001)
        assertEquals(1.0, token.scaleX)
        assertTrue(state.currentPlayer.cards.none { it === selected })
        assertEquals(views.size - 1, fan.components.size)
        assertTrue(error.text.isEmpty())
    }

    /**
     * Sends a left click to a component as the board scene receives it during play.
     * @param view The field, figure or card to click.
     */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }

    /**
     * Submits a local start request so the service refreshes the scene against its displayed track.
     *
     * @param colors The requested player colors in turn order.
     * @throws IllegalArgumentException if the service rejects the requested configuration.
     */
    private fun startGame(colors: List<PlayerColor>) {
        rootService.gameService.startGame(
            playerColors = colors,
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions
        )
    }
}
