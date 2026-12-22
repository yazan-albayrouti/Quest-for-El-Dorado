package service

import entity.ActiveCard
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.Player
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Tests [ActionCardService.playCard] with the cartographer, the compass, the scientist and the travel log.
 */
class PlayActionCardTest {

    private val cartographer = Card(CardColor.PURPLE, CardType.CARTOGRAPHER, price = 4)
    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
    private val native = Card(CardColor.PURPLE, CardType.NATIVE, price = 5)
    private val scientist = Card(CardColor.PURPLE, CardType.SCIENTIST, price = 4)
    private val travelLog = Card(CardColor.PURPLE, CardType.TRAVEL_LOG, price = 3, isOneTime = true)
    private val transmitter = Card(CardColor.PURPLE, CardType.TRANSMITTER, price = 4, isOneTime = true)
    private val scout = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)
    private val captain = Card(CardColor.BLUE, CardType.CAPTAIN, strength = 3)
    private val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    private lateinit var rootService: RootService

    /** The player whose turn it is. */
    private val player: Player get() = assertNotNull(rootService.currentGame).currentState.currentPlayer

    /** How many cards the player may still remove. */
    private val pendingRemovals: Int get() = assertNotNull(rootService.currentGame).currentState.pendingRemovals

    /** How often the GUI was told to show the cards again. */
    private var refreshes = 0

    /** The drawn cards that the GUI was told to show last. */
    private var shownCards = emptyList<Card>()

    /** How often the GUI was told that the remaining strength has changed. */
    private var strengthRefreshes = 0

    /** Starts a game and gives the first player a cartographer and a traveler. */
    @BeforeTest
    fun startGame() {
        rootService = RootService()
        rootService.gameService.startGame(listOf(RED, BLUE))
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterCardPlayed() {
                refreshes++
            }

            override fun refreshAfterActionCardPlayed(card: Card, drawnCards: List<Card>) {
                shownCards = drawnCards
            }

            override fun refreshAfterRemainingStrengthChanged() {
                strengthRefreshes++
            }
        })
        player.cards = listOf(cartographer, traveler)
        player.drawStack.clear()
        player.discardStack.clear()
    }

    /** The cartographer draws the two top cards and waits above the tableau until the end of the turn. */
    @Test
    fun testCartographerDrawsTwoCards() {
        player.drawStack.addAll(listOf(scout, captain, researcher))

        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(traveler, scout, captain), player.cards)
        assertEquals(listOf(researcher), player.drawStack)
        assertEquals(listOf(cartographer), player.playedCards)
        assertTrue(player.discardStack.isEmpty())
        assertEquals(1, refreshes)
    }

    /** The cartographer stays in the deck: after the turn it lies on the discard stack. */
    @Test
    fun testCartographerIsDiscardedAfterTheTurn() {
        player.drawStack.addAll(List(6) { researcher.copy() })
        val owner = player

        rootService.actionCardService.playCard(cartographer)
        rootService.gameService.endTurn()

        assertTrue(owner.playedCards.isEmpty())
        assertEquals(listOf(cartographer), owner.discardStack)
    }

    /** The compass draws the three top cards and leaves the game, so no stack of the player has it anymore. */
    @Test
    fun testCompassDrawsThreeCardsAndLeavesTheGame() {
        player.cards = listOf(compass, traveler)
        player.drawStack.addAll(listOf(scout, captain, researcher, cartographer))
        val owner = player

        rootService.actionCardService.playCard(compass)

        assertEquals(listOf(traveler, scout, captain, researcher), owner.cards)
        assertEquals(listOf(cartographer), owner.drawStack)
        assertTrue(owner.playedCards.isEmpty())

        rootService.gameService.endTurn()
        assertTrue(owner.discardStack.isEmpty())
        assertFalse(compass in owner.cards + owner.drawStack)
    }

    /** A compass that only pays for rubble keeps its action and goes onto the discard stack like any other card. */
    @Test
    fun testCompassAsPaymentStaysInTheDeck() {
        val start = HexPosition(0, 0)
        val rubble = HexPosition(1, 0)
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = List(4) { HexPosition(it, 4) to "J1" }.toMap() + mapOf(start to "J1", rubble to "R1"),
            startPositions = listOf(start) + List(3) { HexPosition(it, 4) }
        )
        val owner = player
        owner.cards = listOf(compass, traveler, scout, captain)

        rootService.gameService.moveFigureWithCards(FigureId(RED, 1), rubble, listOf(compass))
        assertEquals(listOf(compass), owner.playedCards)

        rootService.gameService.endTurn()
        assertEquals(listOf(compass), owner.discardStack)
    }

    /** A cartographer drawn by the compass can be played in the same turn. */
    @Test
    fun testActionCardsCanFollowEachOther() {
        player.cards = listOf(compass)
        player.drawStack.addAll(listOf(cartographer, scout, captain, researcher, traveler))

        rootService.actionCardService.playCard(compass)
        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(scout, captain, researcher, traveler), player.cards)
        assertEquals(listOf(cartographer), player.playedCards)
    }

    /** The scientist draws one card, waits above the tableau and allows to remove one card. */
    @Test
    fun testScientistDrawsOneCardAndAllowsOneRemoval() {
        player.cards = listOf(scientist, researcher, traveler)
        player.drawStack.addAll(listOf(scout, captain))

        rootService.actionCardService.playCard(scientist)

        assertEquals(listOf(researcher, traveler, scout), player.cards)
        assertEquals(listOf(captain), player.drawStack)
        assertEquals(listOf(scientist), player.playedCards)
        assertEquals(1, pendingRemovals)
        assertEquals(1, refreshes)
        assertEquals(listOf(scout), shownCards)
    }

    /** The travel log draws two cards and allows to remove two cards. */
    @Test
    fun testTravelLogDrawsTwoCardsAndAllowsTwoRemovals() {
        player.cards = listOf(travelLog, researcher, traveler)
        player.drawStack.addAll(listOf(scout, captain, cartographer))

        rootService.actionCardService.playCard(travelLog)

        assertEquals(listOf(researcher, traveler, scout, captain), player.cards)
        assertEquals(listOf(cartographer), player.drawStack)
        assertEquals(2, pendingRemovals)
    }

    /** The travel log is gone even if the player keeps all cards. */
    @Test
    fun testTravelLogLeavesTheGameWithoutARemoval() {
        player.cards = listOf(travelLog, researcher)
        player.drawStack.addAll(listOf(scout, captain, cartographer))

        rootService.actionCardService.playCard(travelLog)
        rootService.actionCardService.removeCards(emptyList())

        assertEquals(listOf(researcher, scout, captain), player.cards)
        assertFalse(travelLog in player.cards + player.drawStack + player.playedCards + player.discardStack)
    }

    /** With only one card in the hand after drawing, only one card can be removed. */
    @Test
    fun testNotMoreRemovalsThanCards() {
        player.cards = listOf(travelLog)
        player.drawStack.add(scout)

        rootService.actionCardService.playCard(travelLog)

        assertEquals(1, pendingRemovals)
    }

    /** If no card is in the hand after drawing, there is nothing to decide. */
    @Test
    fun testEmptyHandNeedsNoDecision() {
        player.cards = listOf(scientist)

        rootService.actionCardService.playCard(scientist)

        assertEquals(0, pendingRemovals)
        rootService.gameService.endTurn()
    }

    /** With one card left, that card is drawn first and then the shuffled discard stack is used. */
    @Test
    fun testDiscardStackIsShuffledWhenDrawStackRunsOut() {
        player.drawStack.add(scout)
        player.discardStack.addAll(listOf(captain, captain.copy()))

        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(traveler, scout, captain), player.cards)
        assertEquals(listOf(captain), player.drawStack)
        assertTrue(player.discardStack.isEmpty())
    }

    /** Cards that were played in this turn are not shuffled into the draw stack. */
    @Test
    fun testPlayedCardsAreNotDrawnAgain() {
        player.playedCards.add(researcher)

        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(traveler), player.cards)
        assertEquals(listOf(researcher, cartographer), player.playedCards)
    }

    /** If only one card is left in both stacks, the player draws just this one. */
    @Test
    fun testDrawsFewerCardsWhenBothStacksAreEmpty() {
        player.discardStack.add(scout)

        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(traveler, scout), player.cards)
        assertTrue(player.drawStack.isEmpty())
    }

    /** With two equal cartographers only the chosen one is played, so the second one can follow. */
    @Test
    fun testOnlyTheChosenCardIsPlayed() {
        val second = cartographer.copy()
        player.cards = listOf(cartographer, second)
        player.drawStack.addAll(listOf(scout, captain, researcher, traveler))

        rootService.actionCardService.playCard(second)
        assertSame(cartographer, player.cards.first())
        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(scout, captain, researcher, traveler), player.cards)
        assertEquals(2, player.playedCards.size)
    }

    /** The drawn cards can be used in the same turn, here to pay in the shop. */
    @Test
    fun testDrawnCardsCanBeUsedInTheSameTurn() {
        player.drawStack.addAll(listOf(scout, captain))

        rootService.actionCardService.playCard(cartographer)
        rootService.gameService.sellCards(setOf(2))

        assertEquals(listOf(traveler, scout), player.cards)
        assertEquals(0.5, player.coins)
    }

    /** A card that was sold in this turn is not drawn again, also when the draw stack is empty. */
    @Test
    fun testSoldCardIsNotDrawnInTheSameTurn() {
        player.discardStack.add(scout)

        rootService.gameService.sellCards(setOf(1))
        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(scout), player.cards)
        assertEquals(listOf(traveler, cartographer), player.playedCards)
        assertEquals(1.0, player.coins)
    }

    /** The state before the action is saved for undo. */
    @Test
    fun testStateBeforeIsSaved() {
        val game = assertNotNull(rootService.currentGame)
        game.redoStack.add(game.currentState.clone())
        player.drawStack.addAll(listOf(scout, captain))

        rootService.actionCardService.playCard(cartographer)

        assertEquals(listOf(cartographer, traveler), game.undoStack.last().currentPlayer.cards)
        assertTrue(game.redoStack.isEmpty())
    }

    /** A card that is not in the hand, also an equal copy, can not be played and changes nothing. */
    @Test
    fun testCardMustBeInTheHand() {
        player.drawStack.addAll(listOf(scout, captain))

        assertFailsWith<IllegalArgumentException> { rootService.actionCardService.playCard(cartographer.copy()) }

        assertEquals(listOf(cartographer, traveler), player.cards)
        assertEquals(2, player.drawStack.size)
        assertEquals(0, refreshes)
    }

    /** Every action card is another card, so the strength that was left of the card before is lost. */
    @Test
    fun testDropsTheRemainingStrength() {
        val before = ActiveCard(scout, FigureId(RED, 1), terrain = 'J', remainingStrength = 1)
        assertNotNull(rootService.currentGame).currentState.activeCard = before

        rootService.actionCardService.playCard(cartographer)

        val game = assertNotNull(rootService.currentGame)
        assertNull(game.currentState.activeCard)
        assertEquals(before, game.undoStack.last().activeCard)
        assertEquals(1, strengthRefreshes)
    }

    /** The transmitter needs a card from the shop, so it can not be played without one and stays in the hand. */
    @Test
    fun testTransmitterNeedsACardFromTheShop() {
        player.cards = listOf(transmitter, traveler)
        assertTrue(rootService.actionCardService.hasAction(transmitter))
        assertTrue(rootService.actionCardService.needsShopCard(transmitter))
        assertFalse(rootService.actionCardService.needsShopCard(cartographer))

        assertFailsWith<IllegalArgumentException> { rootService.actionCardService.playCard(transmitter) }

        assertEquals(listOf(transmitter, traveler), player.cards)
    }

    /** A card without an action can not be played this way. */
    @Test
    fun testCardWithoutActionIsRejected() {
        assertFalse(rootService.actionCardService.hasAction(traveler))
        assertTrue(rootService.actionCardService.hasAction(cartographer))
        assertTrue(rootService.actionCardService.hasAction(compass))

        assertFailsWith<IllegalArgumentException> { rootService.actionCardService.playCard(traveler) }

        assertEquals(listOf(cartographer, traveler), player.cards)
    }

    /** The native needs a field on the board, so it can not be played without one and stays in the hand. */
    @Test
    fun testNativeNeedsAField() {
        player.cards = listOf(native, traveler)
        assertTrue(rootService.actionCardService.hasAction(native))
        assertTrue(rootService.actionCardService.needsTarget(native))
        assertFalse(rootService.actionCardService.needsTarget(cartographer))

        assertFailsWith<IllegalArgumentException> { rootService.actionCardService.playCard(native) }

        assertEquals(listOf(native, traveler), player.cards)
    }

    /** Without a running game nothing can be played. */
    @Test
    fun testNeedsARunningGame() {
        assertFailsWith<IllegalStateException> { RootService().actionCardService.playCard(cartographer) }
    }
}
