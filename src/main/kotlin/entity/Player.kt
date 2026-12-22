package entity

/**
 * Entity class that represents a player in the Dorado game.
 *
 * @property color The color of the player.
 * @property type The type of the player (local/bot/remote).
 * @property cards The cards that are in the players hand. A played card leaves the hand.
 * @property name The name the player entered at the start, it is counted in the leaderboard.
 */
data class Player(
    val color: PlayerColor,
    val type: PlayerType,
    var cards: List<Card>,
    val name: String = ""
) {

    /** The coins of the player */
    var coins : Double = 0.0

    /** True when the player has already bought a card in the current turn. Only one card may be bought per turn. */
    var hasBoughtCard: Boolean = false

    /** The cards the player draws new hand cards from. The top card is at index 0. */
    val drawStack = mutableListOf<Card>()

    /** Played cards waiting for the discard phase. They are unavailable for drawing during the turn. */
    val playedCards = mutableListOf<Card>()

    /** The cards already discarded and available for a later reshuffle. */
    val discardStack = mutableListOf<Card>()

    /** The blockades the player has taken by crossing them first. They decide ties at the end of the game. */
    val collectedBlockades = mutableListOf<Blockade>()

    /**
     * Creates a deep copy of this [Player] and returns it.
     *
     * Changes to the returned [Player] will never impact this instance.
     *
     * @return A deep-cloned copy of this object.
     */
    fun clone(): Player {
        val clone = Player(color, type, cards.map { it.clone() }, name)

        clone.coins = coins
        clone.hasBoughtCard = hasBoughtCard
        clone.drawStack.addAll(drawStack.map { it.clone() })
        clone.playedCards.addAll(playedCards.map { it.clone() })
        clone.discardStack.addAll(discardStack.map { it.clone() })
        // a blockade never changes, so the copy can hold the same blockades in its own list
        clone.collectedBlockades.addAll(collectedBlockades)

        return clone
    }
}
