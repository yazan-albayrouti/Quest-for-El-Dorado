package gui


import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Verifies shared sound-effect levels and clip cleanup without an audio device. */
class AudioPlaybackTest {

    /** Replaces only the prior preview, even while the same clip resource plays as a regular effect. */
    @Test
    fun testReplacesPreviewWithoutClosingARegularEffect() {
        val regular = RecordingClip()
        val firstPreview = RecordingClip()
        val secondPreview = RecordingClip()
        val clips = listOf(regular, firstPreview, secondPreview).iterator()
        var firstPreviewClosedBeforeReplacement = false
        val playback = AudioPlayback(
            {
                val next = clips.next()
                if (next === secondPreview) firstPreviewClosedBeforeReplacement = firstPreview.closes == 1
                next.clip
            },
            { it.run() }
        )
        playback.playEffect("card")
        playback.playPreview("card", gainDb = -3f)

        playback.playPreview("card", gainDb = -3f)
        firstPreview.finish()

        assertEquals(0, regular.closes)
        assertTrue(firstPreviewClosedBeforeReplacement)
        assertEquals(1, firstPreview.closes)
        assertEquals(1, secondPreview.starts)
        assertEquals(0, secondPreview.closes)
    }

    /** Completes silently at zero or when no audio clip is available. */
    @Test
    fun testCompletesWhenPlaybackIsSkippedOrUnavailable() {
        var loads = 0
        var completions = 0
        val playback = AudioPlayback(
            {
                loads++
                null
            },
            { it.run() }
        )
        playback.volume.percent = 0

        playback.playEffect("silent", onFinished = { completions++ })
        val loadsAtZero = loads
        val completionsAtZero = completions
        playback.volume.percent = 100
        playback.playEffect("unavailable", onFinished = { completions++ })

        assertEquals(0, loadsAtZero)
        assertEquals(1, completionsAtZero)
        assertEquals(1, loads)
        assertEquals(2, completions)
    }

    /** Releases a clip whose start fails and completes once even if a stop arrives later. */
    @Test
    fun testCompletesAfterPlaybackFailure() {
        val clip = RecordingClip(startFails = true)
        var completions = 0
        val playback = AudioPlayback({ clip.clip }, { it.run() })

        playback.playEffect("failed", onFinished = { completions++ })
        clip.finish()

        assertEquals(1, clip.closes)
        assertEquals(1, completions)
    }

    /** Silences existing and new effects during mute, then applies the updated level to the next effect. */
    @Test
    fun testRestoresTheUpdatedEffectVolumeAfterUnmuting() {
        val active = RecordingClip()
        val next = RecordingClip()
        val loaded = mutableListOf<String>()
        val playback = AudioPlayback(
            { file ->
                loaded.add(file)
                if (file == "active") active.clip else next.clip
            },
            { it.run() }
        )
        playback.volume.percent = 60
        playback.playEffect("active")

        playback.volume.isMuted = true
        val levelOnMute = playback.volume.percent
        playback.volume.percent = 100
        playback.playEffect("muted at maximum")
        playback.volume.percent = 25
        playback.playEffect("still muted")
        val stayedMuted = playback.volume.isMuted
        playback.volume.isMuted = false
        playback.playEffect("next")

        assertEquals(60, levelOnMute)
        assertTrue(stayedMuted)
        assertEquals(1, active.closes)
        assertEquals(listOf("active", "next"), loaded)
        assertEquals(25, playback.volume.percent)
        assertEquals(1, next.starts)
        assertEquals(-24.04f, next.gain.value, 0.01f)
    }

    /** Attenuates playing and newly started sounds while preserving their different base gains. */
    @Test
    fun testAdjustsDifferentEffectTypesByTheSameAmount() {
        val card = RecordingClip()
        val deck = RecordingClip()
        val removal = RecordingClip()
        val clips = mapOf(
            "sounds/card/green_jungle.wav" to card.clip,
            "sounds/card/card_flip.wav" to deck.clip,
            "sounds/card/card_close.wav" to removal.clip
        )
        val playback = AudioPlayback(clips::get) { it.run() }

        playback.playEffect("sounds/card/green_jungle.wav", gainDb = -3f)
        playback.playEffect("sounds/card/card_flip.wav")
        val baseCardGain = card.gain.value
        val baseDeckGain = deck.gain.value
        playback.volume.percent = 50
        playback.playEffect("sounds/card/card_close.wav")

        assertEquals(-3f, baseCardGain, 0.01f)
        assertEquals(-12f, baseDeckGain, 0.01f)
        assertEquals(-9.02f, card.gain.value, 0.01f)
        assertEquals(-18.02f, deck.gain.value, 0.01f)
        assertEquals(deck.gain.value, removal.gain.value, 0.01f)
        assertEquals(listOf(1, 1, 1), listOf(card.starts, deck.starts, removal.starts))
    }

    /** Closes an active effect and skips new effects at zero, then plays new sounds again when unmuted. */
    @Test
    fun testMutesCurrentAndNewEffectsAndAllowsPlaybackAfterUnmuting() {
        val card = RecordingClip()
        val deck = RecordingClip()
        val loaded = mutableListOf<String>()
        val playback = AudioPlayback(
            { file ->
                loaded.add(file)
                if (file == "card") card.clip else deck.clip
            },
            { it.run() }
        )
        playback.playEffect("card")

        playback.volume.percent = 0
        playback.playEffect("muted")
        playback.volume.percent = 100
        playback.playEffect("deck")
        deck.finish()

        assertEquals(listOf("card", "deck"), loaded)
        assertEquals(1, card.closes)
        assertEquals(1, deck.starts)
        assertEquals(1, deck.closes)
    }
}
