package gui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tests selected volume, mute state and playback notifications without audio playback. */
class VolumeControlTest {

    private val changes = mutableListOf<Int>()
    private val volume = VolumeControl { changes.add(it) }

    /** Starts unmuted at full volume and sends no notification during construction. */
    @Test
    fun testInitialVolume() {
        assertEquals(100, volume.percent)
        assertFalse(volume.isMuted)
        assertEquals(100, volume.effectivePercent)
        assertTrue(changes.isEmpty())
    }

    /** Accepts the lower boundary as a selected level that silences playback. */
    @Test
    fun testMinimumVolume() = assertAcceptsVolume(0)

    /** Accepts the smallest positive level and passes it through to playback. */
    @Test
    fun testVolumeJustAboveMinimum() = assertAcceptsVolume(1)

    /** Accepts the highest level below the upper boundary. */
    @Test
    fun testVolumeJustBelowMaximum() = assertAcceptsVolume(99)

    /** Accepts a return to the upper boundary from a lower level. */
    @Test
    fun testMaximumVolume() = assertAcceptsVolume(100)

    /** Rejects a negative level and preserves the selected level and mute state. */
    @Test
    fun testRejectsVolumeBelowMinimum() = assertRejectsVolume(-1, muted = true)

    /** Rejects a level above 100 and preserves the audible level and notification history. */
    @Test
    fun testRejectsVolumeAboveMaximum() = assertRejectsVolume(101, muted = false)

    /** Silences a positive volume while retaining the selected percentage. */
    @Test
    fun testMutePreservesSelectedVolume() {
        volume.percent = 35

        volume.isMuted = true

        assertTrue(volume.isMuted)
        assertEquals(35, volume.percent)
        assertEquals(0, volume.effectivePercent)
    }

    /** Restores the selected percentage as the effective level on unmute. */
    @Test
    fun testUnmuteRestoresSelectedVolume() {
        volume.percent = 49
        volume.isMuted = true

        volume.isMuted = false

        assertFalse(volume.isMuted)
        assertEquals(49, volume.effectivePercent)
    }

    /** Stores a new percentage while muted and keeps playback silent. */
    @Test
    fun testChangesVolumeWhileMuted() {
        volume.percent = 42
        volume.isMuted = true

        volume.percent = 80

        assertTrue(volume.isMuted)
        assertEquals(80, volume.percent)
        assertEquals(0, volume.effectivePercent)
    }

    /** Clears the mute state at zero without making playback audible or notifying it. */
    @Test
    fun testUnmuteAtZeroVolume() {
        volume.percent = 0
        volume.isMuted = true
        changes.clear()

        volume.isMuted = false

        assertFalse(volume.isMuted)
        assertEquals(0, volume.percent)
        assertEquals(0, volume.effectivePercent)
        assertTrue(changes.isEmpty())
    }

    /** Reports audible changes in order and skips repeated settings and changes masked by mute. */
    @Test
    fun testNotifiesOnlyOnEffectiveVolumeChange() {
        volume.percent = 42
        changes.clear()

        volume.percent = 42
        volume.percent = 70
        volume.isMuted = true
        volume.isMuted = true
        volume.percent = 65
        volume.isMuted = false
        volume.isMuted = false

        assertEquals(listOf(70, 0, 65), changes)
    }

    /**
     * Checks that an accepted level changes the selected and effective volume.
     *
     * @param percent The valid boundary value to assign.
     */
    private fun assertAcceptsVolume(percent: Int) {
        volume.percent = 50
        changes.clear()

        volume.percent = percent

        assertEquals(percent, volume.percent)
        assertEquals(percent, volume.effectivePercent)
        assertEquals(listOf(percent), changes)
    }

    /**
     * Checks that an invalid assignment preserves the previous state and sends no notification.
     *
     * @param percent The invalid boundary value to assign.
     * @param muted The existing mute state to preserve.
     */
    private fun assertRejectsVolume(percent: Int, muted: Boolean) {
        val selected = 64
        volume.percent = selected
        volume.isMuted = muted
        val effective = volume.effectivePercent
        changes.clear()

        assertFailsWith<IllegalArgumentException> { volume.percent = percent }

        assertEquals(selected, volume.percent)
        assertEquals(muted, volume.isMuted)
        assertEquals(effective, volume.effectivePercent)
        assertTrue(changes.isEmpty())
    }
}
