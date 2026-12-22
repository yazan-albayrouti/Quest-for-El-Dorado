package service

import entity.ActiveCard
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.GameState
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
 * Tests [ActionCardService.takeFreeCard] with the transmitter.
 */
class TakeFreeCardTest {

    private val transmitter = Card(CardColor.PURPLE, CardType.TRANSMITTER, price = 4, isOneTime = true)
    private val scientist = Card(CardColor.PURPLE, CardType.SCIENTIST, price = 4)
    private val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val treasure = Card(CardColor.YELLOW, CardType.TREASURE_CHEST, strength = 4, price = 3, isOneTime = true)

    private lateinit var rootService: RootService
    private val service get() = rootService.actionCardService
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState
    private val player: Player get() = state.currentPlayer

    /** How often the GUI was told to show the cards again. */
    private var refreshes = 0

    /** How often the GUI was told that the remaining strength has changed. */
    private var strengthRefreshes = 0

    /** Starts a game and gives the first player a transmitter and a traveler. */
    @BeforeTest
    fun startGame() {
        rootService = RootService()
        rootService.gameService.startGame(listOf(RED, BLUE))
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterCardPlayed() {
                refreshes++
            }

            override fun refreshAfterRemainingStrengthChanged() {
                strengthRefreshes++
            }
        })
        player.cards = listOf(transmitter, traveler)
        player.discardStack.clear()
    }

    /** A card of the market is free, goes onto the discard stack, and the transmitter leaves the game. */
    @Test
    fun testTakesACardOfTheMarket() {
        val stack = state.shopSlots[2]
        val top = stack.last()
        val size = stack.size
        val drawStack = player.drawStack.toList()

        service.takeFreeCard(transmitter, 2, fromMarket = true)

        assertSame(top, player.discardStack.single())
        assertEquals(size - 1, stack.size)
        assertEquals(listOf(traveler), player.cards)
        assertEquals(drawStack, player.drawStack)
        assertTrue(player.playedCards.isEmpty())
        assertEquals(1, refreshes)
        assertEquals(0, strengthRefreshes)
    }

    /** A card of the supply can be taken although the market is full, and its stack stays in the supply. */
    @Test
    fun testTakesACardOfTheSupplyWhileTheMarketIsFull() {
        assertFalse(rootService.shopService.isSupplyOpen())
        val market = state.shopSlots.map { it.toList() }
        val stack = state.shopSupply[5]
        val top = stack.last()
        val size = stack.size

        service.takeFreeCard(transmitter, 5, fromMarket = false)

        assertSame(top, player.discardStack.single())
        assertEquals(size - 1, stack.size)
        assertEquals(market, state.shopSlots.map { it.toList() })
    }

    /** Also with a free place in the market the rest of the stack stays in the supply, because nothing was bought. */
    @Test
    fun testStackDoesNotMoveIntoAFreeMarketPlace() {
        state.shopSlots[0].clear()
        val size = state.shopSupply[0].size

        service.takeFreeCard(transmitter, 0, fromMarket = false)

        assertTrue(state.shopSlots[0].isEmpty())
        assertEquals(size - 1, state.shopSupply[0].size)
    }

    /**
     * A stack of three cards: the first one is taken for free and the stack stays in the supply,
     * the second one is bought, and then only the last one moves into the free market place.
     */
    @Test
    fun testOnlyAPurchaseMovesTheRestOfTheStack() {
        state.shopSlots[0].clear()
        val pioneers = List(3) { Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5) }
        state.shopSupply[0] = pioneers.toMutableList()

        service.takeFreeCard(transmitter, 0, fromMarket = false)
        assertEquals(2, state.shopSupply[0].size)
        assertTrue(state.shopSlots[0].isEmpty())

        player.coins = 5.0
        rootService.gameService.buyCard(0, fromMarket = false)
        assertTrue(state.shopSupply[0].isEmpty())
        assertSame(pioneers.first(), state.shopSlots[0].single())
        assertEquals(2, player.discardStack.size)
    }

    /** The free card is no purchase: it costs no coins, and the player can still buy a card in the same turn. */
    @Test
    fun testPlayerCanStillBuyACard() {
        player.cards = listOf(transmitter, treasure)

        service.takeFreeCard(transmitter, 0, fromMarket = true)
        assertFalse(player.hasBoughtCard)
        assertEquals(0.0, player.coins)

        rootService.gameService.sellCards(setOf(0))
        val cheap = state.shopSlots.indexOfFirst { it.isNotEmpty() && it.last().price <= 4 }
        rootService.gameService.buyCard(cheap, fromMarket = true)
        assertEquals(2, player.discardStack.size)
        assertTrue(player.hasBoughtCard)
    }

    /** It also works after a purchase. */
    @Test
    fun testWorksAfterAPurchase() {
        player.hasBoughtCard = true

        service.takeFreeCard(transmitter, 0, fromMarket = true)

        assertEquals(1, player.discardStack.size)
    }

    /** The last card of a market stack makes its place free, so the supply can be bought from then on. */
    @Test
    fun testLastCardFreesAMarketPlace() {
        state.shopSlots[1] = mutableListOf(traveler.copy(price = 1))
        assertFalse(rootService.shopService.isSupplyOpen())

        service.takeFreeCard(transmitter, 1, fromMarket = true)

        assertTrue(rootService.shopService.isSupplyOpen())
    }

    /** Wrong stacks and wrong cards are rejected, and the transmitter stays in the hand. */
    @Test
    fun testWrongChoicesChangeNothing() {
        state.shopSlots[0].clear()
        val before = state.clone()

        assertFailsWith<IllegalArgumentException> { service.takeFreeCard(transmitter, 0, fromMarket = true) }
        assertFailsWith<IllegalArgumentException> { service.takeFreeCard(transmitter, 6, fromMarket = true) }
        assertFailsWith<IllegalArgumentException> { service.takeFreeCard(transmitter, -1, fromMarket = false) }
        assertFailsWith<IllegalArgumentException> { service.takeFreeCard(traveler, 1, fromMarket = true) }
        assertFailsWith<IllegalArgumentException> { service.takeFreeCard(transmitter.copy(), 1, fromMarket = true) }

        assertEquals(before, state)
        assertEquals(0, refreshes)
    }

    /** The transmitter is another card, so the strength that was left of the card before is lost. */
    @Test
    fun testDropsTheRemainingStrength() {
        val before = ActiveCard(treasure, FigureId(RED, 1), terrain = 'V', remainingStrength = 2)
        state.activeCard = before

        service.takeFreeCard(transmitter, 0, fromMarket = true)

        assertNull(state.activeCard)
        assertEquals(before, assertNotNull(rootService.currentGame).undoStack.last().activeCard)
        assertEquals(1, strengthRefreshes)
    }

    /** While the player has to remove cards, no free card can be taken. */
    @Test
    fun testWaitsForAnOpenRemoval() {
        player.cards = listOf(scientist, transmitter)
        service.playCard(scientist)

        assertFailsWith<IllegalStateException> { service.takeFreeCard(transmitter, 0, fromMarket = true) }

        assertTrue(player.discardStack.isEmpty())
    }

    /** The state before is saved for undo, with the card still in the shop. */
    @Test
    fun testStateBeforeIsSaved() {
        val top = state.shopSlots[3].last()

        service.takeFreeCard(transmitter, 3, fromMarket = true)

        val saved = assertNotNull(rootService.currentGame).undoStack.last()
        assertEquals(top, saved.shopSlots[3].last())
        assertEquals(listOf(transmitter, traveler), saved.currentPlayer.cards)
    }

    /** Without a running game there is no shop. */
    @Test
    fun testNeedsARunningGame() {
        assertFailsWith<IllegalStateException> { RootService().actionCardService.takeFreeCard(transmitter, 0, true) }
    }
}
