package gui

import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.TokenView
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Displays the in-game settings as a modal overlay on [GameScene].
 * The overlay accepts draggable components and intercepts mouse input over the full board.
 *
 * @property gameScene The scene that displays the settings and keeps the underlying game views.
 * @param music The background music of the current application.
 * @param onQuit Exits the application.
 * @property soundEffects The shared playback for one-shot sound effects.
 */
internal class SettingsMenu(
    private val gameScene: GameScene,
    music: BackgroundMusic,
    onQuit: () -> Unit,
    private val soundEffects: AudioPlayback = AudioPlayback.effects
) {

    private val quitRequested = AtomicBoolean()

    private val musicSlider = VolumeSlider(
        MUSIC_SLIDER_Y, "Musiklautstärke", music.volume, "music_on.png", "music_off.png"
    )
    private val effectSlider = VolumeSlider(
        EFFECT_SLIDER_Y, "Soundeffekte", soundEffects.volume,
        "${SETTINGS_ART}sound_on.png", "${SETTINGS_ART}sound_off.png"
    ) { CardSounds.previewGreen(soundEffects) }

    private val backdrop = Label(
        posX = 0, posY = 0, width = SCENE_WIDTH, height = SCENE_HEIGHT, visual = ColorVisual(Color.BLACK)
    ).apply {
        opacity = BACKGROUND_OPACITY
        onMouseClicked = { }
    }

    /** The modal controls in drawing order. BGW routes the drag gestures to scene components. */
    private val components: List<ComponentView> = listOf(
        backdrop,
        Label(
            posX = (SCENE_WIDTH - PANEL_WIDTH) / 2,
            posY = PANEL_Y,
            width = PANEL_WIDTH,
            height = PANEL_HEIGHT,
            visual = ImageVisual("${SETTINGS_ART}settings_background.png")
        ),
        Label(
            posX = 0, posY = TITLE_Y, width = SCENE_WIDTH, height = TITLE_HEIGHT,
            text = "Einstellungen",
            font = Font(family = "Cinzel", fontWeight = Font.FontWeight.BOLD, size = TITLE_SIZE, color = TEXT_COLOR)
        )
    ) + musicSlider.components + effectSlider.components +
        actionViews(RESUME_Y, "Spiel fortsetzen", ::close) +
        actionViews(SAVE_Y, "Spiel speichern") +
        actionViews(QUIT_Y, "Spiel verlassen", onQuit, waitForSound = true)

    /** Adds all modal controls on one layer above the game, preserving their drawing order. */
    fun open() {
        if (backdrop in gameScene.components) return
        musicSlider.refresh()
        effectSlider.refresh()
        components.forEach { it.zIndex = SETTINGS_OVERLAY_Z }
        gameScene.addComponents(components)
        soundEffects.playEffect(OPEN_SOUND)
    }

    /** Removes the modal controls so play can continue with the same game views. */
    private fun close() {
        gameScene.removeComponents(components)
    }

    /**
     * Creates a button and its caption. An action without a handler is disabled.
     *
     * @param top The vertical position of the button.
     * @param caption The text displayed over the button.
     * @param action The operation triggered by an enabled button.
     * @param waitForSound Whether the operation exits after the click sound finishes.
     * @return The button and its caption in drawing order.
     */
    private fun actionViews(
        top: Int, caption: String, action: (() -> Unit)? = null, waitForSound: Boolean = false
    ): List<ComponentView> {
        val left = (SCENE_WIDTH - BUTTON_WIDTH) / 2
        val button = Button(
            posX = left, posY = top, width = BUTTON_WIDTH, height = BUTTON_HEIGHT,
            visual = ImageVisual("${SETTINGS_ART}settings_button.png", 2172, 540, 0, 85)
        ).apply {
            isDisabled = action == null
            opacity = if (isDisabled) DISABLED_OPACITY else 1.0
            if (action != null) onMouseClicked = { runAction(action, waitForSound) }
        }
        val label = Label(
            posX = left, posY = top, width = BUTTON_WIDTH, height = BUTTON_HEIGHT,
            text = caption, font = actionFont
        ).apply {
            isDisabled = true
            opacity = button.opacity
        }
        return listOf(button, label)
    }

    /**
     * Plays the action sound and queues a quit operation at most once.
     *
     * @param action The operation requested by the button.
     * @param waitForSound Whether the operation exits after playback.
     */
    private fun runAction(action: () -> Unit, waitForSound: Boolean) {
        if (waitForSound) {
            if (quitRequested.compareAndSet(false, true)) soundEffects.playEffect(CLICK_SOUND, onFinished = action)
        } else if (!quitRequested.get()) {
            soundEffects.playEffect(CLICK_SOUND)
            action()
        }
    }

    private companion object {
        const val OPEN_SOUND = "sounds/settings/settings_open.wav"
        const val CLICK_SOUND = "sounds/settings/settings_click.wav"
        const val SETTINGS_OVERLAY_Z = 30
        const val SCENE_HEIGHT = 1080
        const val BACKGROUND_OPACITY = 0.68
        const val PANEL_WIDTH = 1060
        const val PANEL_HEIGHT = 848
        const val PANEL_Y = 117
        const val TITLE_Y = 218
        const val TITLE_HEIGHT = 64
        const val TITLE_SIZE = 46
        const val MUSIC_SLIDER_Y = 330
        const val EFFECT_SLIDER_Y = 443
        const val RESUME_Y = 560
        const val SAVE_Y = 674
        const val QUIT_Y = 788
        const val BUTTON_WIDTH = 438
        const val BUTTON_HEIGHT = 109
        const val ACTION_FONT_SIZE = 38
        const val DISABLED_OPACITY = 0.54
        val actionFont = Font(family = TEXT_FAMILY, size = ACTION_FONT_SIZE, color = TEXT_COLOR)
    }
}

/**
 * Displays one audio category's volume slider and mute button.
 *
 * @param top The vertical position of this slider row in the menu.
 * @param caption The name of the audio category shown above the track.
 * @property volume Provides the selected percentage and mute state for the audio category.
 * @param unmutedIcon The resource shown on the mute button while the category is unmuted.
 * @param mutedIcon The resource shown on the mute button while the category is muted.
 * @property onVolumeCommitted Runs after a track press or drag that changes the selected volume.
 */
private class VolumeSlider(
    top: Int,
    caption: String,
    private val volume: VolumeControl,
    unmutedIcon: String,
    mutedIcon: String,
    private val onVolumeCommitted: (() -> Unit)? = null
) {

    private val unmutedVisual = ImageVisual(unmutedIcon)
    private val mutedVisual = ImageVisual(mutedIcon)

    private val muteButton = Button(
        posX = TRACK_START - MUTE_BUTTON_GAP - MUTE_BUTTON_SIZE,
        posY = top + (CAPTION_HEIGHT - MUTE_BUTTON_SIZE) / 2,
        width = MUTE_BUTTON_SIZE,
        height = MUTE_BUTTON_SIZE,
        visual = unmutedVisual
    ).apply {
        onMouseClicked = {
            volume.isMuted = !volume.isMuted
            refreshMuteIcon()
        }
    }

    private val percentage = Label(
        posX = TRACK_START, posY = top, width = TRAVEL_WIDTH, height = CAPTION_HEIGHT,
        alignment = Alignment.CENTER_RIGHT,
        font = Font(family = TEXT_FAMILY, size = PERCENT_FONT_SIZE, color = TEXT_COLOR)
    ).apply { isDisabled = true }

    private val thumb = Label(
        posY = top + THUMB_Y, width = THUMB_SIZE, height = THUMB_SIZE,
        visual = ImageVisual("${SETTINGS_ART}volume_thumb.png", 895, 895, 316, 63)
    ).apply { isDisabled = true }

    // BGW moves a drag preview with the pointer. The invisible token keeps the visible artwork on the track.
    private val dragHandle = TokenView(
        posY = top + THUMB_Y, width = THUMB_SIZE, height = THUMB_SIZE, visual = Visual.EMPTY
    ).apply {
        isDraggable = true
    }

    private var dragOffsetX = 0.0
    private var dragStartVolume: Int? = null

    /** The controls and artwork in drawing order. */
    val components: List<ComponentView>

    init {
        val name = Label(
            posX = TRACK_START, posY = top, width = TRAVEL_WIDTH, height = CAPTION_HEIGHT,
            text = caption, alignment = Alignment.CENTER_LEFT,
            font = Font(family = TEXT_FAMILY, size = CAPTION_FONT_SIZE, color = TEXT_COLOR)
        ).apply { isDisabled = true }
        val track = Label(
            posX = TRACK_ART_X, posY = top + TRACK_ART_Y, width = TRACK_ART_WIDTH, height = TRACK_ART_HEIGHT,
            visual = ImageVisual("${SETTINGS_ART}volume_track.png", 2160, 130, 6, 294)
        ).apply {
            onMousePressed = { event ->
                if (event.button == MouseButtonType.LEFT_BUTTON) {
                    val previousVolume = volume.percent
                    updateFromPointer(event.posX.toDouble())
                    dragHandle.posX = thumb.posX
                    if (volume.percent != previousVolume) onVolumeCommitted?.invoke()
                }
            }
        }
        dragHandle.onMousePressed = {
            if (it.button == MouseButtonType.LEFT_BUTTON) {
                dragOffsetX = it.posX.toDouble() - thumb.posX - HALF_THUMB
                dragStartVolume = volume.percent
            }
        }
        dragHandle.onDragGestureMoved = { updateFromPointer(it.posX - dragOffsetX) }
        dragHandle.onDragGestureEnded = { _, _ ->
            val previousVolume = dragStartVolume
            dragStartVolume = null
            dragHandle.posX = thumb.posX
            if (previousVolume != null && previousVolume != volume.percent) onVolumeCommitted?.invoke()
        }
        components = listOf(muteButton, name, percentage, track, thumb, dragHandle)
    }

    /** Displays the current mute state and selected volume and aligns the drag target with the thumb. */
    fun refresh() {
        dragStartVolume = null
        refreshMuteIcon()
        displayVolume(volume.percent)
        dragHandle.posX = thumb.posX
    }

    /** Shows the mute state using the corresponding button artwork. */
    private fun refreshMuteIcon() {
        muteButton.visual = if (volume.isMuted) mutedVisual else unmutedVisual
    }

    /** Converts a scene coordinate to a percentage and applies it to the audio category. */
    private fun updateFromPointer(pointerX: Double) {
        val fraction = ((pointerX - TRACK_START) / TRAVEL_WIDTH).coerceIn(0.0, 1.0)
        val percent = (fraction * MAX_VOLUME_PERCENT).roundToInt()
        volume.percent = percent
        displayVolume(percent)
    }

    /** Updates the caption and artwork while leaving the active drag target in place. */
    private fun displayVolume(percent: Int) {
        percentage.text = "$percent %"
        thumb.posX = TRACK_START + percent.toDouble() / MAX_VOLUME_PERCENT * TRAVEL_WIDTH - HALF_THUMB
    }

    private companion object {
        const val CAPTION_HEIGHT = 48
        const val CAPTION_FONT_SIZE = 36
        const val MUTE_BUTTON_GAP = 15
        const val MUTE_BUTTON_SIZE = 42
        const val PERCENT_FONT_SIZE = 32
        const val TRACK_START = 640
        const val TRAVEL_WIDTH = 640
        const val TRACK_ART_X = 633
        const val TRACK_ART_Y = 51
        const val TRACK_ART_WIDTH = 655
        const val TRACK_ART_HEIGHT = 39.42
        const val THUMB_Y = 47
        const val THUMB_SIZE = 44
        const val HALF_THUMB = THUMB_SIZE / 2.0
    }
}

private const val SCENE_WIDTH = 1920
private const val SETTINGS_ART = "settings/"
private const val TEXT_FAMILY = "Cormorant Garamond"
private val TEXT_COLOR = Color(255, 236, 190)
