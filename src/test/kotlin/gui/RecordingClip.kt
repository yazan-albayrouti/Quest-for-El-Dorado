package gui

import java.lang.reflect.Proxy
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import javax.sound.sampled.LineEvent
import javax.sound.sampled.LineListener

/**
 * Records the Java Sound calls relevant to volume and playback without opening a mixer.
 *
 * @param startFails Whether starting the clip should simulate a playback failure.
 */
internal class RecordingClip(startFails: Boolean = false) {
    val gain = object : FloatControl(Type.MASTER_GAIN, -80f, 6f, 0.01f, 0, 0f, "dB") {}
    val loops = mutableListOf<Int>()
    var starts = 0
        private set
    var stops = 0
        private set
    var closes = 0
        private set
    var frame = 0

    private val listeners = mutableListOf<LineListener>()

    val clip = Proxy.newProxyInstance(Clip::class.java.classLoader, arrayOf(Clip::class.java)) { proxy, method, args ->
        when (method.name) {
            "isControlSupported" -> args[0] == gain.type
            "getControl" -> gain
            "loop" -> loops.add(args[0] as Int)
            "start" -> {
                check(!startFails) { "Playback failed" }
                starts++
            }
            "stop" -> stops++
            "close" -> closes++
            "setFramePosition" -> frame = args[0] as Int
            "getFramePosition" -> frame
            "addLineListener" -> listeners.add(args[0] as LineListener)
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args[0]
            else -> error("Unexpected clip operation: ${method.name}")
        }
    } as Clip

    /** Simulates the stop event posted by Java Sound when a one-shot clip finishes. */
    fun finish() {
        val event = LineEvent(clip, LineEvent.Type.STOP, frame.toLong())
        listeners.forEach { it.update(event) }
    }
}
