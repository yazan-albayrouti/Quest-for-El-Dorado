package gui.components

import entity.Card
import gui.GuiConstants.BUTTON_FILE
import gui.GuiConstants.GOLD
import gui.GuiConstants.TABLEAU_CENTER_X
import gui.GuiConstants.TABLEAU_Y
import service.RootService
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual

/**
 * Shows the button that plays the selected purple card. It lies right above the tableau
 * and is only visible while exactly one card with an action is selected.
 *
 * @param rootService Provides the service that plays the card.
 * @param handController Knows the selected hand cards.
 * @param errorLabel The label of the scene that shows errors.
 * @param nativeMoveController Lets the player choose a field for the native.
 * @param onChooseFreeCard Opens the window for a card that needs a card from the shop.
 */
class ActionCardController(
    private val rootService: RootService,
    private val handController: HandController,
    private val errorLabel: Label,
    private val nativeMoveController: NativeMoveController,
    private val onChooseFreeCard: (Card) -> Unit
) {

    /** Plays the selected action card. */
    val playButton = Button(
        posX = TABLEAU_CENTER_X - BUTTON_WIDTH / 2,
        posY = TABLEAU_Y - BUTTON_HEIGHT - BUTTON_GAP,
        width = BUTTON_WIDTH,
        height = BUTTON_HEIGHT,
        text = PLAY_TEXT,
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 24, color = GOLD),
        visual = ImageVisual(BUTTON_FILE)
    ).apply {
        isVisible = false
        onMouseClicked = { playSelectedCard() }
    }

    init {
        handController.onSelectionChanged = ::refresh
    }

    /** Shows the button if the selected hand card has an action. */
    private fun refresh() {
        val card = handController.selectedHandCards.singleOrNull()
        playButton.isVisible =
            handController.isVisible && card != null && rootService.actionCardService.hasAction(card)
        // another choice, the next player or the shop end the choice of a field
        if (!playButton.isVisible || card !== nativeMoveController.activeCard) nativeMoveController.stop()
        updateText()
    }

    /** While a field is chosen for the native, the button cancels it. */
    private fun updateText() {
        playButton.text = if (nativeMoveController.activeCard == null) PLAY_TEXT else CANCEL_TEXT
    }

    /** Plays the selected card, or shows why it is not possible. */
    private fun playSelectedCard() {
        val card = handController.selectedHandCards.singleOrNull() ?: return
        if (nativeMoveController.activeCard != null) {
            nativeMoveController.stop()
            return updateText()
        }
        errorLabel.text = ""
        if (rootService.actionCardService.needsShopCard(card)) return onChooseFreeCard(card)
        if (rootService.actionCardService.needsTarget(card)) {
            nativeMoveController.start(card)
            return updateText()
        }
        try {
            rootService.actionCardService.playCard(card)
        } catch (e: IllegalStateException) {
            errorLabel.text = e.message ?: FALLBACK_ERROR
        } catch (e: IllegalArgumentException) {
            errorLabel.text = e.message ?: FALLBACK_ERROR
        }
    }

    private companion object {
        const val PLAY_TEXT = "Karte spielen"
        const val CANCEL_TEXT = "Abbrechen"
        const val BUTTON_WIDTH = 240
        const val BUTTON_HEIGHT = 56
        const val BUTTON_GAP = 8
        const val FALLBACK_ERROR = "Die Karte kann nicht gespielt werden."
    }
}
