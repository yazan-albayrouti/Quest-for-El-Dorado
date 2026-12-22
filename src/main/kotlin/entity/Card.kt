package entity

/**
 * Entity class that represents a card in the Dorado game.
 *
 * @property color The color of the card.
 * @property type The type of the card.
 * @property strength The strength of the card. Default is set to 0.
 * @property price Price of the card in the shop. Default is set to 0.
 * @property isOneTime States if the card has a one time use. Default is set to false.
 */
data class Card(
    val color: CardColor,
    val type: CardType,
    val strength: Int = 0,
    val price: Int = 0,
    val isOneTime : Boolean = false
) {


    /**
     * Creates a deep copy of this [Card] and returns it.
     *
     * Changes to the returned [Card] will never impact this instance.
     *
     * @return A deep-cloned copy of this object.
     */
    fun clone(): Card {
        val clone = Card(color, type, strength, price, isOneTime)

        return clone
    }
}
