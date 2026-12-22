package gui

import service.RootService
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.BoardGameApplication
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.core.MenuScene
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual

/**
 * Scene that is shown between two turns, so the players can change seats at the same computer.
 * The game stays visible behind it, but blurred and so dark that the cards of the last player can not be read.
 * A wooden banner in the middle shows which player is at turn now, with the figure in the color of that player.
 * With the button the next player goes back to the game.
 *
 * @param app The main [SopraApplication] that shows and hides this scene.
 * @param rootService The [RootService] that holds the current game.
 */
class NextPlayerScene(
    private val app: SopraApplication,
    private val rootService: RootService
) : MenuScene(1920, 1080, background = ColorVisual(Color(0, 0, 0)), blurRadius = BLUR) {

    /** The wooden banner with the golden frame in the middle of the screen. */
    private val banner = Label(
        posX = BANNER_X, posY = BANNER_Y, width = BANNER_WIDTH, height = BANNER_HEIGHT,
        visual = ImageVisual("background/turn_banner.png")
    )

    /** The figure in the color of the player who is at turn now. */
    private val figure = Label(
        posX = BANNER_X + 30, posY = BANNER_Y + 15, width = FIGURE_SIZE, height = FIGURE_SIZE, visual = Visual.EMPTY
    )

    /** Shows which player is at turn now. */
    private val nextPlayerLabel = Label(
        posX = BANNER_X + 110,
        posY = BANNER_Y,
        width = BANNER_WIDTH - 140,
        height = BANNER_HEIGHT,
        text = "Der nächste Spieler ist am Zug",
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 44, color = GuiConstants.GOLD, family = FONT)
    )

    /** Wooden button that closes this scene, so the next player can play. */
    private val continueButton = Button(
        posX = 810,
        posY = BANNER_Y + BANNER_HEIGHT + 50,
        width = 300,
        height = 80,
        text = "Weiter",
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 34, color = GuiConstants.GOLD, family = FONT),
        visual = ImageVisual(GuiConstants.BUTTON_FILE)
    ).apply {
        onMouseClicked = {
            app.hideMenuScene(0)
        }
    }

    /**
     * Adds the banner, the figure, the text and the button to the scene.
     * The dark layer hides the cards of the last player, only the shape of the board stays visible.
     * The golden letters use the font Cinzel, like the title of the game.
     */
    init {
        BoardGameApplication.loadFont("fonts/Cinzel-Bold.ttf", FONT, Font.FontWeight.BOLD)
        backgroundOpacity = DARKNESS
        addComponents(banner, figure, nextPlayerLabel, continueButton)
    }

    /**
     * Updates the text and the figure, so they show the name and the figure of the player who is at turn now.
     */
    fun updateNextPlayerLabel() {
        val game = rootService.currentGame
        if (game == null) {
            nextPlayerLabel.text = "Der nächste Spieler ist am Zug"
            figure.visual = Visual.EMPTY
        } else {
            val player = game.currentState.currentPlayer
            nextPlayerLabel.text = "${player.displayName()} ist am Zug"
            figure.visual = FigureImageLoader().imageFor(player.color)
        }
    }

    /** Places, sizes and the look of the scene. */
    private companion object {
        const val BANNER_X = 580
        const val BANNER_Y = 400
        const val BANNER_WIDTH = 760
        const val BANNER_HEIGHT = 110
        const val FIGURE_SIZE = 80
        const val BLUR = 14.0
        const val DARKNESS = 0.88
        const val FONT = "Cinzel"
    }
}
