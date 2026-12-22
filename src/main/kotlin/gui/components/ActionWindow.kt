package gui.components

import gui.GuiConstants.BUTTON_FILE
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.style.BorderRadius
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual

/**
 * Purple window with a golden frame in which the player decides something for an action card.
 * It covers the whole scene, so nothing else can be clicked while it is open.
 *
 * @param width The width of the window.
 * @param height The height of the window.
 */
internal abstract class ActionWindow(width: Int, height: Int) {

    /** Dark layer over the scene that catches all clicks next to the window. */
    private val overlay = Pane<ComponentView>(width = SCENE_WIDTH, height = SCENE_HEIGHT).apply {
        zIndex = OVERLAY_Z
        isVisible = false
        add(plate(0, 0, SCENE_WIDTH, SCENE_HEIGHT, ColorVisual(Color(0, 0, 0)).apply { transparency = 0.68 })
            .apply { onMouseClicked = { } })
    }

    /** The window, the subclasses add their texts, cards and buttons to it. */
    protected val window = Pane<ComponentView>(
        posX = (SCENE_WIDTH - width) / 2, posY = (SCENE_HEIGHT - height) / 2, width = width, height = height
    )

    /** The name of the action card at the top. */
    protected val title = text(0, 30, width, 56, 42, GOLD, bold = true)

    /** The layer that is added to the scene above everything else. */
    val component: ComponentView get() = overlay

    /** True while the window is open. */
    var isVisible: Boolean
        get() = overlay.isVisible
        protected set(value) {
            overlay.isVisible = value
        }

    init {
        window.add(plate(0, 0, width, height, rounded(GOLD, RADIUS)))
        window.add(plate(4, 4, width - 8, height - 8, rounded(DARK_BROWN, RADIUS - 4)))
        window.add(plate(7, 7, width - 14, height - 14, rounded(LIGHT_GOLD, RADIUS - 7)))
        window.add(plate(9, 9, width - 18, height - 18, rounded(DARK_PURPLE, RADIUS - 9)))
        window.add(plate((width - LINE_WIDTH) / 2, 91, LINE_WIDTH, 2, ColorVisual(GOLD)))
        window.add(title)
        overlay.add(window)
    }

    /** Makes a button pale and not clickable, or normal again. */
    protected fun Button.setEnabled(enabled: Boolean) {
        isDisabled = !enabled
        opacity = if (enabled) 1.0 else DISABLED_OPACITY
    }

    /** The sizes, colors and small helpers that all windows share. */
    companion object {
        const val SCENE_WIDTH = 1920
        const val SCENE_HEIGHT = 1080
        const val BUTTON_WIDTH = 300
        const val BUTTON_HEIGHT = 66
        const val BUTTON_GAP = 40

        /** Above the figures and the overview of the deck. */
        private const val OVERLAY_Z = 20
        private const val RADIUS = 26
        private const val LINE_WIDTH = 420
        private const val DISABLED_OPACITY = 0.45

        val GOLD = Color(212, 175, 90)
        val LIGHT_GOLD = Color(240, 215, 150)
        val LILAC = Color(210, 180, 235)
        val WHITE = Color(255, 255, 255)
        private val DARK_BROWN = Color(60, 35, 20)
        private val DARK_PURPLE = Color(45, 22, 62)

        /** A label without text that only shows [visual]. */
        fun plate(x: Int, y: Int, width: Int, height: Int, visual: Visual) =
            Label(posX = x, posY = y, width = width, height = height, visual = visual)

        /** A centered label for a text of the window. */
        @Suppress("LongParameterList")
        fun text(x: Int, y: Int, width: Int, height: Int, size: Int, color: Color, bold: Boolean = false) = Label(
            posX = x, posY = y, width = width, height = height, alignment = Alignment.CENTER,
            font = Font(
                size = size, color = color, family = "Georgia",
                fontWeight = if (bold) Font.FontWeight.BOLD else Font.FontWeight.NORMAL
            )
        )

        /** A color with rounded corners. */
        fun rounded(color: Color, radius: Int, transparency: Double = 1.0) = ColorVisual(color).apply {
            style.borderRadius = BorderRadius(radius)
            this.transparency = transparency
        }

        /** One of the buttons at the bottom of a window. */
        fun button(text: String, x: Int, y: Int, onClick: () -> Unit) = Button(
            posX = x, posY = y, width = BUTTON_WIDTH, height = BUTTON_HEIGHT, text = text,
            font = Font(size = 26, color = LIGHT_GOLD, fontWeight = Font.FontWeight.BOLD),
            visual = ImageVisual(BUTTON_FILE)
        ).apply { onMouseClicked = { onClick() } }
    }
}
