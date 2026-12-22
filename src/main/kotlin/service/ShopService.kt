package service

import entity.Card
import entity.CardColor
import entity.GameState

/**
 * Service that knows the rules of the shop: which cards are for sale and what the hand cards are worth.
 *
 * @property rootService The [RootService] that holds the current game.
 */
class ShopService(private val rootService: RootService) {

    /**
     * Checks if the cards of the supply are for sale. At the beginning only the cards in the market can be bought.
     * As soon as one of its places is free, every card can be bought, also from the supply.
     *
     * @return True if at least one place in the market is free.
     *
     * @throws IllegalStateException if no game is running.
     */
    fun isSupplyOpen(): Boolean = currentState().shopSlots.any { it.isEmpty() }

    /**
     * Computes how many coins the current player can spend: the coins the player already has
     * and the value of the hand cards that are chosen to pay.
     *
     * @param payment The hand cards that are chosen to pay. They stay in the hand.
     *
     * @return The number of coins, which can end with a half coin.
     *
     * @throws IllegalStateException if no game is running.
     */
    fun availableCoins(payment: List<Card>): Double =
        currentState().currentPlayer.coins + payment.sumOf { coinValue(it) }

    /**
     * Checks if the current player has enough coins for a card.
     *
     * @param card The card the player wants to buy.
     * @param payment The hand cards that are chosen to pay.
     *
     * @return True if the coins are at least the price of the card.
     *
     * @throws IllegalStateException if no game is running.
     */
    fun canAfford(card: Card, payment: List<Card>): Boolean = availableCoins(payment) >= card.price

    /**
     * Returns what a card is worth when it is used to pay. A card with a coin symbol is worth its strength.
     * A white joker can be used as coins, so it is worth its strength as well. Every other card is half a coin.
     *
     * @param card The card that is used to pay.
     *
     * @return The value of the card in coins.
     */
    fun coinValue(card: Card): Double = when (card.color) {
        CardColor.YELLOW, CardColor.WHITE -> card.strength.toDouble()
        else -> HALF_COIN
    }

    /**
     * Checks if a card leaves the game after it was used to pay. A one-time card leaves the game when its
     * function is used. For a card with a coin symbol and for a white joker, paying with its strength is
     * that function, for example a propeller plane that pays 4 coins. Every other one-time card only pays
     * half a coin without its function and goes onto the discard stack like any other card.
     *
     * @param card The card that is used to pay.
     *
     * @return True if the card leaves the game instead of going onto the discard stack.
     */
    fun leavesGameWhenPaid(card: Card): Boolean =
        card.isOneTime && (card.color == CardColor.YELLOW || card.color == CardColor.WHITE)

    /**
     * Moves the rest of a stack of the supply onto the first free place of the market.
     * This happens after a card of the supply was bought: from then on its stack lies in the market,
     * and its place in the supply stays empty. If several market places are free, the first one is taken.
     * When the last card of the stack was bought, nothing is left to move and the market place stays free.
     *
     * @param supplyIndex The index of the stack in the supply.
     *
     * @return The index of the market place the stack moved to, or null if the stack was empty.
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if there is no stack at [supplyIndex].
     * @throws IllegalArgumentException if no place in the market is free.
     */
    fun moveSupplyStackToMarket(supplyIndex: Int): Int? {
        val state = currentState()
        val stack = requireNotNull(state.shopSupply.getOrNull(supplyIndex)) { "Diesen Stapel gibt es nicht." }
        if (stack.isEmpty()) return null
        val freePlace = state.shopSlots.indexOfFirst { it.isEmpty() }
        require(freePlace >= 0) { "Im Markt ist kein Platz frei." }

        state.shopSlots[freePlace].addAll(stack)
        stack.clear()
        rootService.gameService.onAllRefreshables { refreshAfterSupplyStackMoved(supplyIndex, freePlace) }
        return freePlace
    }

    /**
     * Returns the state of the running game.
     *
     * @return The current [GameState].
     *
     * @throws IllegalStateException if no game is running.
     */
    private fun currentState(): GameState =
        checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }.currentState

    /** Values that are used in the shop service. */
    private companion object {
        /** What a card without a coin symbol is worth. */
        const val HALF_COIN = 0.5
    }
}
