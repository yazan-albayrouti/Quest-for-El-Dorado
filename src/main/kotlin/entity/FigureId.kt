package entity

/**
 * Identifies a figure throughout a game, including after it reaches El Dorado.
 *
 * @property color The color of the player who controls the figure.
 * @property number The one-based number of the figure within that player's expedition.
 */
data class FigureId(val color: PlayerColor, val number: Int)
