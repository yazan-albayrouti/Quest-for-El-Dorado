package gui.components

import entity.FigureId
import entity.HexPosition
import gui.FigureImageLoader
import service.RootService
import tools.aqua.bgw.components.gamecomponentviews.TokenView
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.BoardGameScene
import tools.aqua.bgw.event.MouseButtonType

/**
 * Shows the figures of all players on the track and handles everything the player does with them:
 * selecting a figure and moving it to a field.
 * A figure that has arrived stands on the golden city El Dorado, next to the others that have arrived.
 *
 * @param rootService Provides access to the current game and its actions.
 * @param scene The scene that the figures are added to.
 * @param boardController Tells where a field lies on the screen.
 * @param handController Tells which hand cards the player selected to pay for a move.
 * @param errorLabel Shows the message when a move is rejected.
 * @param onFigureClicked A callback after clicking an active player's token changes the selection.
 */
class FigureController(
    private val rootService: RootService,
    private val scene: BoardGameScene,
    private val boardController: BoardController,
    private val handController: HandController,
    private val errorLabel: Label,
    private val onFigureClicked: () -> Unit = {},
) {

    /** Loads the pictures of the figures. */
    private val figureImageLoader = FigureImageLoader()

    /** The existing token view for each figure in the current game that is still on the track. */
    private val figureViews = mutableMapOf<FigureId, TokenView>()

    /** The tokens of the figures that have arrived in El Dorado, in the order of their arrival. */
    private val arrivedViews = mutableListOf<TokenView>()

    /** The identity of the selected figure, or null when no figure is selected. */
    var selectedFigure: FigureId? = null
        private set

    /**
     * Gives each figure on the board its own token and click handler, including figures of the same color.
     */
    fun showFigures() {
        val state = checkNotNull(rootService.currentGame).currentState

        for ((id, position) in state.figurePositions) {
            val figure = TokenView(
                width = FIGURE_SIZE,
                height = FIGURE_SIZE,
                visual = figureImageLoader.imageFor(id.color)
            )
            figure.zIndex = 1
            figure.onMouseClicked = { event ->
                if (event.button == MouseButtonType.LEFT_BUTTON) selectFigure(id)
            }
            positionFigure(figure, position)
            figureViews[id] = figure
            scene.addComponents(figure)
        }
    }

    /** Removes all figures and the selection, for example before a new game starts. */
    fun reset() {
        clearSelection()
        scene.removeComponents(figureViews.values)
        scene.removeComponents(arrivedViews)
        figureViews.clear()
        arrivedViews.clear()
    }

    /** Puts every figure on the field it stands on now, for example after its board has moved. */
    fun positionAll() {
        val figurePositions = rootService.currentGame?.currentState?.figurePositions ?: return
        for ((figure, position) in figurePositions) {
            figureViews[figure]?.let { positionFigure(it, position) }
        }
    }

    /**
     * Shows or hides all figures. They lie on top of the shop, so they are hidden while it is open.
     *
     * @param visible True when the figures are shown.
     */
    fun setVisible(visible: Boolean) {
        (figureViews.values + arrivedViews).forEach { it.isVisible = visible }
    }

    /** Clears the selected figure and restores the token's display size. */
    fun clearSelection() {
        figureViews[selectedFigure]?.apply {
            scaleX = 1.0
            scaleY = 1.0
        }
        selectedFigure = null
    }

    /**
     * Clears the selection and moves the token of the figure to its new field, or to El Dorado when it has arrived.
     *
     * @param figure The identity of the figure whose position changed.
     */
    fun onFigureMoved(figure: FigureId) {
        val state = checkNotNull(rootService.currentGame).currentState
        clearSelection()
        val token = figureViews.getValue(figure)
        val position = state.figurePositions[figure]
        if (position == null) {
            figureViews.remove(figure)
            placeInElDorado(token)
        } else {
            positionFigure(token, position)
        }
    }

    /**
     * Submits the selected figure, destination and hand cards to the service.
     * Rejected moves display the service message and retain the selection.
     * A blockade on the way has to be cleared first with a click on the blockade.
     *
     * @param target The clicked field.
     */
    fun moveSelectedFigure(target: HexPosition) {
        val figure = selectedFigure ?: return
        val source = checkNotNull(rootService.currentGame).currentState.figurePositions[figure]
        if (source != null && rootService.gameService.blockadeBetween(source, target) != null) {
            errorLabel.text = "Klicke zuerst auf die Barrikade, um sie zu räumen."
            return
        }
        try {
            rootService.gameService.moveFigureWithCards(figure, target, handController.selectedHandCards)
            errorLabel.text = ""
        } catch (e: IllegalStateException) {
            errorLabel.text = e.message ?: "Der Zug ist nicht möglich."
        } catch (e: IllegalArgumentException) {
            errorLabel.text = e.message ?: "Der Zug ist nicht möglich."
        }
    }

    /**
     * Toggles selection of the clicked figure if the active player controls it.
     *
     * @param figure The identity of the clicked figure.
     */
    private fun selectFigure(figure: FigureId) {
        if (rootService.currentGame?.currentState?.currentPlayer?.color != figure.color) return

        val wasSelected = selectedFigure == figure
        clearSelection()
        if (!wasSelected) {
            selectedFigure = figure
            figureViews.getValue(figure).apply {
                scaleX = SELECTED_FIGURE_SCALE
                scaleY = SELECTED_FIGURE_SCALE
            }
        }
        onFigureClicked()
    }

    /**
     * Centers an existing [figure] on the board field at [position].
     *
     * @param figure The token to reposition.
     * @param position The field in the rendered offset grid.
     */
    private fun positionFigure(figure: TokenView, position: HexPosition) {
        val (centerX, centerY) = boardController.fieldCenter(position)
        figure.reposition(centerX - figure.width / 2.0, centerY - figure.height / 2.0)
    }

    /**
     * Puts a figure that has arrived on the golden city El Dorado, on the next free place.
     * The places lie two above and two below the castle, so up to four figures stand there without overlapping.
     * The figure can not be clicked any more, because it can not move again.
     *
     * @param token The token of the arrived figure.
     */
    private fun placeInElDorado(token: TokenView) {
        val place = arrivedViews.size.coerceAtMost(EL_DORADO_PLACES.lastIndex)
        val (centerX, centerY) = boardController.elDoradoCenter
        val (offsetX, offsetY) = EL_DORADO_PLACES[place]
        token.onMouseClicked = null
        token.width = ARRIVED_SIZE
        token.height = ARRIVED_SIZE
        token.reposition(centerX + offsetX, centerY + offsetY)
        arrivedViews += token
    }

    private companion object {
        /** The width and height of the token of a figure. */
        const val FIGURE_SIZE = 40

        /** Where the four places lie, measured from the middle of El Dorado to the top left corner of a figure. */
        val EL_DORADO_PLACES = listOf(Pair(-29.0, -62.0), Pair(3.0, -62.0), Pair(-29.0, 31.0), Pair(3.0, 31.0))

        /** The width and height of an arrived figure, a bit smaller so four of them fit on El Dorado. */
        const val ARRIVED_SIZE = 32.0

        /** How much bigger the selected figure is shown. */
        const val SELECTED_FIGURE_SCALE = 1.1
    }
}
