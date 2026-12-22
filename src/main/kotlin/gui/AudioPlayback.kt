package gui

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import javax.sound.sampled.LineEvent
import kotlin.math.log10
import kotlin.math.pow

/**
 * Plays one-shot sound effects through Java Sound and applies a shared volume to each effect's base gain.
 *
 * @property loadEffect Opens the WAV resource for an effect.
 * @property executor Runs effect playback and cleanup in order on a single thread.
 */
internal class AudioPlayback(
    private val loadEffect: (String) -> Clip? = ::loadClip,
    private val executor: Executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "sound-effects").apply { isDaemon = true }
    }
) {
    /** Tracks active effects and the replaceable preview on the effect executor. */
    private val playingEffects = mutableMapOf<Clip, PlayingEffect>()
    private var preview: Clip? = null

    /** The shared level and mute state for all sound effects. */
    val volume = VolumeControl { percent -> executor.execute { updatePlayingEffects(percent) } }

    /**
     * Plays a WAV resource once at its base gain adjusted by the effective [volume].
     *
     * @param fileName The name of the WAV resource.
     * @param gainDb The effect's base gain in decibels.
     * @param onFinished Runs once after cleanup, or when playback is skipped or fails.
     */
    fun playEffect(fileName: String, gainDb: Float = EFFECT_GAIN_DB, onFinished: (() -> Unit)? = null) {
        if (volume.effectivePercent == 0) {
            onFinished?.invoke()
            return
        }
        executor.execute { startEffect(fileName, gainDb, onFinished) }
    }

    /**
     * Replaces the previous volume preview and plays the requested effect once.
     *
     * @param fileName The name of the WAV resource.
     * @param gainDb The effect's base gain in decibels.
     */
    fun playPreview(fileName: String, gainDb: Float) {
        if (volume.effectivePercent == 0) return
        executor.execute {
            preview?.let(::closeEffect)
            preview = startEffect(fileName, gainDb)
        }
    }

    /**
     * Opens and starts one effect if its category is still audible.
     *
     * @param fileName The name of the WAV resource.
     * @param gainDb The effect's base gain in decibels.
     * @param onFinished Runs once when the effect can no longer play.
     * @return The clip if it is still tracked after starting.
     */
    private fun startEffect(fileName: String, gainDb: Float, onFinished: (() -> Unit)? = null): Clip? {
        val clip = if (volume.effectivePercent > 0) runCatching { loadEffect(fileName) }.getOrNull() else null
        if (clip == null) {
            onFinished?.invoke()
            return null
        }
        playingEffects[clip] = PlayingEffect(gainDb, onFinished)
        val percent = volume.effectivePercent
        if (percent == 0) {
            closeEffect(clip)
            return null
        }
        runCatching {
            clip.addLineListener { event ->
                if (event.type == LineEvent.Type.STOP || event.type == LineEvent.Type.CLOSE) {
                    executor.execute { closeEffect(clip) }
                }
            }
            applyVolume(clip, gainDb, percent)
            clip.start()
        }.onFailure { closeEffect(clip) }
        return clip.takeIf { it in playingEffects }
    }

    /** Updates already playing effects or closes them when the effective level reaches zero. */
    private fun updatePlayingEffects(volume: Int) {
        if (volume == 0) {
            playingEffects.keys.toList().forEach(::closeEffect)
        } else {
            playingEffects.toList().forEach { (clip, effect) ->
                runCatching { applyVolume(clip, effect.gainDb, volume) }.onFailure { closeEffect(clip) }
            }
        }
    }

    /** Releases a tracked clip and calls its completion action exactly once. */
    private fun closeEffect(clip: Clip) {
        val effect = playingEffects.remove(clip)
        if (effect == null) return
        if (clip === preview) preview = null
        runCatching { clip.close() }
        effect.onFinished?.invoke()
    }

    private data class PlayingEffect(val gainDb: Float, val onFinished: (() -> Unit)?)

    companion object {
        private const val EFFECT_GAIN_DB = -12f
        private const val DECIBELS_PER_AMPLITUDE_DECADE = 20

        /** The shared playback instance used by all sound effects in the application. */
        val effects = AudioPlayback()

        /**
         * Plays a one-shot effect through the shared playback instance.
         *
         * @param fileName The name of the WAV resource.
         * @param gainDb The effect's base gain in decibels.
         */
        fun playEffect(fileName: String, gainDb: Float = EFFECT_GAIN_DB) = effects.playEffect(fileName, gainDb)

        /**
         * Loads a WAV resource.
         *
         * @param fileName The name of the WAV resource.
         * @return The open clip, or null if the resource or audio device is unavailable.
         */
        fun loadClip(fileName: String): Clip? {
            val resource = AudioPlayback::class.java.getResource("/$fileName")
            if (resource == null) return null
            val clip = runCatching { AudioSystem.getClip() }.getOrNull()
            if (clip == null) return null
            return runCatching {
                AudioSystem.getAudioInputStream(resource).use { clip.open(it) }
                clip
            }.getOrElse {
                clip.close()
                null
            }
        }

        /**
         * Applies a nonzero volume to an open clip using the mixer's gain or volume control.
         *
         * @param clip The clip whose playback level changes.
         * @param baseGainDb The gain in decibels at 100 percent.
         * @param percent The requested volume, from 1 to 100.
         */
        fun applyVolume(clip: Clip, baseGainDb: Float, percent: Int) {
            val fraction = percent.toDouble() / MAX_VOLUME_PERCENT
            when {
                clip.isControlSupported(FloatControl.Type.MASTER_GAIN) -> {
                    val control = clip.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                    val gainDb = baseGainDb + DECIBELS_PER_AMPLITUDE_DECADE * log10(fraction)
                    control.value = gainDb.toFloat().coerceIn(control.minimum, control.maximum)
                }
                clip.isControlSupported(FloatControl.Type.VOLUME) -> {
                    val control = clip.getControl(FloatControl.Type.VOLUME) as FloatControl
                    val level = fraction * 10.0.pow(baseGainDb.toDouble() / DECIBELS_PER_AMPLITUDE_DECADE)
                    control.value = level.toFloat().coerceIn(control.minimum, control.maximum)
                }
            }
        }
    }
}
