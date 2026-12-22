package gui

import entity.PlayerColor
import tools.aqua.bgw.visual.ImageVisual

/**
 * Loads the pictures of the player figures from the sprite sheet player_figures.png.
 * It works like [CardImageLoader] for the cards.
 */
class FigureImageLoader {

    /**
     * Creates the image visual for a player figure in the specified color.
     * The corresponding image is selected from the player_figures.png sprite sheet.
     *
     * @param color The color of the player figure.
     *
     * @return The image visual of the selected player figure.
     */
    fun imageFor(color: PlayerColor): ImageVisual {
        val column = when (color) {
            PlayerColor.RED -> 0
            PlayerColor.BLUE -> 1
            PlayerColor.YELLOW -> 2
            PlayerColor.WHITE -> 3
        }

        return ImageVisual(
            FIGURES_FILE,
            FIGURE_WIDTH,
            FIGURE_HEIGHT,
            column * FIGURE_WIDTH,
            0
        )
    }

    private companion object {
        const val FIGURES_FILE = "player_figures.png"
        const val FIGURE_WIDTH = 160
        const val FIGURE_HEIGHT = 160
    }
}
