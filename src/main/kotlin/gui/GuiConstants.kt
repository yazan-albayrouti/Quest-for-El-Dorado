package gui

import entity.PlayerColor
import tools.aqua.bgw.core.Color

/**
 * Constants that more than one class of the GUI needs, so each value is only written once.
 */
internal object GuiConstants {

    /** Size of a card in the hand and in the market. */
    const val CARD_WIDTH = 143
    const val CARD_HEIGHT = 200

    /** The picture of all gold buttons of the game. */
    const val BUTTON_FILE = "end_turn_button.png"

    /** A place outside the screen for views that are not needed anymore. */
    const val HIDDEN_X = -2000.0

    /** Top left corner of the area that holds the hand cards. */
    const val HAND_AREA_X = 1120
    const val HAND_AREA_Y = 904

    /** The shared center line of the tableau artwork and the player's hand. */
    const val TABLEAU_CENTER_X = 1520

    /** Top of the cropped tableau artwork in the scene. */
    const val TABLEAU_Y = 784

    /** Width and symmetric center offset of the two buttons flanking the hand fan. */
    const val STACK_BUTTON_WIDTH = 212
    const val STACK_BUTTON_CENTER_OFFSET = 289

    /** One full turn in degrees. */
    const val FULL_TURN = 360.0

    /** The gold of the buttons and of the labels. */
    val GOLD = Color(245, 215, 130)
}

/**
 * Turns any angle into the same angle between 0 and 360 degrees, for example -8 into 352.
 * BGW draws negative angles wrong, so every rotation is given as a positive angle.
 *
 * @receiver The angle in degrees.
 *
 * @return The same turn as a positive angle.
 */
internal fun Double.toPositiveAngle(): Double =
    (this % GuiConstants.FULL_TURN + GuiConstants.FULL_TURN) % GuiConstants.FULL_TURN

/**
 * Returns the German name of a player color, for example "Rot" for red.
 *
 * @receiver The color of a player.
 *
 * @return The name that the scenes show.
 */
internal fun PlayerColor.germanName(): String = when (this) {
    PlayerColor.RED -> "Rot"
    PlayerColor.BLUE -> "Blau"
    PlayerColor.WHITE -> "Weiß"
    PlayerColor.YELLOW -> "Gelb"
}

/** How many letters a shown player name has at most. */
internal const val MAX_NAME_LENGTH = 14
