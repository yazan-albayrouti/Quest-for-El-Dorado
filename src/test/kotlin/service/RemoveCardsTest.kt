package service

import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.Player
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Tests [ActionCardService.removeCards]. The action card is only played to allow the removal.
 */
class RemoveCardsTest {

    private val start = HexPosition(0, 0)
    private val next = HexPosition(1, 0)
    private val redFigure = FigureId(RED, 1)

    private val scientist = Card(CardColor.PURPLE, CardType.SCIENTIST, price = 4)
    private val travelLog = Card(CardColor.PURPLE, CardType.TRAVEL_LOG, price = 3, isOneTime = true)
    private val cartographer = Card(CardColor.PURPLE, CardType.CARTOGRAPHER, price = 4)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val scout = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)
    private val captain = Card(CardColor.BLUE, CardType.CAPTAIN, strength = 3)
    private val pioneer = Card(CardColor.GREEN, CardType.PIONEER, strength = 5)

    private lateinit var rootService: RootService
    private val service get() = rootService.actionCardService
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState
    private val player: Player get() = state.currentPlayer

    /** The refreshes in the order they were called. */
    private val refreshes = mutableListOf<String>()

    /** Starts a game with one jungle field in front of the first red figure and known cards. */
    @BeforeTest
    fun startGame() {
        rootService = RootService()
        val otherStarts = List(3) { HexPosition(it, 4) }
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = (listOf(start, next) + otherStarts).associateWith { "J1" },
            startPositions = listOf(start) + otherStarts
        )
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterCardPlayed() {
                refreshes += "played"
            }

            override fun refreshAfterActionCardPlayed(card: Card, drawnCards: List<Card>) {
                refreshes += "${card.type} drew ${drawnCards.map { it.type }}"
            }
        })
        player.cards = listOf(scientist, researcher, traveler)
        player.drawStack.clear()
        player.drawStack.addAll(listOf(scout, captain, pioneer))
        player.discardStack.clear()
    }

    /** All cards the player still owns, wherever they are. */
    private fun ownedCards() = player.cards + player.drawStack + player.playedCards + player.discardStack

    /** The chosen card leaves the game completely, the scientist stays in the deck. */
    @Test
    fun testRemovedCardLeavesTheGame() {
        service.playCard(scientist)

        service.removeCards(listOf(researcher))

        assertEquals(listOf(traveler, scout), player.cards)
        assertTrue(ownedCards().none { it === researcher })
        assertTrue(ownedCards().any { it === scientist })
        assertEquals(0, state.pendingRemovals)
        assertEquals("played", refreshes.last())
    }

    /** The card that was just drawn can be removed too. */
    @Test
    fun testDrawnCardCanBeRemoved() {
        service.playCard(scientist)

        service.removeCards(listOf(scout))

        assertEquals(listOf(researcher, traveler), player.cards)
    }

    /** Removing is optional: an empty list keeps all cards, and the turn goes on. */
    @Test
    fun testPlayerMayKeepAllCards() {
        service.playCard(scientist)

        service.removeCards(emptyList())

        assertEquals(3, player.cards.size)
        assertEquals(0, state.pendingRemovals)
        rootService.gameService.moveFigureWithCards(redFigure, next, listOf(researcher))
        assertEquals(next, state.figurePositions[redFigure])
    }

    /** With two equal cards only the chosen one leaves the hand. */
    @Test
    fun testOnlyTheChosenInstanceIsRemoved() {
        val twin = researcher.copy()
        player.cards = listOf(scientist, researcher, twin)
        service.playCard(scientist)

        service.removeCards(listOf(twin))

        assertEquals(2, player.cards.size)
        assertSame(researcher, player.cards.first())
    }

    /** More cards than allowed, a card chosen twice or a strange card are rejected and change nothing. */
    @Test
    fun testWrongChoicesAreRejected() {
        service.playCard(scientist)
        val hand = player.cards

        assertFailsWith<IllegalArgumentException> { service.removeCards(listOf(researcher, traveler)) }
        assertFailsWith<IllegalArgumentException> { service.removeCards(listOf(researcher.copy())) }
        // the played card has left the hand, so it can not be removed
        assertFailsWith<IllegalArgumentException> { service.removeCards(listOf(scientist)) }
        state.pendingRemovals = 2
        assertFailsWith<IllegalArgumentException> { service.removeCards(listOf(researcher, researcher)) }

        assertEquals(hand, player.cards)
        assertEquals(2, state.pendingRemovals)
    }

    /** Without an action card, or a second time after it, nothing can be removed. */
    @Test
    fun testNeedsAnActionCardBefore() {
        assertFailsWith<IllegalStateException> { service.removeCards(listOf(researcher)) }
        service.playCard(scientist)
        service.removeCards(listOf(researcher))

        assertFailsWith<IllegalStateException> { service.removeCards(listOf(traveler)) }

        assertEquals(listOf(traveler, scout), player.cards)
    }

    /** Until the player has decided, no other action is possible and nothing changes. */
    @Test
    fun testOtherActionsWaitForTheDecision() {
        player.cards = listOf(scientist, researcher, cartographer)
        service.playCard(scientist)
        val before = state.clone()
        val game = rootService.gameService

        assertFailsWith<IllegalStateException> { service.playCard(cartographer) }
        assertFailsWith<IllegalStateException> { game.moveFigureWithCards(redFigure, next, listOf(researcher)) }
        assertFailsWith<IllegalStateException> { game.moveFigure(redFigure, next) }
        assertFailsWith<IllegalStateException> { game.clearBlockade(listOf(researcher), redFigure, next) }
        assertFailsWith<IllegalStateException> { game.sellCards(setOf(0)) }
        assertFailsWith<IllegalStateException> { game.buyCard(0, fromMarket = true) }
        assertFailsWith<IllegalStateException> { game.endTurn() }

        assertEquals(before, state)
    }

    /** After the travel log, two cards can be removed at once. */
    @Test
    fun testTwoCardsCanBeRemovedAtOnce() {
        player.cards = listOf(travelLog, researcher, traveler)
        service.playCard(travelLog)

        service.removeCards(listOf(traveler, researcher))

        assertEquals(listOf(scout, captain), player.cards)
        assertEquals(listOf(pioneer), player.drawStack)
        assertEquals(listOf(scout, captain, pioneer), ownedCards())
    }

    /** With the travel log the player may also remove only one card, then the second removal is given up. */
    @Test
    fun testTravelLogMayRemoveOnlyOneCard() {
        player.cards = listOf(travelLog, researcher, traveler)
        service.playCard(travelLog)

        service.removeCards(listOf(researcher))

        assertEquals(listOf(traveler, scout, captain), player.cards)
        assertFailsWith<IllegalStateException> { service.removeCards(listOf(traveler)) }
    }

    /** The open decision belongs to the saved states, so undo brings it back. */
    @Test
    fun testOpenDecisionIsSavedForUndo() {
        service.playCard(scientist)

        service.removeCards(listOf(researcher))

        val undoStack = assertNotNull(rootService.currentGame).undoStack
        assertEquals(listOf(0, 1), undoStack.takeLast(2).map { it.pendingRemovals })
        assertEquals(listOf(researcher, traveler, scout), undoStack.last().currentPlayer.cards)
    }

    /** Without a running game nothing can be removed. */
    @Test
    fun testNeedsARunningGame() {
        assertFailsWith<IllegalStateException> { RootService().actionCardService.removeCards(emptyList()) }
    }
}
