package gui

import entity.Card
import entity.CardColor
import entity.CardType
import entity.GameState
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import gui.components.CardRemovalController
import service.Refreshable
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests the window in which the player chooses the cards to remove.
 */
class CardRemovalViewTest {

    private val rootService = RootService()
    private val removal = CardRemovalController(rootService)

    private val scientist = Card(CardColor.PURPLE, CardType.SCIENTIST, price = 4)
    private val travelLog = Card(CardColor.PURPLE, CardType.TRAVEL_LOG, price = 3, isOneTime = true)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val scout = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    /** The big cards in the window from left to right. */
    private val cards: List<CardView> get() = parts().filterIsInstance<CardView>()

    /** The texts that can be seen. */
    private val texts: List<String>
        get() = parts().filterIsInstance<Label>().filter { it.isVisible && it.text.isNotEmpty() }.map { it.text }

    /** Starts a game with known cards and connects the window like the game scene does. */
    @BeforeTest
    fun startGame() {
        rootService.gameService.startGame(listOf(RED, BLUE))
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterCardPlayed() = removal.refresh()
            override fun refreshAfterActionCardPlayed(card: Card, drawnCards: List<Card>) =
                removal.open(card, drawnCards)
        })
        state.currentPlayer.cards = listOf(scientist, researcher, traveler)
        state.currentPlayer.drawStack.add(0, scout)
    }

    /** Every part of the window, also the ones inside other panes. */
    private fun parts(view: ComponentView = removal.component): List<ComponentView> =
        listOf(view) + ((view as? Pane<*>)?.components?.flatMap { parts(it) } ?: emptyList())

    private fun click(view: ComponentView) =
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))

    /** The window shows the whole hand, names the played card and marks the drawn card as new. */
    @Test
    fun testWindowOpensWithTheHand() {
        assertFalse(removal.isVisible)

        rootService.actionCardService.playCard(scientist)

        assertTrue(removal.isVisible)
        assertEquals(3, cards.size)
        assertTrue("Wissenschaftlerin" in texts)
        assertTrue("Du hast 1 Karte gezogen." in texts)
        assertTrue("Du darfst 1 Karte für immer aus dem Spiel entfernen." in texts)
        assertEquals(1, texts.count { it == "NEU" })
        assertTrue(removal.removeButton.isDisabled)
    }

    /** Marking a card and confirming removes exactly this card and closes the window. */
    @Test
    fun testMarkedCardIsRemoved() {
        rootService.actionCardService.playCard(scientist)

        click(cards[0])
        assertTrue("1 von 1 markiert" in texts)
        assertFalse(removal.removeButton.isDisabled)
        click(removal.removeButton)

        assertEquals(listOf(traveler, scout), state.currentPlayer.cards)
        assertFalse(removal.isVisible)
    }

    /** If one card is allowed, a second click on another card moves the mark there. */
    @Test
    fun testSecondChoiceReplacesTheFirst() {
        rootService.actionCardService.playCard(scientist)

        click(cards[0])
        click(cards[2])
        assertEquals(1, texts.count { it == "✕" })
        click(removal.removeButton)

        assertEquals(listOf(researcher, traveler), state.currentPlayer.cards)
    }

    /** A second click on the same card takes the mark away again. */
    @Test
    fun testMarkCanBeTakenBack() {
        rootService.actionCardService.playCard(scientist)

        click(cards[0])
        click(cards[0])

        assertTrue("✕" !in texts)
        assertTrue(removal.removeButton.isDisabled)
    }

    /** The other button keeps all cards, even if one is marked, and closes the window. */
    @Test
    fun testAllCardsCanBeKept() {
        rootService.actionCardService.playCard(scientist)
        click(cards[0])

        click(removal.keepButton)

        assertEquals(listOf(researcher, traveler, scout), state.currentPlayer.cards)
        assertEquals(0, state.pendingRemovals)
        assertFalse(removal.isVisible)
    }

    /** With the travel log two cards can be marked and removed at once, a third one is refused. */
    @Test
    fun testTwoCardsForTheTravelLog() {
        state.currentPlayer.cards = listOf(travelLog, researcher, traveler)
        rootService.actionCardService.playCard(travelLog)
        assertTrue("Du darfst bis zu 2 Karten für immer aus dem Spiel entfernen." in texts)
        assertEquals(2, texts.count { it == "NEU" })

        click(cards[0])
        click(cards[1])
        click(cards[2])
        assertEquals(2, texts.count { it == "✕" })
        assertTrue("Mehr als 2 Karten kannst du nicht entfernen." in texts)
        click(removal.removeButton)

        assertEquals(2, state.currentPlayer.cards.size)
        assertTrue(state.currentPlayer.cards.none { it === researcher || it === traveler })
        assertFalse(removal.isVisible)
    }

    /** Also a very big hand fits into the window without overlapping cards. */
    @Test
    fun testManyCardsFitSideBySide() {
        state.currentPlayer.cards = listOf(scientist) + List(14) { researcher.copy() }

        rootService.actionCardService.playCard(scientist)

        assertEquals(15, cards.size)
        assertTrue(cards.first().posX >= 0 && cards.last().posX + cards.last().width <= 1300)
        assertTrue(cards.zipWithNext().all { (left, right) -> left.posX + left.width < right.posX })
    }

    /** The game scene opens the window after the button was clicked, and a new game closes it. */
    @Test
    fun testGameSceneOpensAndClosesTheWindow() {
        val root = RootService()
        val scene = GameScene(root)
        val start = {
            root.gameService.startGame(
                listOf(RED, BLUE), boardFields = scene.boardFields, startPositions = scene.numberedStartPositions
            )
        }
        val overlay = scene.components.last()
        start()
        val player = checkNotNull(root.currentGame).currentState.currentPlayer
        player.cards = listOf(scientist, researcher)

        root.actionCardService.playCard(scientist)
        assertTrue(overlay.isVisible)

        start()
        assertFalse(overlay.isVisible)
    }
}
