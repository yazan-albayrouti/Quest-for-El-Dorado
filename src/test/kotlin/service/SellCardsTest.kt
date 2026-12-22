package service

import entity.Card
import entity.CardColor
import entity.CardType
import entity.PlayerColor
import entity.PlayerType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Tests for the function [GameService.sellCards].
 */
class SellCardsTest {

    /**
     * Small helper that counts how often the end turn refresh was called.
     */
    private class TestRefreshable : Refreshable {
        var sellCardsCalls = 0

        override fun refreshAfterCardSold() {
            sellCardsCalls++
        }
    }

    /**
     * Helper function that creates a game.
     */
    private fun startGame(): RootService {
        val rootService = RootService()
        rootService.gameService.startGame(
            listOf(PlayerColor.RED, PlayerColor.BLUE),
            listOf(PlayerType.LOCAL, PlayerType.LOCAL)
        )
        return rootService
    }

    /**
     * Sells one yellow card.
     */
    @Test
    fun testSellOneCard() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        val soldCard = Card(CardColor.YELLOW, CardType.TRAVELER, strength=2)

        player.cards = mutableListOf(
            soldCard,
            Card(CardColor.GREEN, CardType.RESEARCHER, strength=1)
        )

        rootService.gameService.sellCards(setOf(0))

        assertEquals(1, player.cards.size)
        assertEquals(CardColor.GREEN, player.cards.single().color)
        assertEquals(listOf(soldCard), player.playedCards)
        assertEquals(2.0, player.coins)
    }

    /**
     * Sells multiple cards.
     * One is yellow and one is green.
     */
    @Test
    fun testSellMultipleCardsByIndex() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        val first = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        val second = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 3)
        val third = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
        val fourth = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)

        player.cards = mutableListOf(first, second, third, fourth)

        rootService.gameService.sellCards(setOf(1,3))

        assertEquals(listOf(first, third), player.cards)
        assertEquals(listOf(second, fourth), player.playedCards)
        assertEquals(3.5, player.coins)
    }

    /**
     * A white joker can be used as coins, so it is sold for its strength.
     */
    @Test
    fun testSellWhiteJokerForItsStrength() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        player.cards = mutableListOf(
            Card(CardColor.WHITE, CardType.ADVENTURER, strength = 2),
            Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        )

        rootService.gameService.sellCards(setOf(0, 1))

        assertEquals(2.5, player.coins)
    }

    /**
     * A propeller plane pays 4 coins and leaves the game, the other sold cards stay in the deck.
     */
    @Test
    fun testSoldPropellerPlaneLeavesTheGame() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        val plane = Card(CardColor.WHITE, CardType.PROP_PLANE, strength = 4, price = 4, isOneTime = true)
        val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        player.cards = mutableListOf(plane, researcher)

        rootService.gameService.sellCards(setOf(0, 1))

        assertEquals(4.5, player.coins)
        assertEquals(listOf(researcher), player.playedCards)
        assertTrue(plane !in player.cards)
    }

    /**
     * Selling one of two equal cards only removes the one on the given index.
     */
    @Test
    fun testSellingEqualCardsRemovesOnlySelectedIndex() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        val first = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        val second = first.clone()

        player.cards = mutableListOf(first, second)

        rootService.gameService.sellCards(setOf(0))

        assertEquals(listOf(second), player.cards)
        assertEquals(listOf(first), player.playedCards)
    }

    /**
     * A sold card reaches the discard stack at the end of the turn and not before.
     */
    @Test
    fun testSoldCardIsDiscardedAtTheEndOfTheTurn() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        val soldCard = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
        player.cards = listOf(soldCard, Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1))

        rootService.gameService.sellCards(setOf(0))
        assertTrue(player.discardStack.isEmpty())
        rootService.gameService.endTurn()

        assertEquals(listOf(soldCard), player.discardStack)
        assertTrue(player.playedCards.isEmpty())
    }

    /**
     * Selling cards adds the value of them to the existing coins of the player.
     */
    @Test
    fun testSellCardsAddsCoinsToExistingBalance() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        player.cards = mutableListOf(
            Card(CardColor.YELLOW, CardType.TRAVELER, strength = 2)
        )
        player.coins = 4.0

        rootService.gameService.sellCards(setOf(0))

        assertEquals(6.0, player.coins)
    }

    /**
     * Test if the refreshable was called.
     */
    @Test
    fun testSellCardsCallsRefresh() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        player.cards = mutableListOf(
            Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        )
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)

        rootService.gameService.sellCards(setOf(0))

        assertEquals(1, refreshable.sellCardsCalls)
    }

    /**
     * Tries to sell cards without a running game.
     */
    @Test
    fun testSellCardsWithoutGame() {
        val rootService = RootService()

        assertFailsWith<IllegalStateException> {
            rootService.gameService.sellCards(setOf(0))
        }
    }

    /**
     * Tries to sell cards without selecting any.
     */
    @Test
    fun testSellNoCards() {
        val rootService = startGame()

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.sellCards(emptySet())
        }
    }

    /**
     * Tries to sell card with invalid index.
     */
    @Test
    fun testSellWithInvalidIndex() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        player.cards = mutableListOf(
            Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        )

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.sellCards(setOf(1))
        }
    }

    /**
     * Tries to sell card with invalid negative index.
     */
    @Test
    fun testSellWithNegativeInvalidIndex() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        player.cards = mutableListOf(
            Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        )

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.sellCards(setOf(-1))
        }
    }

    /**
     * Tries to sell two cards.
     * One with valid index and one with invalid index.
     */
    @Test
    fun testSellWithValidAndInvalidIndex() {
        val rootService = startGame()
        val player = assertNotNull(rootService.currentGame).currentState.currentPlayer
        player.cards = mutableListOf(
            Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
        )

        val indices = linkedSetOf(0, 1)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.sellCards(indices)
        }
    }
}