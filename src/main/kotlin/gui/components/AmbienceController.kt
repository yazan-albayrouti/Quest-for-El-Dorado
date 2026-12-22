package gui.components

import gui.BackgroundMusic
import gui.GameScene
import gui.background.BackgroundAnimations
import tools.aqua.bgw.core.BoardGameApplication
import java.util.Timer
import kotlin.concurrent.schedule

/**
 * Manages the jungle animations behind the board and the music that plays during the game.
 * The animations and the music start when the first game starts.
 *
 * @param gameScene The scene that the animations run on.
 */
class AmbienceController(gameScene: GameScene) {

    /** The pictures of the jungle animals and lights behind the board. */
    private val backgroundAnimations = BackgroundAnimations(gameScene)

    /** The pictures of [backgroundAnimations]. The scene adds them first, so they stay behind the board. */
    val backgroundPictures = backgroundAnimations.pictures

    /** The music that plays during the game. */
    internal val music = BackgroundMusic(MUSIC_FILE)

    /** True until the first game started, the music only starts by itself the first time. */
    private var firstGame = true

    /** Starts the music and the jungle animations when the first game starts. Later games change nothing. */
    fun onGameStarted() {
        if (!firstGame) return
        firstGame = false
        music.start()
        startAnimationsSoon()
    }

    /**
     * Starts the jungle animations a moment later.
     * The game starts before the scene is on the screen, and animations only run on a scene that is shown.
     */
    private fun startAnimationsSoon() {
        Timer(true).schedule(ANIMATION_START_DELAY) {
            BoardGameApplication.runOnGUIThread { backgroundAnimations.start() }
        }
    }

    private companion object {
        const val MUSIC_FILE = "background_music.wav"
        const val ANIMATION_START_DELAY = 1000L
    }
}
