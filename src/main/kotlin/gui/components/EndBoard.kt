package gui.components

/**
 * A field of an end plate.
 *
 * @property code The field code. The entrance fields are "Z1", the parts of El Dorado are "E".
 * @property picture The column in the last row of board_fields.png.
 */
class EndField(val code: String, val picture: Int)

/**
 * The end plate of a track: three golden entrance fields and the three parts of El Dorado behind them.
 * The rows are written for a goal in the east, relative to the center of the last board, like a [TrackBoard].
 * "E1" to "E3" are the three parts of the city, the number is their picture in the last row of board_fields.png.
 *
 * @property rows The field codes of the plate, from top to bottom.
 */
enum class EndBoard(val rows: List<String>) {

    /** Golden jungle fields, a machete is needed. */
    JUNGLE_END(
        listOf(
            "Z1 E2",
            "Z1 E1",
            "Z1 E3"
        )
    );

    /** The fields of this plate turned [turns] times around [center], by axial position. */
    fun placedFields(center: Pair<Int, Int>, turns: Int): Map<Pair<Int, Int>, EndField> {
        val codes = rows.map { row -> row.split(" ").filter { it.isNotBlank() } }
        require(codes.map { it.size } == ROW_SIZES) { "End plate $name has wrong row sizes." }

        return buildMap {
            codes.forEachIndexed { index, row ->
                row.forEachIndexed { step, token ->
                    val (q, r) = turn(FIRST_Q[index] + step, index - 1, turns)
                    val field = if (token.startsWith("E")) EndField("E", token.drop(1).toInt())
                    else EndField(token, ENTRANCE_PICTURE)
                    put(Pair(center.first + q, center.second + r), field)
                }
            }
        }
    }

    private companion object {
        /** The q coordinate of the first field of each row, for the rows r = -1, 0 and 1. */
        val FIRST_Q = listOf(4, 4, 3)
        val ROW_SIZES = listOf(2, 2, 2)

        /** The golden jungle field in the last row of board_fields.png. */
        const val ENTRANCE_PICTURE = 0
    }
}