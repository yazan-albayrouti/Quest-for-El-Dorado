package gui

import entity.Card
import entity.CardColor
import entity.CardType
import entity.GameState
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import gui.components.FreeCardController
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Tests the window in which the transmitter takes a free card from the shop.
 */
class FreeCardViewTest {

    private val rootService = RootService()
    private val window = FreeCardController(rootService)

    private val transmitter = Card(CardColor.PURPLE, CardType.TRANSMITTER, price = 4, isOneTime = true)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    /** The top cards in the window, first the market and then the supply. */
    private val cards: List<CardView> get() = parts(window.component).filterIsInstance<CardView>()

    /** The texts in the window. */
    private val texts: List<String>
        get() = parts(window.component).filterIsInstance<Label>().map { it.text }.filter { it.isNotEmpty() }

    /** Starts a game with a transmitter in the hand and without sounds. */
    @BeforeTest
    fun startGame() {
        CardSounds.player = {}
        rootService.gameService.startGame(listOf(RED, BLUE))
        state.currentPlayer.cards = listOf(transmitter, researcher)
        state.currentPlayer.discardStack.clear()
    }

    /** Turns the sounds on again. */
    @AfterTest
    fun resetSounds() {
        CardSounds.player = CardSounds::playLoud
    }

    /** Every part of a view, also the ones inside other panes. */
    private fun parts(view: ComponentView): List<ComponentView> =
        listOf(view) + ((view as? Pane<*>)?.components?.flatMap { parts(it) } ?: emptyList())

    private fun click(view: ComponentView) =
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))

    /** All 6 stacks of the market and all 12 stacks of the supply are shown, and nothing is chosen yet. */
    @Test
    fun testShowsTheWholeShop() {
        window.open(transmitter)

        assertTrue(window.isVisible)
        assertEquals(18, cards.size)
        assertTrue("Fernsprech-Gerät" in texts)
        assertTrue("Markt" in texts && "Vorrat" in texts)
        assertTrue(window.takeButton.isDisabled)
    }

    /** Clicking a card describes it, and the button takes exactly this card for free. */
    @Test
    fun testTakesTheChosenMarketCard() {
        val top = Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5)
        state.shopSlots[1] = mutableListOf(top)
        window.open(transmitter)

        click(cards[1])
        val name = rootService.cardInfoService.nameOf(top.type)
        assertTrue("$name (sonst 5 Münzen)" in texts)
        click(window.takeButton)

        assertSame(top, state.currentPlayer.discardStack.single())
        assertEquals(listOf(researcher), state.currentPlayer.cards)
        assertFalse(window.isVisible)
    }

    /** One coin is written in the singular. */
    @Test
    fun testCardForOneCoin() {
        state.shopSlots[0] = mutableListOf(Card(CardColor.GREEN, CardType.SCOUT, strength = 2, price = 1))
        window.open(transmitter)

        click(cards[0])

        assertTrue(texts.any { it.endsWith("(sonst 1 Münze)") })
    }

    /** A card of the supply can be taken too, also after another card was chosen first. */
    @Test
    fun testLastChoiceCounts() {
        val top = state.shopSupply[11].last()
        window.open(transmitter)

        click(cards[0])
        click(cards[17])
        click(window.takeButton)

        assertSame(top, state.currentPlayer.discardStack.single())
    }

    /** After cancelling the transmitter is still in the hand and the shop is unchanged. */
    @Test
    fun testCancelKeepsTheTransmitter() {
        val before = state.clone()
        window.open(transmitter)
        click(cards[4])
        assertTrue(window.isVisible)

        click(window.cancelButton)

        assertFalse(window.isVisible)
        assertEquals(before, state)
    }

    /** An empty stack is not shown, and the other cards still belong to the right stacks. */
    @Test
    fun testEmptyStacksAreLeftOut() {
        state.shopSlots[0].clear()
        val top = state.shopSlots[1].last()
        window.open(transmitter)
        assertEquals(17, cards.size)

        click(cards[0])
        click(window.takeButton)

        assertSame(top, state.currentPlayer.discardStack.single())
    }

    /** The cards do not overlap and lie inside the window. */
    @Test
    fun testCardsLieNextToEachOther() {
        window.open(transmitter)

        val views = cards
        assertTrue(views.all { it.posX >= 0 && it.posX + it.width <= 1560 })
        for ((index, first) in views.withIndex()) {
            assertTrue(views.drop(index + 1).none {
                it.posX < first.posX + first.width && first.posX < it.posX + it.width &&
                    it.posY < first.posY + first.height && first.posY < it.posY + it.height
            })
        }
    }

    /** In the game the button of the hand opens the window, and the card is only used when one is taken. */
    @Test
    fun testPlayButtonOpensTheWindow() {
        val root = RootService()
        val scene = GameScene(root)
        root.gameService.startGame(
            listOf(RED, BLUE), boardFields = scene.boardFields, startPositions = scene.numberedStartPositions
        )
        val player = checkNotNull(root.currentGame).currentState.currentPlayer
        player.cards = listOf(transmitter, researcher)
        scene.refreshAfterCardPlayed()
        val hand = scene.components.filterIsInstance<Pane<*>>()
            .first { pane -> pane.components.isNotEmpty() && pane.components.all { it is CardView } }

        click(hand.components.first())
        click(scene.components.filterIsInstance<Button>().single { it.text == "Karte spielen" })

        val opened = scene.components.single { view ->
            view.isVisible && parts(view).any { it is Button && it.text == "Karte nehmen" }
        }
        assertEquals(listOf(transmitter, researcher), player.cards)
        click(parts(opened).filterIsInstance<CardView>().first())
        click(parts(opened).single { it is Button && it.text == "Karte nehmen" })
        assertEquals(listOf(researcher), player.cards)
        assertFalse(opened.isVisible)
    }
}
