package entity

/**
 * Entity class that represents one of the 6 blockades of the Dorado game.
 *
 * A blockade lies on the connection between two terrain boards. The first player who wants to cross it
 * has to fulfil its condition, just like on a field. That player takes the blockade, and from then on
 * the connection is free for everyone.
 *
 * @property number The number from 1 to 6 that is printed on the blockade. It decides ties at the end of the game.
 * @property fieldCode The condition of the blockade, written like a field code on the board:
 * the letter is the terrain (J jungle, W river, V village, R rubble) and the number is the strength.
 * @property boardBefore The board in front of the blockade, counted along the track with the start board as 0.
 * The blockade lies between this board and the next one, [boardBefore] + 1.
 */
data class Blockade(
    val number: Int,
    val fieldCode: String,
    val boardBefore: Int
)
