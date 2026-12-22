package entity

/**
 * The card that was played last for a move and what is left of its strength in this turn.
 * The strength belongs to the figure that moved and to the terrain of its first move.
 *
 * @property card The card that was played.
 * @property figure The figure that moved with the card. Only this figure can use the remaining strength.
 * @property terrain The terrain type of the first move with the card, for example 'J' for jungle.
 *   The remaining strength only fits fields of the same type, also for a white card that fits every type.
 * @property remainingStrength The strength that can still be used in this turn.
 */
data class ActiveCard(
    val card: Card,
    val figure: FigureId,
    val terrain: Char,
    val remainingStrength: Int
) {
    /**
     * Returns the same card with less strength left.
     *
     * @param strength The strength that was used.
     */
    fun spend(strength: Int): ActiveCard = copy(remainingStrength = remainingStrength - strength)
}