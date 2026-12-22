package entity

/**
 * Entity class with everything the player is told about a purple action card.
 *
 * @property name The German name of the card, as it is printed on the card.
 * @property price The price of the card in the shop.
 * @property isOneTime True if the card leaves the game after it was played.
 * @property effect What the card does, in one or two short sentences.
 * @property tip A short hint when the card is most useful.
 * @property liveHint What the card would bring the current player right now, or null without a running game.
 * @property purchase Whether the card can be bought now; only set for a card in the shop.
 */
data class CardInfo(
    val name: String,
    val price: Int,
    val isOneTime: Boolean,
    val effect: String,
    val tip: String,
    val liveHint: String?,
    val purchase: PurchaseHint? = null
)
