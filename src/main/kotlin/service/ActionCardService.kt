package service

import entity.Card
import entity.CardType
import entity.DoradoGame
import entity.FigureId
import entity.HexPosition
import entity.Player
import service.MovementService.Companion.MOUNTAIN_CODE

/**
 * Service that plays the purple action cards from the hand (docs/Spielregeln.md, section 8).
 *
 * @property rootService The [RootService] that holds the current game.
 */
class ActionCardService(private val rootService: RootService) {

    /**
     * Tells if [card] has an action that can be played with [playCard], [takeFreeCard] or [playNative].
     *
     * @param card The card to check.
     *
     * @return True if the card has an action.
     */
    fun hasAction(card: Card): Boolean = card.type in ACTIONS || needsShopCard(card) || needsTarget(card)

    /**
     * Plays the action of a hand card of the current player.
     * The cartographer draws 2 cards and the compass 3 cards, which can be used in the same turn.
     * The scientist draws 1 card and the travel log 2 cards, and then the player may remove up to as many hand cards,
     * see [removeCards].
     *
     * The played card leaves the hand first, so it is never drawn by its own action. A one-time card leaves the game,
     * every other card goes onto the discard stack at the end of the turn.
     * Strength that was left of the card played before is lost, because now another card is played.
     *
     * @param card The exact hand card instance that is played.
     *
     * @throws IllegalStateException if no game is running or the player has to remove cards first.
     * @throws IllegalArgumentException if the card has no action or needs a card from the shop or a field.
     * @throws IllegalArgumentException if the card is not in the hand of the current player.
     */
    fun playCard(card: Card) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        checkNoPendingRemoval()
        require(!needsShopCard(card)) { "Wähle zuerst eine Karte aus dem Shop." }
        require(!needsTarget(card)) { "Wähle zuerst ein Nachbarfeld aus." }
        val action = requireNotNull(ACTIONS[card.type]) { "Diese Karte hat keine Aktion." }
        val state = game.currentState
        val player = state.currentPlayer
        // equal cards can be in the hand more than once, so the instance counts
        require(player.cards.any { it === card }) { "Diese Karte ist nicht auf deiner Hand." }

        val strengthLost = useCard(game, card)
        val drawnCards = drawCards(player, action.drawCount)
        state.pendingRemovals = minOf(action.removeCount, player.cards.size)
        rootService.gameService.onAllRefreshables {
            refreshAfterCardPlayed()
            refreshAfterActionCardPlayed(card, drawnCards)
            if (strengthLost) refreshAfterRemainingStrengthChanged()
        }
    }

    /**
     * Tells if the player has to choose a field on the board to play [card], see [playNative].
     *
     * @param card The card to check.
     *
     * @return True for the native.
     */
    fun needsTarget(card: Card): Boolean = card.type == CardType.NATIVE

    /**
     * Finds all fields the current player can choose for the native: free neighbouring fields that can be entered,
     * whatever they cost, and the fields behind a blockade, because the native can clear it.
     *
     * @param figure The figure that should move, or null for all figures of the player.
     *
     * @return The fields, or an empty set if no game is running.
     */
    fun nativeTargets(figure: FigureId? = null): Set<HexPosition> {
        val game = rootService.currentGame ?: return emptySet()
        val movement = rootService.movementService
        val state = game.currentState
        val sources = state.figurePositions
            .filterKeys { it.color == state.currentPlayer.color && (figure == null || it == figure) }.values
        return game.boardFields.filter { (target, code) ->
            sources.any { source ->
                val behindBlockade = movement.blockadeBetween(game, source, target) != null
                if (behindBlockade) code != MOUNTAIN_CODE else movement.canReach(game, source, target)
            }
        }.keys
    }

    /**
     * Plays the native: a figure moves onto a neighbouring field without paying what the field demands.
     * In a base camp no card has to be removed. If a blockade lies on the way, the native clears it instead.
     * The player takes the blockade, and the figure stays where it is, because nobody may stand on a blockade.
     * Mountains and occupied fields stay forbidden. The native goes onto the discard stack at the end of the turn.
     * Strength that was left of the card played before is lost, like with every other card.
     *
     * @param card The exact hand card instance of the native.
     * @param figure The figure of the current player that moves.
     * @param target The neighbouring field, or any field behind the blockade except a mountain.
     *
     * @throws IllegalStateException if no game is running or the player has to remove cards first.
     * @throws IllegalArgumentException if [card] is no native or not in the hand of the current player.
     * @throws IllegalArgumentException if the figure can not reach the target.
     */
    fun playNative(card: Card, figure: FigureId, target: HexPosition) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        checkNoPendingRemoval()
        require(needsTarget(card)) { "Diese Karte ist kein Ureinwohner." }
        val state = game.currentState
        val player = state.currentPlayer
        require(player.cards.any { it === card }) { "Diese Karte ist nicht auf deiner Hand." }
        val source = state.figurePositions[figure]
        val blockade = source?.let { rootService.movementService.blockadeBetween(game, it, target) }

        if (blockade != null && figure.color == player.color) {
            require(game.boardFields[target] != MOUNTAIN_CODE) { "Gebirgsfelder dürfen nicht betreten werden." }
            val strengthLost = useCard(game, card)
            state.blockades.remove(blockade)
            player.collectedBlockades.add(blockade)
            rootService.gameService.onAllRefreshables {
                refreshAfterBlockadeCleared(blockade)
                refreshAfterCardPlayed()
                if (strengthLost) refreshAfterRemainingStrengthChanged()
            }
        } else {
            val targetCode = rootService.movementService.validateMove(game, figure, target)
            // the move itself is free, also in a base camp the native is not removed
            rootService.gameService.applyMove(game, figure, target, targetCode, activeCard = null)
            player.cards = player.cards.filterNot { it === card }
            player.playedCards.add(card)
            rootService.gameService.onAllRefreshables { refreshAfterCardPlayed() }
        }
    }

    /**
     * Removes hand cards of the current player from the game after an action card has allowed it.
     * The player may remove fewer cards than allowed or none at all. After that the turn goes on.
     *
     * @param cards The exact hand card instances to remove. An empty list keeps all cards.
     *
     * @throws IllegalStateException if no game is running or no action card allows to remove cards now.
     * @throws IllegalArgumentException if there are more cards than allowed.
     * @throws IllegalArgumentException if a card is chosen twice or is not in the hand of the current player.
     */
    fun removeCards(cards: List<Card>) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        val state = game.currentState
        val player = state.currentPlayer
        val allowed = state.pendingRemovals
        check(allowed > 0) { "Du darfst gerade keine Karte entfernen." }
        require(cards.size <= allowed) { "Du darfst höchstens ${cardText(allowed)} entfernen." }
        require(cards.all { card -> cards.count { it === card } == 1 }) { "Wähle jede Karte nur einmal aus." }
        require(cards.all { card -> player.cards.any { it === card } }) { "Diese Karte ist nicht auf deiner Hand." }

        game.undoStack.add(state.clone())
        game.redoStack.clear()
        player.cards = player.cards.filterNot { handCard -> cards.any { it === handCard } }
        state.pendingRemovals = 0
        rootService.gameService.onAllRefreshables { refreshAfterCardPlayed() }
    }

    /**
     * Tells if the player has to choose a card from the shop to play [card], see [takeFreeCard].
     *
     * @param card The card to check.
     *
     * @return True for the transmitter.
     */
    fun needsShopCard(card: Card): Boolean = card.type == CardType.TRANSMITTER

    /**
     * Plays the transmitter: the current player takes the top card of any stack in the shop for free.
     * The stacks of the supply are always open for it, also while the market is full.
     * The card goes onto the discard stack. This is no purchase, so the player can still buy a card in this turn.
     * The rest of the stack stays where it is. The transmitter itself leaves the game.
     * Strength that was left of the card played before is lost, like with every other card.
     *
     * @param card The exact hand card instance of the transmitter.
     * @param stackIndex The index of the stack in the market or in the supply.
     * @param fromMarket True for a stack of the market, false for a stack of the supply.
     *
     * @throws IllegalStateException if no game is running or the player has to remove cards first.
     * @throws IllegalArgumentException if [card] is no transmitter or not in the hand of the current player.
     * @throws IllegalArgumentException if the stack does not exist or is empty.
     */
    fun takeFreeCard(card: Card, stackIndex: Int, fromMarket: Boolean) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        checkNoPendingRemoval()
        require(needsShopCard(card)) { "Mit dieser Karte bekommst du keine Karte aus dem Shop." }
        val state = game.currentState
        val player = state.currentPlayer
        require(player.cards.any { it === card }) { "Diese Karte ist nicht auf deiner Hand." }
        val stacks = if (fromMarket) state.shopSlots else state.shopSupply
        val stack = requireNotNull(stacks.getOrNull(stackIndex)) { "Diesen Stapel gibt es nicht." }
        require(stack.isNotEmpty()) { "Dieser Stapel ist leer." }

        val strengthLost = useCard(game, card)
        // the last card of a stack lies on top
        player.discardStack.add(stack.removeAt(stack.lastIndex))
        rootService.gameService.onAllRefreshables {
            refreshAfterCardPlayed()
            if (strengthLost) refreshAfterRemainingStrengthChanged()
        }
    }

    /**
     * Stops every other action as long as the player has not decided which cards to remove.
     *
     * @throws IllegalStateException if the player has to call [removeCards] first.
     */
    internal fun checkNoPendingRemoval() {
        val pending = rootService.currentGame?.currentState?.pendingRemovals ?: 0
        check(pending == 0) { "Entscheide zuerst, welche Karten du entfernen willst." }
    }

    /**
     * Saves the state for undo and takes a played action card from the hand. A one-time card leaves the game.
     * The strength that was left of the card played before is lost.
     *
     * @param game The running game.
     * @param card The exact hand card instance that is played.
     *
     * @return True if there was a card with remaining strength before.
     */
    private fun useCard(game: DoradoGame, card: Card): Boolean {
        val state = game.currentState
        val player = state.currentPlayer
        val strengthLost = state.activeCard != null

        game.undoStack.add(state.clone())
        game.redoStack.clear()
        state.activeCard = null
        player.cards = player.cards.filterNot { it === card }
        if (!card.isOneTime) player.playedCards.add(card)
        return strengthLost
    }

    /**
     * Draws [count] cards into the hand. If the draw stack is empty, the discard stack is shuffled first.
     * If both stacks are empty, the player gets fewer cards.
     *
     * @param player The player who draws.
     * @param count How many cards are drawn.
     *
     * @return The cards that were drawn.
     */
    private fun drawCards(player: Player, count: Int): List<Card> {
        val drawnCards = mutableListOf<Card>()
        repeat(count) {
            if (player.drawStack.isEmpty()) rootService.gameService.fillDrawFromDiscard(player)
            if (player.drawStack.isNotEmpty()) drawnCards += player.drawStack.removeAt(0)
        }
        player.cards += drawnCards
        return drawnCards
    }

    /** Writes "1 Karte" or for example "2 Karten". */
    private fun cardText(count: Int) = if (count == 1) "1 Karte" else "$count Karten"

    /**
     * What an action card does.
     *
     * @property drawCount How many cards it draws.
     * @property removeCount How many hand cards the player may remove after that.
     */
    private class Action(val drawCount: Int, val removeCount: Int = 0)

    /** Values that are used in the action card service. */
    private companion object {
        /** The action of every card that can be played. */
        val ACTIONS = mapOf(
            CardType.CARTOGRAPHER to Action(drawCount = 2),
            CardType.COMPASS to Action(drawCount = 3),
            CardType.SCIENTIST to Action(drawCount = 1, removeCount = 1),
            CardType.TRAVEL_LOG to Action(drawCount = 2, removeCount = 2)
        )
    }
}
