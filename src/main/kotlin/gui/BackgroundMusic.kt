package gui

import javax.sound.sampled.Clip

/**
 * Plays a WAV resource in a continuous loop and pauses it while muted or at zero volume.
 *
 * @property fileName The name of the music file in the resources folder.
 * @property loadMusic Opens the WAV resource for playback.
 */
class BackgroundMusic internal constructor(
    private val fileName: String,
    private val loadMusic: (String) -> Clip?
) {
    /** The loaded music, or null if it could not be loaded. */
    private var clip: Clip? = null

    private var started = false
    private var playing = false

    /** The selected level and mute state of the music loop. */
    internal val volume = VolumeControl(::updatePlayback)

    /**
     * Creates a music player that loads its resource through Java Sound.
     *
     * @param fileName The name of the music file in the resources folder.
     */
    constructor(fileName: String) : this(fileName, AudioPlayback::loadClip)

    /**
     * Starts the music if it is audible and audio playback is available.
     */
    fun start() {
        started = true
        updatePlayback(volume.effectivePercent)
    }

    /**
     * Applies the effective level and resumes the same clip when it becomes audible again.
     *
     * @param percent The playback level after accounting for mute.
     */
    private fun updatePlayback(percent: Int) {
        if (!started) return
        if (percent == 0) {
            clip?.stop()
            playing = false
            return
        }
        if (clip == null) clip = loadMusic(fileName)
        val music = clip
        if (music == null) return
        AudioPlayback.applyVolume(music, MUSIC_GAIN_DB, percent)
        if (!playing) {
            music.loop(Clip.LOOP_CONTINUOUSLY)
            playing = true
        }
    }

    private companion object {
        const val MUSIC_GAIN_DB = -8f
    }
}
