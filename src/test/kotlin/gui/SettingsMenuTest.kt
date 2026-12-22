package gui

import entity.CardColor
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.gamecomponentviews.TokenView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.DragEvent
import tools.aqua.bgw.event.DropEvent
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import tools.aqua.bgw.visual.ColorVisual
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Covers the modal settings and its controls through the view event handlers. */
class SettingsMenuTest {

    /** Toggles each category independently while preserving the slider positions and displayed percentages. */
    @Test
    fun testTogglesIndependentMuteButtonsWithoutMovingTheSliders() {
        val music = BackgroundMusic("background_music.wav") { null }.apply { volume.percent = 40 }
        val effects = AudioPlayback({ null }, { it.run() }).apply { volume.percent = 75 }
        val scene = GameScene(RootService())
        val gameViewCount = scene.components.size
        SettingsMenu(scene, music, onQuit = {}, soundEffects = effects).open()
        val views = scene.components.drop(gameViewCount)
        val musicSlider = views.slider("Musiklautstärke")
        val effectSlider = views.slider("Soundeffekte")
        val musicButton = muteButton(musicSlider)
        val effectButton = muteButton(effectSlider)
        val musicOn = musicButton.visual
        val effectsOn = effectButton.visual
        val musicThumbX = musicSlider.filterIsInstance<TokenView>().single().posX
        val effectsThumbX = effectSlider.filterIsInstance<TokenView>().single().posX

        click(musicButton)
        val musicMutedLevel = music.volume.effectivePercent
        val independentEffectLevel = effects.volume.effectivePercent
        val musicOff = musicButton.visual
        val musicMutedText = percentage(musicSlider)
        val musicMutedThumbX = musicSlider.filterIsInstance<TokenView>().single().posX
        click(effectButton)
        click(musicButton)

        assertEquals(0, musicMutedLevel)
        assertEquals(75, independentEffectLevel)
        assertNotSame(musicOn, musicOff)
        assertEquals("40 %", musicMutedText)
        assertEquals(musicThumbX, musicMutedThumbX)
        assertEquals(40, music.volume.effectivePercent)
        assertSame(musicOn, musicButton.visual)
        assertTrue(effects.volume.isMuted)
        assertNotSame(effectsOn, effectButton.visual)
        assertEquals("75 %", percentage(effectSlider))
        assertEquals(effectsThumbX, effectSlider.filterIsInstance<TokenView>().single().posX)
    }

    /** Preserves both mute switches on reopening and restores a volume selected while muted. */
    @Test
    fun testReopensMutedAndAppliesTheChangedLevelOnUnmute() {
        val music = BackgroundMusic("background_music.wav") { null }
        val effects = AudioPlayback({ null }, { it.run() })
        val scene = GameScene(RootService())
        val gameViewCount = scene.components.size
        val menu = SettingsMenu(scene, music, onQuit = {}, soundEffects = effects)
        menu.open()
        val views = scene.components.drop(gameViewCount)
        val musicSlider = views.slider("Musiklautstärke")
        val effectSlider = views.slider("Soundeffekte")

        click(muteButton(musicSlider))
        click(muteButton(effectSlider))
        press(track(musicSlider), x = 800)
        val mutedMusicIcon = muteButton(musicSlider).visual
        val mutedEffectsIcon = muteButton(effectSlider).visual
        click(views.button("Spiel fortsetzen"))
        menu.open()
        val reopened = scene.components.drop(gameViewCount)
        val reopenedMusic = reopened.slider("Musiklautstärke")
        val reopenedEffects = reopened.slider("Soundeffekte")
        val musicWasMuted = music.volume.isMuted
        val musicLevelOnReopen = music.volume.effectivePercent
        val musicIconOnReopen = muteButton(reopenedMusic).visual
        click(muteButton(reopenedMusic))

        assertTrue(musicWasMuted)
        assertEquals(0, musicLevelOnReopen)
        assertSame(mutedMusicIcon, musicIconOnReopen)
        assertEquals("25 %", percentage(reopenedMusic))
        assertEquals(25, music.volume.effectivePercent)
        assertTrue(effects.volume.isMuted)
        assertSame(mutedEffectsIcon, muteButton(reopenedEffects).visual)
    }

    /** Opens the settings above the game, resumes the same state and selections, and retains the music setting. */
    @Test
    fun testOpensAndResumesWithTheSameGameAndSelections() {
        val root = RootService()
        val scene = GameScene(root)
        root.gameService.startGame(
            listOf(RED, BLUE), boardFields = scene.boardFields, startPositions = scene.numberedStartPositions
        )
        val game = checkNotNull(root.currentGame)
        val stateBefore = game.currentState.clone()
        val token = scene.components.filterIsInstance<TokenView>().first()
        val hand = scene.components.filterIsInstance<Pane<*>>().single { pane ->
            pane.components.any { it is CardView }
        }
        val card = hand.components.filterIsInstance<CardView>().first()
        val gear = scene.components.filterIsInstance<Button>().single { it.posX == 1840.0 }
        click(token)
        click(card)
        val tokenScale = token.scaleX
        val cardScale = card.scaleX
        val gameViews = scene.components.toList()

        click(gear)
        val menu = scene.components.drop(gameViews.size)
        press(track(menu.slider("Musiklautstärke")), x = 960)
        click(menu.button("Spiel fortsetzen"))
        val viewsAfterResume = scene.components.toList()
        click(gear)
        val reopened = scene.components.drop(gameViews.size)

        assertEquals(gameViews, viewsAfterResume)
        assertSame(game, root.currentGame)
        assertEquals(stateBefore, game.currentState)
        assertTrue(game.undoStack.isEmpty())
        assertTrue(game.redoStack.isEmpty())
        assertTrue(tokenScale > 1.0 && cardScale > 1.0)
        assertEquals(tokenScale, token.scaleX)
        assertEquals(cardScale, card.scaleX)
        assertEquals(menu, reopened)
        assertEquals("50 %", percentage(reopened.slider("Musiklautstärke")))
    }

    /** Places the full-scene backdrop and all settings controls above the game without changing its layers. */
    @Test
    fun testSettingsOverlayIsAboveGameComponents() {
        val root = RootService()
        val scene = GameScene(root)
        root.gameService.startGame(
            listOf(RED, BLUE), boardFields = scene.boardFields, startPositions = scene.numberedStartPositions
        )
        val gameLayers = scene.components.associateWith { it.zIndex }
        val highestGameLayer = gameLayers.values.max()
        val gear = scene.components.filterIsInstance<Button>().single { it.posX == 1840.0 }

        click(gear)
        val overlay = scene.components.filterNot { it in gameLayers }
        val backdrop = overlay.filterIsInstance<Label>().single { it.visual is ColorVisual }

        assertTrue(overlay.all { it.zIndex > highestGameLayer })
        assertSame(backdrop, overlay.first())
        assertEquals(0.0, backdrop.posX)
        assertEquals(0.0, backdrop.posY)
        assertEquals(scene.width, backdrop.width)
        assertEquals(scene.height, backdrop.height)

        click(overlay.button("Spiel fortsetzen"))

        assertEquals(gameLayers.keys.toList(), scene.components)
        assertEquals(gameLayers, scene.components.associateWith { it.zIndex })
    }

    /** Changes each slider independently, updates its percentage during drag and clamps out-of-track coordinates. */
    @Test
    fun testChangesAndDisplaysIndependentVolumesWhileDragging() {
        val music = BackgroundMusic("background_music.wav") { null }
        val effects = AudioPlayback({ null }, { it.run() })
        val scene = GameScene(RootService())
        val gameViewCount = scene.components.size
        SettingsMenu(scene, music, onQuit = {}, soundEffects = effects).open()
        val views = scene.components.drop(gameViewCount)
        val musicSlider = views.slider("Musiklautstärke")
        val effectsSlider = views.slider("Soundeffekte")
        val handle = musicSlider.filterIsInstance<TokenView>().single()

        checkNotNull(handle.onMousePressed)(MouseEvent(MouseButtonType.LEFT_BUTTON, 1280, 399))
        checkNotNull(handle.onDragGestureMoved)(DragEvent(handle, 960.0, 480.0))
        val musicDuringDrag = music.volume.percent
        val labelDuringDrag = percentage(musicSlider)
        val effectsDuringDrag = effects.volume.percent
        checkNotNull(handle.onDragGestureMoved)(DragEvent(handle, 500.0, 399.0))
        checkNotNull(handle.onDragGestureEnded)(DropEvent(handle, null), false)
        press(track(effectsSlider), x = 1152)

        assertEquals(50, musicDuringDrag)
        assertEquals("50 %", labelDuringDrag)
        assertEquals(100, effectsDuringDrag)
        assertEquals(0, music.volume.percent)
        assertEquals("0 %", percentage(musicSlider))
        assertEquals(80, effects.volume.percent)
        assertEquals("80 %", percentage(effectsSlider))
    }

    /** Plays a click only for an enabled action and exits once after the quit sound finishes. */
    @Test
    fun testWaitsForQuitSoundAndDisablesSaving() {
        val music = BackgroundMusic("background_music.wav") { null }
        val clickSound = RecordingClip()
        val loaded = mutableListOf<String>()
        val effects = AudioPlayback(
            { file ->
                loaded.add(file)
                clickSound.clip.takeIf { file == CLICK_SOUND }
            },
            { it.run() }
        )
        var exits = 0
        val scene = GameScene(RootService())
        val gameViewCount = scene.components.size
        SettingsMenu(scene, music, onQuit = { exits++ }, soundEffects = effects).open()
        val views = scene.components.drop(gameViewCount)
        val save = views.button("Spiel speichern")
        val quitButton = views.button("Spiel verlassen")

        save.onMouseClicked?.invoke(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
        click(quitButton)
        click(quitButton)
        val exitsBeforeSoundFinished = exits
        clickSound.finish()
        clickSound.finish()

        assertTrue(save.isDisabled)
        assertNull(save.onMouseClicked)
        assertEquals(listOf(OPEN_SOUND, CLICK_SOUND), loaded)
        assertEquals(-12f, clickSound.gain.value, 0.01f)
        assertEquals(1, clickSound.starts)
        assertEquals(0, exitsBeforeSoundFinished)
        assertEquals(1, clickSound.closes)
        assertEquals(1, exits)
    }

    /** Plays one opening sound per actual opening and a click when resuming the game. */
    @Test
    fun testPlaysSoundsForOpenAndResume() {
        val loaded = mutableListOf<String>()
        val effects = AudioPlayback(
            { file ->
                loaded.add(file)
                RecordingClip().clip
            },
            { it.run() }
        )
        val scene = GameScene(RootService())
        val gameSize = scene.components.size
        val menu = SettingsMenu(scene, BackgroundMusic("background_music.wav") { null }, {}, effects)

        menu.open()
        menu.open()
        click(scene.components.drop(gameSize).button("Spiel fortsetzen"))
        val sizeAfterResume = scene.components.size
        menu.open()

        assertEquals(listOf(OPEN_SOUND, CLICK_SOUND, OPEN_SOUND), loaded)
        assertEquals(gameSize, sizeAfterResume)
    }

    /** Exits once when muted without loading either menu effect. */
    @Test
    fun testQuitsWhileMutedWithoutLoadingAudio() {
        val loaded = mutableListOf<String>()
        val effects = AudioPlayback(
            { file ->
                loaded.add(file)
                null
            },
            { it.run() }
        )
        effects.volume.isMuted = true
        val scene = GameScene(RootService())
        val gameSize = scene.components.size
        var exits = 0
        SettingsMenu(scene, BackgroundMusic("background_music.wav") { null }, { exits++ }, effects).open()
        val quit = scene.components.drop(gameSize).button("Spiel verlassen")

        click(quit)
        click(quit)

        assertTrue(loaded.isEmpty())
        assertEquals(1, exits)
    }

    /** Previews a changed effect track at the green card gain and skips unchanged, muted and zero levels. */
    @Test
    fun testPreviewsOnlyAudibleChangesOnTheEffectTrack() {
        val loaded = mutableListOf<String>()
        val preview = RecordingClip()
        val effects = AudioPlayback(
            { file ->
                loaded.add(file)
                preview.clip.takeIf { file == CardSounds.fileFor(CardColor.GREEN) }
            },
            { it.run() }
        )
        val scene = GameScene(RootService())
        val gameSize = scene.components.size
        SettingsMenu(scene, BackgroundMusic("background_music.wav") { null }, {}, effects).open()
        val views = scene.components.drop(gameSize)
        val musicTrack = track(views.slider("Musiklautstärke"))
        val effectTrack = track(views.slider("Soundeffekte"))

        press(musicTrack, x = 960)
        press(effectTrack, x = 960)
        val previewGain = preview.gain.value
        press(effectTrack, x = 960)
        press(effectTrack, x = 640)
        click(muteButton(views.slider("Soundeffekte")))
        press(effectTrack, x = 1152)

        assertEquals(listOf(OPEN_SOUND, CardSounds.fileFor(CardColor.GREEN)), loaded)
        assertEquals(1, preview.starts)
        assertEquals(-9.02f, previewGain, 0.01f)
        assertEquals(80, effects.volume.percent)
    }

    /** Previews once after releasing a changed drag and skips a drag that returns to the starting level. */
    @Test
    fun testPreviewsEffectDragOnlyAfterAChangedRelease() {
        val loaded = mutableListOf<String>()
        val effects = AudioPlayback(
            { file ->
                loaded.add(file)
                null
            },
            { it.run() }
        )
        val scene = GameScene(RootService())
        val gameSize = scene.components.size
        SettingsMenu(scene, BackgroundMusic("background_music.wav") { null }, {}, effects).open()
        val slider = scene.components.drop(gameSize).slider("Soundeffekte")
        val handle = slider.filterIsInstance<TokenView>().single()

        press(handle, x = 1280)
        checkNotNull(handle.onDragGestureMoved)(DragEvent(handle, 1152.0, 513.0))
        checkNotNull(handle.onDragGestureMoved)(DragEvent(handle, 960.0, 513.0))
        val loadsBeforeRelease = loaded.toList()
        checkNotNull(handle.onDragGestureEnded)(DropEvent(handle, null), false)
        press(handle, x = 960)
        checkNotNull(handle.onDragGestureMoved)(DragEvent(handle, 1152.0, 513.0))
        checkNotNull(handle.onDragGestureMoved)(DragEvent(handle, 960.0, 513.0))
        checkNotNull(handle.onDragGestureEnded)(DropEvent(handle, null), false)

        assertEquals(listOf(OPEN_SOUND), loadsBeforeRelease)
        assertEquals(listOf(OPEN_SOUND, CardSounds.fileFor(CardColor.GREEN)), loaded)
        assertEquals(50, effects.volume.percent)
    }

    /** Clicks a view using coordinates in the game scene. */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }

    /** Presses a track at the given horizontal scene coordinate. */
    private fun press(view: ComponentView, x: Int) {
        checkNotNull(view.onMousePressed)(MouseEvent(MouseButtonType.LEFT_BUTTON, x, 0))
    }

    /** Finds the action button behind its independent caption. */
    private fun List<ComponentView>.button(caption: String): Button {
        val label = filterIsInstance<Label>().single { it.text == caption }
        return filterIsInstance<Button>().single { it.posY == label.posY }
    }

    /** Finds the slider belonging to the named audio category. */
    private fun List<ComponentView>.slider(caption: String): List<ComponentView> {
        val top = filterIsInstance<Label>().single { it.text == caption }.posY
        return filter { it.posY in top..<top + 92 }
    }

    /** Finds the clickable track of a slider. */
    private fun track(slider: List<ComponentView>): Label =
        slider.filterIsInstance<Label>().single { it.onMousePressed != null }

    /** Finds the mute button belonging to a single slider. */
    private fun muteButton(slider: List<ComponentView>): Button = slider.filterIsInstance<Button>().single()

    /** Reads the percentage currently displayed on a slider. */
    private fun percentage(slider: List<ComponentView>): String =
        slider.filterIsInstance<Label>().single { it.text.endsWith(" %") }.text

    private companion object {
        const val OPEN_SOUND = "sounds/settings/settings_open.wav"
        const val CLICK_SOUND = "sounds/settings/settings_click.wav"
    }
}
