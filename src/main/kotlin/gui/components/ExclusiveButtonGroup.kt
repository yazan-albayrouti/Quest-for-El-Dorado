package gui.components

import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual

/**
 * Custom component for a set of buttons where exactly one of them needs to be selected at all times.
 * Taken from Collapsi.
 *
 * @param posX The x position of the component.
 * @param posY The y position of the component.
 * @param width The width of the component.
 * @param height The height of the component.
 * @param buttonSize The width/height of the buttons. Buttons are always square.
 * @param spacing The spacing between the individual buttons.
 * @param buttonCount The amount of buttons for this Group.
 * @param initialSelectedIndex The index of the initially selected button.
 */
class ExclusiveButtonGroup(
    posX: Number,
    posY: Number,
    width: Number,
    height: Number,
    buttonSize: Number,
    spacing: Number,
    buttonCount: Int,
    initialSelectedIndex: Int
) :
    Pane<Label>(
        posX = posX,
        posY = posY,
        width = width,
        height = height,
    ) {

    val MENU_BUTTON = ImageVisual("menu_button.png")
    val MENU_BUTTON_HIGHLIGHT = ImageVisual("menu_button_highlight.png")
    val TEXT_COLOR = Color(228, 173, 63)
    val TEXT_COLOR_HIGHLIGHT = Color(243, 201, 111)

    /**
     * The buttons that are in this group.
     */
    val buttons = List(buttonCount) { buttonIndex ->
        Label(
            posX = -buttonSize.toDouble() / 2
                    + this.width / 2
                    + (buttonIndex - (buttonCount.toDouble() - 1) / 2) * (buttonSize.toDouble() + spacing.toDouble()),
            posY = 0,
            width = buttonSize,
            height = buttonSize,
            visual = MENU_BUTTON,
            text = "${buttonIndex+2}",
            font = Font(size=buttonSize.toDouble() / 2, color = TEXT_COLOR),
        ).apply {
            // Only call selectButton if a new button was selected.
            onMouseClicked = {
                if (selectedIndex != buttonIndex) {
                    selectButton(buttonIndex)
                }
            }
        }
    }

    /**
     * The index of the button that is currently selected.
     */
    var selectedIndex = initialSelectedIndex
        private set


    /**
     * A custom function that is called whenever the selection changes.
     *
     * This function is not triggered if the same button is pressed twice.
     *
     * The given value is the index of the newly selected button.
     */
    var onSelectionChanged: ((Int) -> Unit)? = null

    init {

        addAll(buttons)

        selectButton(selectedIndex)
    }

    /**
     * Selects the given button.
     *
     * Updates the images and calls [onSelectionChanged].
     *
     * @param index The index of the button to select.
     */
    fun selectButton(index: Int) {
        require(index in buttons.indices) { "Index for selected button out of range." }

        selectedIndex = index

        updateButtons()

        onSelectionChanged?.invoke(selectedIndex)
    }

    /**
     * Updates the images for the buttons.
     */
    fun updateButtons() {
        for ((i, button) in buttons.withIndex()) {
            if (i == selectedIndex) {
                button.visual = MENU_BUTTON_HIGHLIGHT
                button.font = Font(size=75, color = TEXT_COLOR_HIGHLIGHT)
            } else {
                button.visual = MENU_BUTTON
                button.font = Font(size=62.5, color = TEXT_COLOR)
            }
        }
    }
}
