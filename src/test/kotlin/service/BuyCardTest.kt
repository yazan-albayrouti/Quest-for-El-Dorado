package service

import entity.Card
import entity.CardColor
import entity.CardType
import entity.GameState
import entity.PlayerColor
import entity.PlayerType
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Tests for the function [GameService.buyCard].
 */
class BuyCardTest {

    private val scout = Card(CardColor.GREEN, CardType.SCOUT, strength = 2, price = 1)
    private val photographer = Card(CardColor.YELLOW, CardType.PHOTOGRAPHER, strength = 2, price = 2)
    private val captain = Card(CardColor.BLUE, CardType.CAPTAIN, strength = 3, price = 4)

    private lateinit var rootService: RootService

    /** The state of the running game. */
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState

    /**
     * Small helper that counts how often the buy refresh was called.
     */
    private class TestRefreshable : Refreshable {
        var buyCalls = 0

        override fun refreshAfterCardBought() {
            buyCalls++
        }
    }

    /**
     * Starts a game with two local players before every test.
     * The market has a scout stack and a photographer stack, the supply has one captain stack.
     */
    @BeforeTest
    fun startGame() {
        rootService = RootService()
        rootService.gameService.startGame(
            listOf(PlayerColor.RED, PlayerColor.BLUE),
            listOf(PlayerType.LOCAL, PlayerType.LOCAL)
        )
        state.shopSlots.clear()
        state.shopSlots.add(MutableList(3) { scout.clone() })
        state.shopSlots.add(MutableList(3) { photographer.clone() })
        state.shopSupply.clear()
        state.shopSupply.add(MutableList(3) { captain.clone() })
    }

    /**
     * Buying from the market takes the price from the coins and puts the card onto the discard stack.
     */
    @Test
    fun testBuyFromMarket() {
        val player = state.currentPlayer
        player.coins = 3.0

        rootService.gameService.buyCard(stackIndex = 1, fromMarket = true)

        assertEquals(1.0, player.coins)
        assertEquals(photographer, player.discardStack.last())
        assertEquals(2, state.shopSlots[1].size)
        assertEquals(3, state.shopSlots[0].size)
    }

    /**
     * Exactly as many coins as the price are enough, and half coins are kept.
     */
    @Test
    fun testCoinsJustEnoughAndHalfCoins() {
        val player = state.currentPlayer
        player.coins = 2.5

        rootService.gameService.buyCard(stackIndex = 1, fromMarket = true)

        assertEquals(0.5, player.coins)
    }

    /**
     * With too few coins nothing can be bought and nothing changes.
     */
    @Test
    fun testNotEnoughCoins() {
        val player = state.currentPlayer
        player.coins = 1.5
        val discardBefore = player.discardStack.toList()

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.buyCard(stackIndex = 1, fromMarket = true)
        }

        assertEquals(1.5, player.coins)
        assertEquals(discardBefore, player.discardStack)
        assertEquals(3, state.shopSlots[1].size)
    }

    /**
     * Buying the last card of a market stack leaves an empty place in the market.
     */
    @Test
    fun testLastCardLeavesEmptyPlace() {
        repeat(2) { state.shopSlots[0].removeAt(0) }
        state.currentPlayer.coins = 1.0

        rootService.gameService.buyCard(stackIndex = 0, fromMarket = true)

        assertTrue(state.shopSlots[0].isEmpty())
        assertEquals(0.0, state.currentPlayer.coins)
    }

    /**
     * An empty stack can not be bought from.
     */
    @Test
    fun testEmptyStackCanNotBeBought() {
        state.shopSlots[0].clear()
        state.currentPlayer.coins = 10.0

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.buyCard(stackIndex = 0, fromMarket = true)
        }
        assertEquals(10.0, state.currentPlayer.coins)
    }

    /**
     * Only one card may be bought per turn: a second purchase is refused and nothing changes.
     */
    @Test
    fun testOnlyOneCardPerTurn() {
        val player = state.currentPlayer
        player.coins = 10.0
        rootService.gameService.buyCard(stackIndex = 0, fromMarket = true)
        val discardAfterFirst = player.discardStack.toList()

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.buyCard(stackIndex = 1, fromMarket = true)
        }

        assertEquals(9.0, player.coins)
        assertEquals(discardAfterFirst, player.discardStack)
        assertEquals(3, state.shopSlots[1].size)
    }

    /**
     * The supply can not be used while every place in the market has cards.
     */
    @Test
    fun testSupplyLockedWhileMarketIsFull() {
        state.currentPlayer.coins = 10.0

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.buyCard(stackIndex = 0, fromMarket = false)
        }

        assertEquals(10.0, state.currentPlayer.coins)
        assertEquals(3, state.shopSupply[0].size)
    }

    /**
     * When a place in the market is empty, a card of the supply can be bought,
     * and the other cards of that stack move onto the empty place.
     */
    @Test
    fun testSupplyCardMovesStackToEmptyPlace() {
        val player = state.currentPlayer
        state.shopSlots[0].clear()
        player.coins = 4.0

        rootService.gameService.buyCard(stackIndex = 0, fromMarket = false)

        assertEquals(0.0, player.coins)
        assertEquals(captain, player.discardStack.last())
        assertEquals(listOf(captain, captain), state.shopSlots[0])
        assertTrue(state.shopSupply[0].isEmpty())
    }

    /**
     * Buying from the supply first tells the views about the bought card and then about the moved stack,
     * so the shop is built again before the stack slides into the market.
     */
    @Test
    fun testSupplyBuyRefreshesInOrder() {
        val calls = mutableListOf<String>()
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterCardBought() {
                calls.add("bought")
            }

            override fun refreshAfterSupplyStackMoved(supplyIndex: Int, marketIndex: Int) {
                calls.add("moved $supplyIndex to $marketIndex")
            }
        })
        state.shopSlots[1].clear()
        state.currentPlayer.coins = 4.0

        rootService.gameService.buyCard(stackIndex = 0, fromMarket = false)

        assertEquals(listOf("bought", "moved 0 to 1"), calls)
    }

    /**
     * Buying the last card of a supply stack moves nothing, so the market place stays free.
     */
    @Test
    fun testLastSupplyCardLeavesThePlaceFree() {
        state.shopSlots[0].clear()
        state.shopSupply[0].apply { while (size > 1) removeAt(0) }
        state.currentPlayer.coins = 4.0

        rootService.gameService.buyCard(stackIndex = 0, fromMarket = false)

        assertTrue(state.shopSlots[0].isEmpty())
        assertTrue(state.shopSupply[0].isEmpty())
    }

    /**
     * Only the current player pays and gets the card.
     */
    @Test
    fun testOnlyCurrentPlayerBuys() {
        val other = state.players.first { it != state.currentPlayer }
        val otherDiscard = other.discardStack.toList()
        state.currentPlayer.coins = 1.0

        rootService.gameService.buyCard(stackIndex = 0, fromMarket = true)

        assertEquals(0.0, other.coins)
        assertEquals(otherDiscard, other.discardStack)
        assertEquals(scout, state.currentPlayer.discardStack.last())
    }

    /**
     * A stack that does not exist can not be bought from.
     */
    @Test
    fun testUnknownStack() {
        state.currentPlayer.coins = 10.0

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.buyCard(stackIndex = 6, fromMarket = true)
        }
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.buyCard(stackIndex = -1, fromMarket = false)
        }
    }

    /**
     * Buying calls the refresh exactly once.
     */
    @Test
    fun testBuyCallsRefresh() {
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)
        state.currentPlayer.coins = 1.0

        rootService.gameService.buyCard(stackIndex = 0, fromMarket = true)

        assertEquals(1, refreshable.buyCalls)
    }

    /**
     * Without a running game no card can be bought.
     */
    @Test
    fun testBuyWithoutGame() {
        assertFailsWith<IllegalStateException> {
            RootService().gameService.buyCard(stackIndex = 0, fromMarket = true)
        }
    }
}
