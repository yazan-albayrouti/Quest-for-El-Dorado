package gui.components


/** Turns the axial position ([q], [r]) around (0, 0) by 60 degrees, [times] times. */
internal fun turn(q: Int, r: Int, times: Int): Pair<Int, Int> {
    var turned = Pair(q, r)
    repeat(times) { turned = Pair(-turned.second, turned.first + turned.second) }
    return turned
}

/**
 * All boards a track can be built from. A board only knows its fields, not where it lies.
 * The rows are written from top to bottom as the board looks before it is turned.
 *
 * @property rows The field codes of the board.
 */
enum class TrackBoard(val rows: List<String>) {

    /** Start board A with the start fields 1 to 4. */
    A(
        listOf(
            "J1 C1 J1 J1",
            "W1 M  J1 J1 V1",
            "J1 M  V1 J1 J1 J1",
            "J1 V1 J1 W1 J1 V1 J1",
            "J1 J1 V1 J1 W1 J1",
            "J1 J1 J1 J1 J1",
            "S1 S2 S3 S4"
        )

    ),

    /** Start board B with the start fields 1 to 4. */
    B(
        listOf(
            "J1 W1 C1 W1",
            "J1 J1 V1 M  J1",
            "J1 V1 J1 J1 J1 J1",
            "W1 J1 V1 J1 V1 J1 J1",
            "J1 J1 W1 J1 J1 J1",
            "J1 J1 J1 J1 J1",
            "S4 S3 S2 S1"
        )
    ),

    /** Board C. */
    C(
        listOf(
            "J1 J1 R1 R1",
            "J1 V1 R1 W1 W1",
            "W1 W1 V1 V1 R1 W1",
            "W1 V1 R1 M  W1 R1 R1",
            "V1 R1 W1 W1 V1 V1",
            "V1 R1 J1 V1 W1",
            "J1 J1 W1 W1"
        )
    ),

    /** Board D. */
    D(
        listOf(
            "J1 J1 J1 J2",
            "J1 W1 W1 W1 J1",
            "J1 W1 W1 W2 W1 J1",
            "J2 W1 W2 M  J1 J1 J2",
            "J1 W1 J1 M  V3 J1",
            "J1 J1 V3 V1 M ",
            "J2 J1 M  W3"
        )
    ),

    /** Board E. */
    E(
        listOf(
            "R1 V1 V1 V1",
            "J1 J2 J1 M  V1",
            "R1 J1 M W1 W1 J1",
            "J1 J2 J3 W1 J1 J2 R1",
            "J1 R1 R3 R1 M  J1",
            "R1 M  J2 W2 J1",
            "M R1 R1 J1"
        )
    ),

    /** Board F. */
    F(
        listOf(
            "C1 J1 R1 R1",
            "J2 J3 V1 V1 R1",
            "R1 J1 R2 V2 J1 J2",
            "C2 W2 J1 M  W2 J1 J1",
            "W2 J1 J2 W3 M  M ",
            "R1 J1 W1 W1 M ",
            "R1 R1 W1 W1"
        )
    ),

    /** Board G. */
    G(
        listOf(
            "J1 J1 J1 J1",
            "J1 J2 V1 M  J1",
            "V1 V2 V2 R1 V1 J1",
            "M  M  V4 V3 V2 J2 C1",
            "V1 V2 V2 R1 V1 J1",
            "J1 J2 V1 M  J1",
            "J1 J1 J1 J1"
        )
    ),

    /** Board H. */
    H(
        listOf(
            "W1 W2 W2 W2",
            "V1 W1 W1 W1 W2",
            "V2 V2 V1 V1 W1 W2",
            "V3 M  V2 V2 V1 J1 J1",
            "V2 V2 V1 V1 J1 J2",
            "V1 J1 J1 J1 J2",
            "J1 J2 J2 J2"
        )
    ),


    /** Board I. */
    I(
        listOf(
            "V1 V1 V1 J1",
            "V2 V2 V2 J1 J1",
            "W2 R3 J1 J1 M  J1",
            "W2 W1 M  J2 M  J1 J1",
            "W2 W1 M  C3 J2 J1",
            "W1 J1 J2 M  J1",
            "J1 J1 J1 M "
        )
    ),

    /** Board J. */
    J(
        listOf(
            "W1 W1 W1 W1",
            "W1 M  W2 W1 R2",
            "W1 W2 J1 J2 R2 R1",
            "V1 V1 J2 C1 J1 R2 R1",
            "V1 V2 J1 J1 R2 R1",
            "V1 V2 V2 M  R1",
            "V1 V1 V1 R2"
        )
    ),

    /** Board K. */
    K(
        listOf(
            "C1 J2 J2 J1",
            "J1 J1 W3 J1 J2",
            "J1 J2 J1 J3 J1 J2",
            "J2 J1 J3 J1 J3 J1 J2",
            "J2 J1 J3 J1 J2 J1",
            "J2 J1 V4 J1 J1",
            "J1 J2 J2 C1"
        )
    ),

    /** Board L. */
    L(
        listOf(
            "J2 J1 J1 M ",
            "J2 J1 J2 J1 J1",
            "J1 J1 M  J1 V2 J2",
            "J3 J3 J3 J1 J2 C1 J2",
            "C1 W1 J1 M  J2 V2",
            "C1 W1 J1 J1 J1",
            "W1 J1 J2 J2"
        )
    ),

    /** Board M. */
    M(
        listOf(
            "J1 J1 W1 W1",
            "J1 R2 J1 J1 J1",
            "J1 R2 M  M  M  M ",
            "M  J1 J1 R2 J1 J1 M ",
            "M  W1 J1 J1 V2 J1",
            "W4 M  M  V4 J1",
            "C1 J1 J1 J1"
        )
    ),

    /** Board N. */
    N(
        listOf(
            "J1 J1 J1 J1",
            "V1 J1 J2 J1 W1",
            "V1 V2 J1 W1 W1 W1",
            "W1 W1 V3 V4 V3 V2 V1",
            "W1 W1 W1 J1 V2 V1",
            "J1 J1 J2 J1 J1",
            "J1 J1 J1 J1"
        )
    ),

    /** Board O. */
    O(
        listOf(
            "V2 V1 R1 J2 R2",
            "V1 M  W4 M  M  R1",
            "V1 W1 J2 J1 R1"
        )
    ),

    /** Board Q. */
    Q(
        listOf(
            "W2 J1 J1 R3 J1",
            "J2 W1 V3 J2 R1 J2",
            "J3 W1 V1 V1 R1"
        )
    ),

    /** Board R. */
    R(
        listOf(
            "J1 J1 M  V1 V1",
            "J1 J3 M  V1 C1 V1",
            "J1 J1 M  V1 V1"
        )
    );

    /** The fields of this board, turned [turns] times with its center at [center], by axial position. */
    fun placedFields(center: Pair<Int, Int>, turns: Int): Map<Pair<Int, Int>, String> {
        val shape = if (rows.size == STRIP_ROWS.size) STRIP_ROWS else HEXAGON_ROWS
        val codes = rows.map { row -> row.split(" ").filter { it.isNotBlank() } }
        // catches typos in the rows
        require(codes.map { it.size } == shape.map { it.second }) { "Board $name has wrong row sizes." }

        return buildMap {
            codes.forEachIndexed { index, row ->
                row.forEachIndexed { step, code ->
                    val (q, r) = turn(shape[index].first + step, index - shape.size / 2, turns)
                    put(Pair(center.first + q, center.second + r), code)
                }
            }
        }
    }

    private companion object {
        /** The rows of a board from top to bottom:
         *  the q coordinate of the first field and the number of fields. */
        private val HEXAGON_ROWS = listOf(0 to 4, -1 to 5, -2 to 6, -3 to 7, -3 to 6, -3 to 5, -3 to 4)
        private val STRIP_ROWS = listOf(-1 to 5, -2 to 6, -2 to 5)
    }
}
