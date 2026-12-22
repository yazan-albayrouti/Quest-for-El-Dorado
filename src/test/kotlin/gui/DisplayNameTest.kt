package gui

import entity.Player
import entity.PlayerColor
import entity.PlayerType
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tests for [displayName], the name that the scenes show for a player. */
class DisplayNameTest {

    /** Makes a player with the color [color] and the name [name]. */
    private fun player(name: String, color: PlayerColor = PlayerColor.RED) =
        Player(color, PlayerType.LOCAL, emptyList(), name)

    /** A player who entered a name is shown with that name. */
    @Test
    fun testShowsTheEnteredName() {
        val player = player("Taha")

        val shown = player.displayName()

        assertEquals("Taha", shown)
    }

    /** The name of a color is shown like every other name, also for the player with that color. */
    @Test
    fun testShowsAColorNameAsEntered() {
        val player = player("Rot", PlayerColor.RED)

        val shown = player.displayName()

        assertEquals("Rot", shown)
    }

    /** A name with a single letter is shown as it is. */
    @Test
    fun testShowsASingleLetter() {
        val player = player("A")

        val shown = player.displayName()

        assertEquals("A", shown)
    }

    /** A name with 13 letters is one letter below the limit and is shown completely. */
    @Test
    fun testShowsANameWith13Letters() {
        val player = player("Abcdefghijklm")

        val shown = player.displayName()

        assertEquals("Abcdefghijklm", shown)
    }

    /** A name with 14 letters is exactly at the limit and is shown completely. */
    @Test
    fun testShowsANameWith14Letters() {
        val player = player("Abcdefghijklmn")

        val shown = player.displayName()

        assertEquals("Abcdefghijklmn", shown)
    }

    /** A name with 15 letters is one letter above the limit and is shortened to 14 letters with "…". */
    @Test
    fun testShortensANameWith15Letters() {
        val player = player("Abcdefghijklmno")

        val shown = player.displayName()

        assertEquals("Abcdefghijklm…", shown)
        assertEquals(14, shown.length)
    }
}
