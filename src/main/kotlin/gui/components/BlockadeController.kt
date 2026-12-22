package gui.components

import entity.Blockade
import entity.PlayerColor
import gui.FigureImageLoader
import gui.GuiConstants.GOLD
import gui.GuiConstants.HIDDEN_X
import gui.toPositiveAngle
import service.RootService
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.BoardGameScene
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual

/**
 * Shows the blockades on the track and the number of blockades every player has collected,
 * and handles a click on a blockade.
 *
 * @param rootService Provides access to the current game and its actions.
 * @param scene The scene that the blockades and the counters are added to.
 * @param boardController Tells where the blockades lie and how far their boards have moved.
 * @param figureController Tells which figure is selected, because it has to clear the blockade.
 * @param handController Tells which hand cards the player selected to clear the blockade.
 * @param errorLabel Shows the hint when a blockade cannot be cleared.
 */
class BlockadeController(
    private val rootService: RootService,
    private val scene: BoardGameScene,
    private val boardController: BoardController,
    private val figureController: FigureController,
    private val handController: HandController,
    private val errorLabel: Label,
) {

    /** Loads the pictures of the figures that stand next to the counters. */
    private val figureImageLoader = FigureImageLoader()

    /** The view of every blockade of the current game. The view of a cleared blockade is empty and off the screen. */
    private val blockadeViews = mutableMapOf<Blockade, Label>()

    /** Gets a click on a blockade first and returns true if nothing else may happen with it. */
    var onBlockadeClicked: (Blockade) -> Boolean = { false }

    /** The label of every player that shows how many blockades the player has collected. */
    private val blockadeCountLabels = mutableMapOf<PlayerColor, Label>()

    /** The heading and the small figures next to the [blockadeCountLabels]. */
    private val blockadeCountPictures = mutableListOf<Label>()

    /**
     * Shows the blockades of the current game on the connections between the boards.
     * The picture of a blockade is upright, so it is turned to lie along its connection.
     * A click on a blockade tries to clear it with the selected figure and hand cards.
     */
    fun showBlockades() {
        scene.removeComponents(blockadeViews.values)
        blockadeViews.clear()
        val blockades = rootService.currentGame?.currentState?.blockades ?: return

        for (blockade in blockades) {
            // the first place lies behind board 1, because the start board 0 has no blockade
            val place = boardController.blockadePlaces.getOrNull(blockade.boardBefore - 1) ?: continue
            // the picture is upright: its height follows the connection and its width fills the gap
            val view = Label(
                width = place.width,
                height = place.length,
                visual = ImageVisual(
                    BLOCKADES_FILE,
                    BLOCKADE_IMAGE_WIDTH,
                    BLOCKADE_IMAGE_HEIGHT,
                    (blockade.number - 1) * BLOCKADE_IMAGE_WIDTH,
                    if (place.mirrored) BLOCKADE_IMAGE_HEIGHT else 0
                )
            ).apply {
                // BGW draws negative angles wrong, so the same turn is given as a positive angle, 270 instead of -90
                rotation = place.angle.toPositiveAngle()
                onMouseClicked = { event ->
                    if (event.button == MouseButtonType.LEFT_BUTTON) clearClickedBlockade(blockade)
                }
            }
            positionBlockade(view, blockade)
            blockadeViews[blockade] = view
            scene.addComponents(view)
        }
    }

    /** Puts every blockade into the gap between its two boards, where these boards lie now. */
    fun positionAll() {
        val blockades = rootService.currentGame?.currentState?.blockades ?: return
        for (blockade in blockades) {
            blockadeViews[blockade]?.let { positionBlockade(it, blockade) }
        }
    }

    /**
     * Darkens the blockades except some, so the player sees what can be chosen.
     *
     * @param bright The blockades that stay bright, or null to show all of them as usual.
     */
    fun dimExcept(bright: Set<Blockade>?) {
        blockadeViews.forEach { (blockade, view) ->
            view.opacity = if (bright == null || blockade in bright) 1.0 else DIMMED_OPACITY
        }
    }

    /**
     * Takes a cleared blockade off the board.
     * Removing a component makes BGW show wrong pictures on the other blockades for a moment,
     * so the view becomes empty and leaves the screen; the next game removes it.
     *
     * @param blockade The blockade that was cleared.
     */
    fun hide(blockade: Blockade) {
        blockadeViews[blockade]?.apply {
            visual = Visual.EMPTY
            posX = HIDDEN_X
        }
    }

    /**
     * Shows a small figure for every player and next to it the number of blockades the player has collected.
     */
    fun showCounts() {
        scene.removeComponents(blockadeCountPictures + blockadeCountLabels.values)
        blockadeCountPictures.clear()
        blockadeCountLabels.clear()
        val players = rootService.currentGame?.currentState?.players ?: return

        blockadeCountPictures.add(
            Label(
                posX = BLOCKADE_COUNT_X,
                posY = BLOCKADE_COUNT_Y,
                width = 250,
                height = 28,
                text = "Barrikaden",
                font = Font(fontWeight = Font.FontWeight.BOLD, size = 20, color = GOLD),
                alignment = Alignment.CENTER_LEFT
            )
        )
        for ((index, player) in players.withIndex()) {
            val x = BLOCKADE_COUNT_X + index * BLOCKADE_COUNT_SPACING
            blockadeCountPictures.add(
                Label(
                    posX = x,
                    posY = BLOCKADE_COUNT_Y + COUNT_ROW_OFFSET,
                    width = COUNT_ICON_SIZE,
                    height = COUNT_ICON_SIZE,
                    visual = figureImageLoader.imageFor(player.color)
                )
            )
            blockadeCountLabels[player.color] = Label(
                posX = x + COUNT_ICON_SIZE,
                posY = BLOCKADE_COUNT_Y + COUNT_ROW_OFFSET,
                width = COUNT_ICON_SIZE,
                height = COUNT_ICON_SIZE,
                font = Font(fontWeight = Font.FontWeight.BOLD, size = 20, color = GOLD),
                alignment = Alignment.CENTER_LEFT
            )
        }
        scene.addComponents(blockadeCountPictures + blockadeCountLabels.values)
        updateCounts()
    }

    /** Updates the number of collected blockades of every player. */
    fun updateCounts() {
        val players = rootService.currentGame?.currentState?.players ?: return
        for (player in players) {
            blockadeCountLabels[player.color]?.text = "${player.collectedBlockades.size}"
        }
    }

    /**
     * Puts the view of a blockade into the gap between its two boards, where these boards lie now.
     *
     * @param view The view of the blockade.
     * @param blockade The blockade on the board.
     */
    private fun positionBlockade(view: Label, blockade: Blockade) {
        val place = boardController.blockadePlaces[blockade.boardBefore - 1]
        val (shiftX, shiftY) = boardController.boardShift(blockade.boardBefore)
        view.reposition(place.centerX + shiftX - view.width / 2.0, place.centerY + shiftY - view.height / 2.0)
    }

    /**
     * Tries to clear [blockade] with the selected figure and the selected hand cards.
     * If that is not possible, a hint is shown and the selections stay active.
     *
     * @param blockade The clicked blockade.
     */
    private fun clearClickedBlockade(blockade: Blockade) {
        if (onBlockadeClicked(blockade)) return
        val figure = figureController.selectedFigure
        if (figure == null) {
            errorLabel.text = "Wähle zuerst eine Figur aus."
            return
        }
        val gameService = rootService.gameService
        val source = checkNotNull(rootService.currentGame).currentState.figurePositions[figure]
        // any field behind the blockade tells the service which blockade is meant
        val target = boardController.fieldCodes.keys.firstOrNull {
            source != null && gameService.blockadeBetween(source, it) == blockade
        }
        if (target == null) {
            errorLabel.text = "Deine Figur muss direkt vor der Barrikade stehen."
            return
        }
        try {
            gameService.clearBlockade(handController.selectedHandCards, figure, target)
            errorLabel.text = ""
        } catch (_: IllegalArgumentException) {
            errorLabel.text = blockadeCondition(blockade)
        }
    }

    /**
     * Tells the player which cards clear a blockade.
     *
     * @param blockade The blockade that should be cleared.
     *
     * @return The condition of the blockade in German.
     */
    private fun blockadeCondition(blockade: Blockade): String {
        val strength = blockade.fieldCode.drop(1)
        return when (blockade.fieldCode.first()) {
            'J' -> "Barrikade: eine Karte mit Machete $strength nötig."
            'W' -> "Barrikade: eine Karte mit Paddel $strength nötig."
            'V' -> "Barrikade: eine Karte mit Münze $strength nötig."
            else -> "Barrikade: genau $strength beliebige Handkarte(n) nötig."
        }
    }

    private companion object {
        /** The opacity of a blockade that can not be chosen now. */
        const val DIMMED_OPACITY = 0.3

        const val BLOCKADES_FILE = "blockades.png"

        /**
         * Size of one blockade in blockades.png. The first row holds the 6 blockades,
         * the second row the mirrored versions for sides whose zigzag starts to the other side.
         */
        const val BLOCKADE_IMAGE_WIDTH = 131
        const val BLOCKADE_IMAGE_HEIGHT = 485

        /** Top left corner of the collected blockades above the shop button, and how far the players are apart. */
        const val BLOCKADE_COUNT_X = 34
        const val BLOCKADE_COUNT_Y = 880
        const val BLOCKADE_COUNT_SPACING = 62

        /** The row of figures and numbers lies a little below the heading; both are 30 pixels big. */
        const val COUNT_ROW_OFFSET = 30
        const val COUNT_ICON_SIZE = 30
    }
}
