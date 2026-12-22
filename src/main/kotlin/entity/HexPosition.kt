package entity

import kotlin.math.abs

/**
 * A position on a pointy-top hex grid whose odd rows are shifted right.
 *
 * @property column The offset column.
 * @property row The offset row.
 */
data class HexPosition(val column: Int, val row: Int) {

    /**
     * Checks whether this position and [other] share an edge.
     *
     * @param other The position to compare with this one.
     * @return Whether the two positions are exactly one hex step apart.
     */
    fun isAdjacentTo(other: HexPosition): Boolean {
        val deltaRow = other.row.toLong() - row
        val deltaColumn = other.column.toLong() - column
        val deltaQ = deltaColumn - ((other.row.toLong() shr 1) - (row.toLong() shr 1))
        return maxOf(abs(deltaQ), abs(deltaRow), abs(deltaQ + deltaRow)) == 1L
    }
}
