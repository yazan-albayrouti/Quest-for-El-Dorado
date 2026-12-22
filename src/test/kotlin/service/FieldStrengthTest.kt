package service

import kotlin.test.Test
import kotlin.test.assertEquals

/** Tests [MovementService.fieldStrength]. */
class FieldStrengthTest {

    /** The number behind the letter is the strength. */
    @Test
    fun testReadsTheNumberBehindTheLetter() {
        assertEquals(1, MovementService.fieldStrength("J1"))
        assertEquals(2, MovementService.fieldStrength("W2"))
        assertEquals(3, MovementService.fieldStrength("V3"))
        assertEquals(4, MovementService.fieldStrength("J4"))
    }

    /** A field without a number, like the goal, has strength 1. */
    @Test
    fun testFieldWithoutANumberHasStrengthOne() {
        assertEquals(1, MovementService.fieldStrength("Z"))
        assertEquals(1, MovementService.fieldStrength("M"))
    }

    /** A goal field that is written with a strength keeps it. */
    @Test
    fun testGoalWithAStrengthKeepsIt() {
        assertEquals(2, MovementService.fieldStrength("Z2"))
    }
}