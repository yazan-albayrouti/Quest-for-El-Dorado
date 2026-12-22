package gui.components

import entity.Blockade
import entity.Card
import entity.FigureId
import entity.HexPosition
import gui.GuiConstants.GOLD
import service.RootService
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Color

/**
 * Lets the player choose where the native goes. While this is active, the fields and blockades that can be chosen
 * stay bright and the rest of the board is dark. A click on a bright field or blockade plays the card.
 *
 * @param rootService Provides the targets and the service that plays the card.
 * @param boardController Shows which fields can be chosen.
 * @param blockadeController Shows which blockades can be chosen.
 * @param figureController Knows the selected figure.
 * @param messageLabel The label of the scene for hints and errors.
 */
class NativeMoveController(
    private val rootService: RootService,
    private val boardController: BoardController,
    private val blockadeController: BlockadeController,
    private val figureController: FigureController,
    private val messageLabel: Label
) {

    /** The native that is being played, or null while the board works as usual. */
    var activeCard: Card? = null
        private set

    /** The normal color of the messages, it comes back after the hint. */
    private val errorColor: Color = messageLabel.font.color

    init {
        blockadeController.onBlockadeClicked = ::chooseBlockade
    }

    /**
     * Starts to choose a target. If no target is in reach, the player is told so and nothing starts.
     *
     * @param card The native in the hand.
     */
    fun start(card: Card) {
        if (rootService.actionCardService.nativeTargets().isEmpty()) {
            showMessage("Gerade ist kein Nachbarfeld frei.", errorColor)
            return
        }
        activeCard = card
        refresh()
    }

    /** Shows the board as usual again. The card stays in the hand if no target was chosen. */
    fun stop() {
        if (activeCard == null) return
        activeCard = null
        boardController.dimExcept(null)
        blockadeController.dimExcept(null)
        showMessage("", errorColor)
    }

    /** Shows the targets of the selected figure, or of all figures of the player if none is selected. */
    fun refresh() {
        if (activeCard == null) return
        val targets = rootService.actionCardService.nativeTargets(figureController.selectedFigure)
        boardController.dimExcept(targets + ownFigures().values)
        blockadeController.dimExcept(reachableBlockades().keys)
        showMessage(
            if (targets.isEmpty()) "Diese Figur kann nirgendwohin. Wähle die andere Figur."
            else "Klicke auf ein helles Feld oder eine helle Barrikade.",
            GOLD
        )
    }

    /**
     * Plays the native onto the clicked field, if the player is choosing a target now.
     *
     * @param target The clicked field.
     *
     * @return True if the click belongs to the native, so nothing else may happen with it.
     */
    fun chooseField(target: HexPosition): Boolean {
        val card = activeCard ?: return false
        val figures = ownFigures().keys.filter { target in rootService.actionCardService.nativeTargets(it) }
        when (figures.size) {
            0 -> showMessage("Dieses Feld kannst du nicht erreichen.", errorColor)
            1 -> play(card, figures.single(), target)
            else -> showMessage("Wähle zuerst die Figur aus, die ziehen soll.", errorColor)
        }
        return true
    }

    /**
     * Clears the clicked blockade with the native, if the player is choosing a target now.
     *
     * @param blockade The clicked blockade.
     *
     * @return True if the click belongs to the native.
     */
    private fun chooseBlockade(blockade: Blockade): Boolean {
        val card = activeCard ?: return false
        val way = reachableBlockades()[blockade]
        if (way == null) {
            showMessage("Deine Figur muss direkt vor der Barrikade stehen.", errorColor)
        } else {
            play(card, way.first, way.second)
        }
        return true
    }

    /** Plays the card, or shows why it is not possible. The hand is shown again after it, and that ends the choice. */
    private fun play(card: Card, figure: FigureId, target: HexPosition) {
        try {
            rootService.actionCardService.playNative(card, figure, target)
        } catch (e: IllegalStateException) {
            showMessage(e.message ?: FALLBACK_ERROR, errorColor)
        } catch (e: IllegalArgumentException) {
            showMessage(e.message ?: FALLBACK_ERROR, errorColor)
        }
    }

    /** The fields of the selected figure, or of all figures of the current player if none is selected. */
    private fun ownFigures(): Map<FigureId, HexPosition> {
        val state = rootService.currentGame?.currentState ?: return emptyMap()
        val selected = figureController.selectedFigure
        return state.figurePositions
            .filterKeys { it.color == state.currentPlayer.color && (selected == null || it == selected) }
    }

    /** Every blockade next to one of the figures, with that figure and a field behind the blockade. */
    private fun reachableBlockades(): Map<Blockade, Pair<FigureId, HexPosition>> {
        val ways = mutableMapOf<Blockade, Pair<FigureId, HexPosition>>()
        for ((figure, source) in ownFigures()) {
            for (target in rootService.actionCardService.nativeTargets(figure)) {
                val blockade = rootService.gameService.blockadeBetween(source, target) ?: continue
                ways.getOrPut(blockade) { Pair(figure, target) }
            }
        }
        return ways
    }

    /** Writes a message in the given color. */
    private fun showMessage(text: String, color: Color) {
        messageLabel.font = messageLabel.font.copy(color = color)
        messageLabel.text = text
    }

    private companion object {
        const val FALLBACK_ERROR = "Der Ureinwohner kann dort nicht hin."
    }
}
