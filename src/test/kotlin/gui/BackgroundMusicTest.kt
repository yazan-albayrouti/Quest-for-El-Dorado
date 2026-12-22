package gui

import javax.sound.sampled.Clip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tests music volume changes and the continuous loop without a mixer. */
class BackgroundMusicTest {

    /** Pauses the loop on mute and restores its selected gain and playback position on unmute. */
    @Test
    fun testRestoresMusicLevelAndPositionAfterUnmuting() {
        val recording = RecordingClip()
        val music = BackgroundMusic("background_music.wav") { recording.clip }
        music.volume.percent = 50
        music.start()
        recording.frame = 21000
        val selectedGain = recording.gain.value

        music.volume.isMuted = true
        val mutedLevel = music.volume.effectivePercent
        val selectedLevel = music.volume.percent
        music.volume.isMuted = false

        assertEquals(0, mutedLevel)
        assertEquals(50, selectedLevel)
        assertEquals(1, recording.stops)
        assertEquals(listOf(Clip.LOOP_CONTINUOUSLY, Clip.LOOP_CONTINUOUSLY), recording.loops)
        assertEquals(21000, recording.frame)
        assertEquals(selectedGain, recording.gain.value, 0.01f)
    }

    /** Keeps playback muted at maximum volume and stays silent when unmuted at zero. */
    @Test
    fun testChangesMusicBoundariesWhileMutedAndUnmutesAtZero() {
        val recording = RecordingClip()
        val music = BackgroundMusic("background_music.wav") { recording.clip }
        music.volume.isMuted = true
        music.volume.percent = 0
        music.start()

        music.volume.percent = 100
        val mutedAtMaximum = music.volume.isMuted
        val loopsAtMaximum = recording.loops.size
        music.volume.percent = 0
        music.volume.isMuted = false

        assertTrue(mutedAtMaximum)
        assertEquals(0, loopsAtMaximum)
        assertFalse(music.volume.isMuted)
        assertEquals(0, music.volume.percent)
        assertEquals(0, music.volume.effectivePercent)
        assertTrue(recording.loops.isEmpty())
    }

    /** Applies an intermediate volume to the current loop, then resumes the same clip after mute. */
    @Test
    fun testAdjustsAndResumesTheSameLoopAfterMute() {
        val recording = RecordingClip()
        val loaded = mutableListOf<String>()
        val music = BackgroundMusic("background_music.wav") { file ->
            loaded.add(file)
            recording.clip
        }
        music.start()
        recording.frame = 21000
        val gainAtFullVolume = recording.gain.value

        music.volume.percent = 50
        val gainAtHalfVolume = recording.gain.value
        val loopCountAtHalfVolume = recording.loops.size
        music.volume.percent = 0
        val stopCountAtMute = recording.stops
        music.volume.percent = 100

        assertEquals(-8f, gainAtFullVolume, 0.01f)
        assertEquals(-14.02f, gainAtHalfVolume, 0.01f)
        assertEquals(1, loopCountAtHalfVolume)
        assertEquals(1, stopCountAtMute)
        assertEquals(listOf("background_music.wav"), loaded)
        assertEquals(listOf(Clip.LOOP_CONTINUOUSLY, Clip.LOOP_CONTINUOUSLY), recording.loops)
        assertEquals(21000, recording.frame)
        assertEquals(gainAtFullVolume, recording.gain.value, 0.01f)
    }

    /** Defers loading a muted loop and starts it once after the music becomes audible. */
    @Test
    fun testStartsMutedMusicOnlyWhenVolumeBecomesPositive() {
        val recording = RecordingClip()
        val music = BackgroundMusic("background_music.wav") { recording.clip }
        music.volume.percent = 0

        music.start()
        val loopsAtMute = recording.loops.toList()
        music.volume.percent = 1

        assertTrue(loopsAtMute.isEmpty())
        assertEquals(listOf(Clip.LOOP_CONTINUOUSLY), recording.loops)
        assertEquals(-48f, recording.gain.value, 0.01f)
    }
}
