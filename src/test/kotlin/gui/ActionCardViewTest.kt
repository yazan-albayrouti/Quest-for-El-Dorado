package gui

import entity.Card
import entity.CardColor
import entity.CardType
import entity.Player
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.gamecomponentviews.HexagonView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests the button that plays a purple card from the hand.
 */
class ActionCardViewTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    private val cartographer = Card(CardColor.PURPLE, CardType.CARTOGRAPHER, price = 4)
    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    private val player: Player get() = checkNotNull(rootService.currentGame).currentState.currentPlayer

    private val playButton: Button
        get() = scene.components.filterIsInstance<Button>().single { it.text == "Karte spielen" }

    /** The hand cards in the fan from left to right. */
    private val handViews: List<CardView>
        get() = scene.components.filterIsInstance<Pane<*>>()
            .first { pane -> pane.components.isNotEmpty() && pane.components.all { it is CardView } }
            .components.filterIsInstance<CardView>()

    /** Starts a game with a cartographer and a researcher in the hand. */
    @BeforeTest
    fun startGame() {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions
        )
        player.cards = listOf(cartographer, researcher)
        scene.refreshAfterCardPlayed()
    }

    private fun click(view: ComponentView) =
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))

    /** The button only shows up while the cartographer is the one selected card. */
    @Test
    fun testButtonFollowsTheSelection() {
        assertFalse(playButton.isVisible)

        click(handViews[0])
        assertTrue(playButton.isVisible)

        click(handViews[1])
        assertFalse(playButton.isVisible, "two cards are a payment, not an action")

        click(handViews[0])
        assertFalse(playButton.isVisible, "a researcher has no action")

        click(handViews[1])
        assertFalse(playButton.isVisible)
    }

    /** Selecting the card hides its description, so it does not cover the button. */
    @Test
    fun testDescriptionMakesRoomForTheButton() {
        val panel = scene.components.filterIsInstance<CardInfoPanel>().single()
        checkNotNull(handViews[0].onMouseEntered)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
        assertNotNull(panel.shownInfo)

        click(handViews[0])

        assertNull(panel.shownInfo)
    }

    /** A click on the button draws two cards, shows them in the hand and hides the button again. */
    @Test
    fun testButtonPlaysTheCard() {
        click(handViews[0])

        click(playButton)

        assertEquals(3, player.cards.size)
        assertEquals(3, handViews.size)
        assertEquals(listOf(cartographer), player.playedCards)
        assertFalse(playButton.isVisible)
    }

    /** The button also plays the compass: three new cards are shown and the compass is gone. */
    @Test
    fun testButtonPlaysTheCompass() {
        player.cards = listOf(compass, researcher)
        scene.refreshAfterCardPlayed()
        click(handViews[0])

        click(playButton)

        assertEquals(4, handViews.size)
        assertFalse(compass in player.cards + player.playedCards)
        assertFalse(playButton.isVisible)
    }

    /** The button covers no field of the board and stays above the tableau. */
    @Test
    fun testButtonCoversNothing() {
        assertTrue(playButton.posY + playButton.height <= GuiConstants.TABLEAU_Y)

        val covered = scene.components.filterIsInstance<HexagonView>().filter {
            it.posX < playButton.posX + playButton.width && playButton.posX < it.posX + it.width &&
                it.posY < playButton.posY + playButton.height && playButton.posY < it.posY + it.height
        }
        assertTrue(covered.isEmpty())
    }

    /** While the shop is open the button is hidden, and it comes back with the hand. */
    @Test
    fun testButtonIsHiddenBehindTheShop() {
        click(handViews[0])

        click(scene.components.filterIsInstance<Button>().first { it.text == "Markt" })
        assertFalse(playButton.isVisible)

        scene.shopPaneController.close()
        assertTrue(playButton.isVisible)
    }

    /** The next player does not see the button of the player before. */
    @Test
    fun testButtonIsHiddenAfterTheTurn() {
        click(handViews[0])

        rootService.gameService.endTurn()

        assertFalse(playButton.isVisible)
    }
}
