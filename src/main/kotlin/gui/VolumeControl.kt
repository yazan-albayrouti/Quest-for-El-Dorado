package gui

/** The percentage that preserves a sound's original gain. */
internal const val MAX_VOLUME_PERCENT = 100

/**
 * Stores the selected level and mute state of one audio category.
 *
 * @property onEffectiveVolumeChanged Receives the playback level when it changes.
 */
internal class VolumeControl(private val onEffectiveVolumeChanged: (Int) -> Unit) {
    @Volatile
    private var state = State(MAX_VOLUME_PERCENT, isMuted = false)

    /**
     * The selected volume, including while playback is muted.
     *
     * @throws IllegalArgumentException If a value outside 0 to 100 is assigned.
     */
    @set:Synchronized
    var percent: Int
        get() = state.percent
        set(value) {
            require(value in 0..MAX_VOLUME_PERCENT) { "Volume must be between 0 and 100." }
            update(state.copy(percent = value))
        }

    /** Whether playback is muted independently of the selected level. */
    @set:Synchronized
    var isMuted: Boolean
        get() = state.isMuted
        set(value) = update(state.copy(isMuted = value))

    /** The level to apply to playback, which is zero while muted. */
    val effectivePercent: Int get() = state.effectivePercent

    /**
     * Publishes the state and notifies playback only when the effective level changes.
     *
     * @param newState The selected volume and mute state to store.
     */
    private fun update(newState: State) {
        val previousPercent = state.effectivePercent
        state = newState
        if (previousPercent != newState.effectivePercent) onEffectiveVolumeChanged(newState.effectivePercent)
    }

    private data class State(val percent: Int, val isMuted: Boolean) {
        val effectivePercent: Int get() = if (isMuted) 0 else percent
    }
}
