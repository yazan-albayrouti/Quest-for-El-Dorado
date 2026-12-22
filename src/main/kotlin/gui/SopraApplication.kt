package gui

import entity.Player
import tools.aqua.bgw.core.BoardGameApplication
import tools.aqua.bgw.util.Font
import java.util.Timer
import kotlin.concurrent.schedule
import service.Refreshable
import service.RootService
import java.awt.EventQueue
import java.io.File
import kotlin.system.exitProcess

/**
 * Represents the main application for the SoPra board game.
 * The application initializes the [RootService] and manages the menus over the game scene.
 */
class SopraApplication : BoardGameApplication("SoPra Game") {

    /**
     * The root service instance. This is used to call service methods and access the entity layer.
     */
    val rootService: RootService = RootService()

    /**
     * The scene that shows the game board.
     */
    val gameScene = GameScene(rootService)

    /**
     * The scene that shows the main menu.
     */
    val mainmenuScene = MainMenuScene(this)

    /**
     * The scene that shows the start new game menu.
     */
    val startNewGameScene = StartNewGameScene(this)


    /**
     * The scene between two turns, so the next player can sit down at the computer.
     */
    private val nextPlayerScene = NextPlayerScene(this, rootService)

    /**
     * The scene that shows the leaderboard over all games. The main menu opens it.
     */
    val leaderboardScene = LeaderboardScene(this, rootService)

    /**
     * Initializes the application by displaying the [MainMenuScene].
     * After every ended turn the [NextPlayerScene] is shown, and after the last round the [EndGameScene].
     * Closing the window ends the program.
     * The fonts are loaded before the main menu is shown.
     */
    init {
        loadFont("fonts/Cinzel-Regular.ttf", "Cinzel", Font.FontWeight.NORMAL)
        loadFont("fonts/Cinzel-Bold.ttf", "Cinzel", Font.FontWeight.BOLD)
        loadFont("fonts/CormorantGaramond-SemiBold.ttf", "Cormorant Garamond", Font.FontWeight.NORMAL)
        loadFont("fonts/CormorantGaramond-MediumItalic.ttf", "Cormorant Garamond Italic", Font.FontWeight.NORMAL)
        // the wins are kept in the user folder, so the leaderboard survives a restart of the game
        rootService.leaderboardService.storageFile =
            File(System.getProperty("user.home"), ".wettlauf-nach-el-dorado/leaderboard.txt")
        // closing the window ends the whole program, so the music can not keep it running in the background
        onWindowClosed = { exitProcess(0) }
        // Let the BGW input handler return before the shutdown hook stops its server.
        gameScene.onQuitRequested = { EventQueue.invokeLater(::exit) }
        this.showMenuScene(mainmenuScene)
        rootService.gameService.addRefreshable(
            object : Refreshable {

                /**
                 * Shows the [NextPlayerScene] with the player who is at turn now.
                 */
                override fun refreshAfterEndTurn() {
                    nextPlayerScene.updateNextPlayerLabel()
                    showMenuScene(nextPlayerScene)
                }

                /**
                 * Shows the [EndGameScene] and then plays its animation with the result of the game.
                 *
                 * @param ranking The players who have arrived in El Dorado, the winner first.
                 */
                override fun refreshAfterGameEnd(ranking: List<Player>) {
                    // a new scene for every end, so no animation of an earlier end is still running on it
                    val scene = EndGameScene(this@SopraApplication, rootService)
                    showMenuScene(scene)
                    // the animation only runs on a scene that is on the screen already, so it starts a moment later
                    Timer(true).schedule(END_SCENE_DELAY) {
                        runOnGUIThread { scene.showResult(ranking) }
                    }
                }
            }
        )
    }

    private companion object {
        /** How long the end scene waits before its animation starts, in milliseconds. */
        const val END_SCENE_DELAY = 1000L
    }
}
