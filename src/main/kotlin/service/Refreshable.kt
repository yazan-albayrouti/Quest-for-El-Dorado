package service

import entity.Blockade
import entity.Card
import entity.FigureId
import entity.Player

/**
 * This interface provides a mechanism for the service layer classes to communicate
 * (usually to the GUI classes) that certain changes have been made to the entity
 * layer, so that the user interface can be updated accordingly.
 *
 * Default (empty) implementations are provided for all methods, so that implementing
 * GUI classes only need to react to events relevant to them.
 *
 * @see AbstractRefreshingService
 */
interface Refreshable {

    /**
     * Called after a new game was started.
     */
    fun refreshAfterStartGame() {}

    /**
     * Called after a figure has changed fields or reached El Dorado and left the board.
     *
     * @param figure The identity of the figure that moved.
     */
    fun refreshAfterFigureMoved(figure: FigureId) {}

    /**
     * Called after a successful action removes cards
     * from the current player's hand, either by
     * playing or permanently removing them.
     */
    fun refreshAfterCardPlayed() {}

    /**
     * Called after the action of a purple card was played. The hand was already refreshed then.
     * Some cards let the player remove hand cards next, see [ActionCardService.removeCards].
     *
     * @param card The card that was played.
     * @param drawnCards The cards that its action has drawn into the hand.
     */
    fun refreshAfterActionCardPlayed(card: Card, drawnCards: List<Card>) {}

    /**
     * Called after a player has ended the turn and the next player is at turn.
     */
    fun refreshAfterEndTurn() {}

    /**
     * Called after the current player has cleared a blockade. It has left the board and belongs to the player now,
     * and the cards that paid for it have left the hand.
     *
     * @param blockade The blockade that was cleared.
     */
    fun refreshAfterBlockadeCleared(blockade: Blockade) {}

    /**
     * Called after the current player has sold a card.
     */
    fun refreshAfterCardSold(){}

    /**
     * Called after the current player has bought a card in the shop.
     */
    fun refreshAfterCardBought() {}

    /**
     * Called after the rest of a stack of the supply has moved onto a free place of the market.
     *
     * @param supplyIndex The place in the supply where the stack lay before; it is empty now.
     * @param marketIndex The place in the market where the stack lies now.
     */
    fun refreshAfterSupplyStackMoved(supplyIndex: Int, marketIndex: Int) {}

    /**
     * Called after the last round is over and the game has ended.
     *
     * @param ranking The players who have arrived in El Dorado, the winner first.
     *   Players who did not arrive are not in the list.
     */
    fun refreshAfterGameEnd(ranking: List<Player>) {}

    /**
     * Called after the strength that is left of the card played last has changed,
     * for example after a move with it or when it was dropped.
     */
    fun refreshAfterRemainingStrengthChanged() {}
}
