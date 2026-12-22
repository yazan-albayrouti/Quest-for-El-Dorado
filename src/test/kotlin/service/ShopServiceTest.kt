package service

import entity.Card
import entity.CardColor
import entity.CardType
import entity.GameState
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests the rules of the shop in [ShopService].
 */
class ShopServiceTest {

    private val rootService = RootService()
    private val shopService = rootService.shopService

    private val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val photographer = Card(CardColor.YELLOW, CardType.PHOTOGRAPHER, strength = 2, price = 2)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val sailor = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val jackOfAllTrades = Card(CardColor.WHITE, CardType.JACK_OF_ALL_TRADES, strength = 1, price = 2)
    private val adventurer = Card(CardColor.WHITE, CardType.ADVENTURER, strength = 2, price = 4)
    private val propPlane = Card(CardColor.WHITE, CardType.PROP_PLANE, strength = 4, price = 4, isOneTime = true)
    private val treasureChest =
        Card(CardColor.YELLOW, CardType.TREASURE_CHEST, strength = 4, price = 3, isOneTime = true)
    private val giantMachete = Card(CardColor.GREEN, CardType.GIANT_MACHETE, strength = 6, price = 3, isOneTime = true)

    /** The state of the running game. */
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState

    /** Starts a two-player game before every test. */
    @BeforeTest
    fun startGame() {
        rootService.gameService.startGame(listOf(RED, BLUE))
    }

    /** The supply is closed while all market places are taken, and open as soon as one of them is free. */
    @Test
    fun testSupplyOpensWithAFreeMarketPlace() {
        assertFalse(shopService.isSupplyOpen())

        state.shopSlots[2].clear()

        assertTrue(shopService.isSupplyOpen())
    }

    /** A market place with only one card left is still taken. */
    @Test
    fun testAlmostEmptyMarketPlaceKeepsTheSupplyClosed() {
        repeat(2) { state.shopSlots[0].removeLast() }

        assertFalse(shopService.isSupplyOpen())
    }

    /** Without chosen cards the player can only spend the coins that are already there. */
    @Test
    fun testCoinsWithoutCards() {
        assertEquals(0.0, shopService.availableCoins(emptyList()))

        state.currentPlayer.coins++

        assertEquals(1.0, shopService.availableCoins(emptyList()))
    }

    /** A yellow card is worth its strength. */
    @Test
    fun testYellowCardIsWorthItsStrength() {
        assertEquals(2.0, shopService.coinValue(photographer))
    }

    /** A white joker can be used as coins, so it is worth its strength, too. */
    @Test
    fun testJokerIsWorthItsStrength() {
        val plane = Card(CardColor.WHITE, CardType.PROP_PLANE, strength = 4, price = 4, isOneTime = true)

        assertEquals(4.0, shopService.coinValue(plane))
    }

    /** Green, blue and purple cards are worth half a coin, no matter how strong they are. */
    @Test
    fun testOtherCardsAreWorthHalfACoin() {
        val machete = Card(CardColor.GREEN, CardType.GIANT_MACHETE, strength = 6)
        val compass = Card(CardColor.PURPLE, CardType.COMPASS)

        for (card in listOf(machete, sailor, compass)) {
            assertEquals(0.5, shopService.coinValue(card))
        }
    }

    /** The example of the rules: traveler 1, photographer 2, researcher and sailor half a coin each are 4 coins. */
    @Test
    fun testValuesAreAddedLikeInTheRules() {
        assertEquals(4.0, shopService.availableCoins(listOf(traveler, photographer, researcher, sailor)))
    }

    /** Choosing cards does not play them, the hand stays the same. */
    @Test
    fun testChoosingCardsDoesNotChangeTheHand() {
        val hand = state.currentPlayer.cards.toList()

        shopService.availableCoins(hand)
        shopService.canAfford(photographer, hand)

        assertEquals(hand, state.currentPlayer.cards)
        assertTrue(state.currentPlayer.discardStack.isEmpty())
    }

    /** A card can be bought with exactly enough or more coins, but not if half a coin is missing. */
    @Test
    fun testCanAfford() {
        assertFalse(shopService.canAfford(photographer, emptyList()))
        assertFalse(shopService.canAfford(photographer, listOf(traveler, researcher)))
        assertTrue(shopService.canAfford(photographer, listOf(traveler, researcher, sailor)))
        assertTrue(shopService.canAfford(photographer, listOf(photographer, traveler)))
    }

    /** Coins that the player already has count for the price as well. */
    @Test
    fun testCanAffordWithExistingCoins() {
        state.currentPlayer.coins++

        assertTrue(shopService.canAfford(photographer, listOf(traveler)))
    }

    /** Every white joker pays its strength: the jack of all trades 1, the adventurer 2 and the propeller plane 4. */
    @Test
    fun testJokersPayTheirStrength() {
        assertEquals(1.0, shopService.coinValue(jackOfAllTrades))
        assertEquals(2.0, shopService.coinValue(adventurer))
        assertEquals(4.0, shopService.coinValue(propPlane))
    }

    /**
     * Only a one-time card that pays with its coins leaves the game. The giant machete pays half a coin
     * without its function, so it stays in the game, and so do the jokers that are not one-time cards.
     */
    @Test
    fun testOnlyOneTimeCoinCardsLeaveTheGame() {
        assertTrue(shopService.leavesGameWhenPaid(propPlane))
        assertTrue(shopService.leavesGameWhenPaid(treasureChest))
        assertFalse(shopService.leavesGameWhenPaid(adventurer))
        assertFalse(shopService.leavesGameWhenPaid(jackOfAllTrades))
        assertFalse(shopService.leavesGameWhenPaid(giantMachete))
        assertFalse(shopService.leavesGameWhenPaid(traveler))
    }

    /**
     * After a card of the supply was bought, the rest of its stack moves onto the free market place,
     * in the same order, and its place in the supply is empty.
     */
    @Test
    fun testSupplyStackMovesOntoTheFreeMarketPlace() {
        state.shopSlots[2].clear()
        val stack = state.shopSupply[0]
        stack.removeAt(stack.lastIndex)
        val rest = stack.toList()

        val place = shopService.moveSupplyStackToMarket(0)

        assertEquals(2, place)
        assertEquals(rest, state.shopSlots[2])
        assertTrue(rest.zip(state.shopSlots[2]).all { (before, after) -> before === after })
        assertTrue(state.shopSupply[0].isEmpty())
        assertEquals(12, state.shopSupply.size)
    }

    /** With several free market places, the stack moves onto the first one, from left to right. */
    @Test
    fun testStackMovesOntoTheFirstFreePlace() {
        state.shopSlots[4].clear()
        state.shopSlots[1].clear()

        val place = shopService.moveSupplyStackToMarket(3)

        assertEquals(1, place)
        assertEquals(3, state.shopSlots[1].size)
        assertTrue(state.shopSlots[4].isEmpty())
    }

    /**
     * When the last card of a supply stack was bought, its stack is empty: nothing moves,
     * the market place stays free, and the supply stays open.
     */
    @Test
    fun testEmptySupplyStackLeavesTheMarketPlaceFree() {
        state.shopSlots[0].clear()
        state.shopSupply[5].clear()

        assertNull(shopService.moveSupplyStackToMarket(5))

        assertTrue(state.shopSlots[0].isEmpty())
        assertTrue(shopService.isSupplyOpen())
    }

    /** When the moved stack takes the only free place, the market is full again and the supply closes. */
    @Test
    fun testSupplyClosesWhenTheMarketIsFullAgain() {
        state.shopSlots[3].clear()
        assertTrue(shopService.isSupplyOpen())

        shopService.moveSupplyStackToMarket(0)

        assertFalse(shopService.isSupplyOpen())
    }

    /** A place in the supply that is already empty can not fill the market a second time. */
    @Test
    fun testEmptiedSupplyPlaceCanNotMoveAgain() {
        state.shopSlots[0].clear()
        state.shopSlots[1].clear()
        shopService.moveSupplyStackToMarket(2)

        assertNull(shopService.moveSupplyStackToMarket(2))

        assertTrue(state.shopSlots[1].isEmpty())
    }

    /** While every market place is taken, no stack can move there, and nothing changes. */
    @Test
    fun testNoStackMovesIntoAFullMarket() {
        val supplyBefore = state.shopSupply.map { it.toList() }
        val marketBefore = state.shopSlots.map { it.toList() }

        assertFailsWith<IllegalArgumentException> { shopService.moveSupplyStackToMarket(0) }

        assertEquals(supplyBefore, state.shopSupply)
        assertEquals(marketBefore, state.shopSlots)
    }

    /** A stack that does not exist in the supply can not move. */
    @Test
    fun testUnknownSupplyStack() {
        state.shopSlots[0].clear()

        assertFailsWith<IllegalArgumentException> { shopService.moveSupplyStackToMarket(12) }
        assertFailsWith<IllegalArgumentException> { shopService.moveSupplyStackToMarket(-1) }
        assertTrue(state.shopSlots[0].isEmpty())
    }

    /** The views hear once where a stack moved, but nothing when nothing moved. */
    @Test
    fun testMovingAStackRefreshesTheViews() {
        val moves = mutableListOf<Pair<Int, Int>>()
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterSupplyStackMoved(supplyIndex: Int, marketIndex: Int) {
                moves.add(Pair(supplyIndex, marketIndex))
            }
        })
        state.shopSlots[4].clear()
        state.shopSupply[1].clear()

        shopService.moveSupplyStackToMarket(1)
        shopService.moveSupplyStackToMarket(7)
        assertFailsWith<IllegalArgumentException> { shopService.moveSupplyStackToMarket(8) }

        assertEquals(listOf(Pair(7, 4)), moves)
    }

    /** Without a running game there is no shop. */
    @Test
    fun testNoGameIsAnError() {
        val service = RootService().shopService

        assertFailsWith<IllegalStateException> { service.isSupplyOpen() }
        assertFailsWith<IllegalStateException> { service.availableCoins(emptyList()) }
        assertFailsWith<IllegalStateException> { service.canAfford(photographer, emptyList()) }
        assertFailsWith<IllegalStateException> { service.moveSupplyStackToMarket(0) }
    }
}
