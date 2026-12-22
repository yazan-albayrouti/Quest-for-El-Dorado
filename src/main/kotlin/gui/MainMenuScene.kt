package gui

import service.Refreshable
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.core.MenuScene
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual

/**
 * Main scene of [SopraApplication].
 * Option to start or quit
 * the game.
 * The leaderboard button opens the [LeaderboardScene].
 *
 * @param app The main [SopraApplication] containing all other scenes.
 */
class MainMenuScene(
    private val app: SopraApplication
): MenuScene(1920, 1080, background = ImageVisual("menu_background.jpg")), Refreshable {

    private val xPos = 1920/2

    val MENU_BUTTON = ImageVisual("menu_button.png")

    private val menuLabel: Label =
        Label(
            posX=xPos - 400,
            posY=100,
            width=800,
            height=240,
            text="Der Wettlauf nach El Dorado",
            font = Font(fontWeight = Font.FontWeight.BOLD, size = 32, color = Color(228, 173, 63))
        ).apply {
            scale = 3.0
        }

    val quitButton: Button =
        Button(
            posX=xPos - 150,
            posY=800,
            width=300,
            height=70,
            text="Quit Game",
            font = Font(fontWeight = Font.FontWeight.BOLD, size =24, color = Color(222, 184, 96)),
            visual = MENU_BUTTON
        ).apply {
            onMouseClicked = {
                app.exit()
            }
            scale = 2.0
        }
    val startButton: Button =
        Button(
            posX=xPos - 150,
            posY=400,
            width=300,
            height=70,
            text="Start Game",
            font = Font(fontWeight = Font.FontWeight.BOLD, size=24, color = Color(222, 184, 96)),
            visual = MENU_BUTTON
        ).apply {
            onMouseClicked = {
                app.showMenuScene(app.startNewGameScene)
            }
            scale = 2.0
        }
    val leaderBoardButton: Button =
        Button(
            posX=xPos - 150,
            posY=600,
            width=300,
            height=70,
            text="Leaderboard",
            font = Font(fontWeight = Font.FontWeight.BOLD, size=24, color = Color(222, 184, 96)),
            visual = MENU_BUTTON
        ).apply {
            onMouseClicked = {
                app.leaderboardScene.refresh()
                app.showMenuScene(app.leaderboardScene)
            }
            scale = 2.0
        }

    init {
        addComponents(
            menuLabel,
            quitButton,
            startButton,
            leaderBoardButton
        )
    }
}
