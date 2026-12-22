package gui.components

import entity.Card
import gui.CardImageLoader
import gui.GuiConstants.GOLD
import gui.GuiConstants.STACK_BUTTON_CENTER_OFFSET
import gui.GuiConstants.STACK_BUTTON_WIDTH
import gui.GuiConstants.TABLEAU_CENTER_X
import gui.GuiConstants.TABLEAU_Y
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual
import java.awt.font.FontRenderContext
import java.awt.Font as AwtFont

/**
 * Renders the active player's tableau and its clickable draw and discard stacks.
 * The hand fan is managed separately because it handles card selection for play.
 *
 * @param rootService Provides the current player and their card collections.
 * @param onBrowse Opens the complete deck overview from either stack.
 */
internal class ExpeditionTableauController(
    private val rootService: RootService,
    private val onBrowse: () -> Unit,
) {
    /** Loads the same faces used for the hand and market. */
    private val images = CardImageLoader()

    /** Backdrop without and with the slot for the active card, both cropped the same way. */
    private val plainTableauVisual = ImageVisual(TABLEAU_FILE, ART_WIDTH, ART_CROP_HEIGHT, 0, ART_CROP_TOP)
    private val cardTableauVisual = ImageVisual(TABLEAU_ACTIVE_CARD_FILE, ART_WIDTH, ART_CROP_HEIGHT, 0, ART_CROP_TOP)

    /** The artwork uses its original aspect ratio after cropping the transparent bands. */
    private val tableau = Label(
        posX = TABLEAU_X, posY = TABLEAU_Y, width = TABLEAU_WIDTH,
        height = TABLEAU_WIDTH.toDouble() * ART_CROP_HEIGHT / ART_WIDTH,
        visual = plainTableauVisual
    )
    private val draw = CardArea(DeckSection.DRAW.title, DRAW_X, DRAW_WIDTH, DRAW_BUTTON_CROP)
    private val discard = CardArea(DeckSection.DISCARD.title, DISCARD_X, DISCARD_WIDTH, DISCARD_BUTTON_CROP)

    /** A single face-down pile represents the draw stack, regardless of its size. */
    private val drawBack = CardView(
        posX = DRAW_X + (DRAW_WIDTH - DRAW_BACK_WIDTH) / 2.0, posY = STACK_Y,
        width = DRAW_BACK_WIDTH, height = DRAW_BACK_HEIGHT,
        front = ImageVisual(DRAW_FILE)
    ).apply {
        showFront()
        openOnClick()
    }

    /** The card that was played last and the strength of it that is left, in the middle of the tableau. */
    private val activeCardImage = Label(
        posX = 0, posY = 0, width = ACTIVE_CARD_WIDTH, height = ACTIVE_CARD_HEIGHT, visual = Visual.EMPTY
    )
    private val remainingStrength = Label(
        posX = ACTIVE_CARD_WIDTH + ACTIVE_GAP, posY = 0, width = ACTIVE_TEXT_WIDTH, height = ACTIVE_CARD_HEIGHT,
        text = "Rest: 0", alignment = Alignment.CENTER_LEFT, font = ACTIVE_FONT
    )
    private val activeCard = Pane<Label>(
        posX = ACTIVE_X, posY = ACTIVE_Y, width = ACTIVE_WIDTH, height = ACTIVE_CARD_HEIGHT
    ).apply {
        add(activeCardImage)
        add(remainingStrength)
    }

    /** The tableau and its visible card areas, ordered from backdrop to foreground. */
    val components: List<ComponentView> = listOf(tableau, activeCard, draw.view, discard.view, drawBack)

    private var hasActiveCard = false

    /** Market visibility and draw count jointly determine whether to show the pile image. */
    private var visible = true
    private var hasDrawCards = false

    init {
        updateVisibility()
    }

    /** Rebuilds the counts and previews from the current player's live collections. */
    fun refresh() {
        val player = rootService.currentGame?.currentState?.currentPlayer
        val drawCount = player?.drawStack?.size ?: 0
        draw.showCount(drawCount)
        discard.showFaces(player?.discardStack.orEmpty())
        hasDrawCards = drawCount > 0
        refreshActiveCard()
    }

    /** Shows the card that was played last with its remaining strength, or hides it when nothing is left to use. */
    fun refreshActiveCard() {
        val state = rootService.currentGame?.currentState
        val card = state?.activeCard
        val remaining = state?.activeCard?.remainingStrength ?: 0
        hasActiveCard = card != null && remaining > 0
        tableau.visual = if (hasActiveCard) cardTableauVisual else plainTableauVisual
        if (card != null) {
            activeCardImage.visual = images.frontImageFor(card.card.type)
            remainingStrength.text = "Rest: ${state.activeCard?.remainingStrength}"
        }
        updateVisibility()
    }

    /**
     * Hides the tableau while the market displays its own hand and card views.
     *
     * @param visible Whether the tableau can be visible on the board.
     */
    fun setVisible(visible: Boolean) {
        this.visible = visible
        updateVisibility()
    }

    /** Applies visibility to the areas and shows the card back only for a nonempty stack. */
    private fun updateVisibility() {
        val show = visible && rootService.currentGame != null
        components.forEach { it.isVisible = show }
        drawBack.isVisible = show && hasDrawCards
        activeCard.isVisible = show && hasActiveCard
    }

    /** Gives each visible part of either stack the same browsing action. */
    private fun ComponentView.openOnClick() {
        onMouseClicked = { if (it.button == MouseButtonType.LEFT_BUTTON) onBrowse() }
    }

    /**
     * A clickable strip that shows the total and optional face-up card previews.
     *
     * @param title The name printed in the button.
     * @param x The board x coordinate.
     * @param width The space available for cards and their heading.
     * @param crop The bounds of the button in the sprite sheet.
     */
    private inner class CardArea(
        private val title: String,
        x: Int,
        private val width: Int,
        crop: ButtonCrop,
    ) {
        private val buttonX = (width - STACK_BUTTON_WIDTH) / 2.0
        private val buttonHeight = STACK_BUTTON_WIDTH.toDouble() * crop.height / BUTTON_ART_WIDTH
        private val height = BUTTON_Y + buttonHeight
        val view = Pane<Label>(posX = x, posY = STACK_Y, width = width, height = height)

        /** Transparent hit area that also lets players browse an empty collection. */
        private val surface = Label(width = width, height = height)
        private val buttonArt = Label(
            posX = buttonX, posY = BUTTON_Y, width = STACK_BUTTON_WIDTH, height = buttonHeight,
            visual = ImageVisual(BUTTON_ART, BUTTON_ART_WIDTH, crop.height, BUTTON_ART_X, crop.y)
        )
        private val heading = Label(
            posX = buttonX + STACK_BUTTON_WIDTH * BUTTON_TEXT_OFFSET, posY = BUTTON_Y,
            width = STACK_BUTTON_WIDTH * BUTTON_TEXT_WIDTH, height = buttonHeight,
            alignment = Alignment.CENTER,
            font = BUTTON_FONT
        )
        private val baseViews = listOf(surface, buttonArt, heading)

        init {
            baseViews.forEach {
                it.openOnClick()
                view.add(it)
            }
        }

        /**
         * Shows the name and total even when the collection is empty.
         * @param count The total number of cards in the collection.
         */
        fun showCount(count: Int) {
            val text = "$title ($count)"
            val size = (BUTTON_FONT_SIZE downTo 1).first {
                val font = BUTTON_MEASURING_FONT.deriveFont(it.toFloat())
                font.getStringBounds(text, FONT_CONTEXT).width <= heading.width
            }
            heading.font = BUTTON_FONT.copy(size = size)
            heading.text = text
        }

        /**
         * Shows one face per distinct card. Rows fit above the button with room for each badge.
         *
         * @param cards The cards in collection order.
         */
        fun showFaces(cards: List<Card>) {
            view.clear()
            baseViews.forEach { view.add(it) }
            showCount(cards.size)
            val groups = cards.cardGroups()
            if (groups.isEmpty()) return

            val (columns, cardWidth) = (1..groups.size).map { columns ->
                val rows = (groups.size + columns - 1) / columns
                val widthPerCard = (width - 2 * INSET - (columns - 1) * CARD_GAP) / columns
                val heightPerCard = (DRAW_BACK_HEIGHT - PREVIEW_TOP_INSET - (rows - 1) * CARD_GAP) / rows
                columns to minOf(DISCARD_CARD_WIDTH, widthPerCard, heightPerCard / CARD_ASPECT_HEIGHT)
            }.maxBy { it.second }
            val cardHeight = cardWidth * CARD_ASPECT_HEIGHT
            val rows = groups.chunked(columns)
            val top = DRAW_BACK_HEIGHT - rows.size * cardHeight - (rows.size - 1) * CARD_GAP
            val badgeSize = cardWidth * BADGE_WIDTH_RATIO
            rows.forEachIndexed { rowIndex, row ->
                val left = (width - row.size * cardWidth - (row.size - 1) * CARD_GAP) / 2
                val y = top + rowIndex * (cardHeight + CARD_GAP)
                row.forEachIndexed { column, (card, count) ->
                    val x = left + column * (cardWidth + CARD_GAP)
                    view.add(Label(
                        posX = x, posY = y, width = cardWidth, height = cardHeight,
                        visual = images.frontImageFor(card.type)
                    ).apply { openOnClick() })
                    if (count > 1) view.add(cardQuantityBadge(
                        x = x + cardWidth - badgeSize, y = y + cardHeight - badgeSize,
                        size = badgeSize, count = count
                    ).apply { openOnClick() })
                }
            }
        }
    }

    /** The vertical offset and height of a button crop in the original sprite sheet. */
    private data class ButtonCrop(val y: Int, val height: Int)

    private companion object {
        const val TABLEAU_FILE = "tableau/expedition_tableau.png"
        const val TABLEAU_ACTIVE_CARD_FILE = "tableau/expedition_tableau_active.png"
        const val DRAW_FILE = "draw_deck.png"
        const val BUTTON_ART = "tableau/card_area_buttons.png"
        const val BUTTON_ART_X = 406
        const val BUTTON_ART_WIDTH = 1352
        val DRAW_BUTTON_CROP = ButtonCrop(246, 228)
        val DISCARD_BUTTON_CROP = ButtonCrop(474, 232)
        const val BUTTON_TEXT_OFFSET = 0.23
        const val BUTTON_TEXT_WIDTH = 0.70
        const val BUTTON_FONT_SIZE = 17
        val BUTTON_FONT = Font(fontWeight = Font.FontWeight.BOLD, size = BUTTON_FONT_SIZE, color = Color(56, 32, 13))
        val BUTTON_MEASURING_FONT = AwtFont(BUTTON_FONT.family, AwtFont.BOLD, BUTTON_FONT_SIZE)
        val FONT_CONTEXT = FontRenderContext(null, true, true)

        /** Artwork crop in source pixels and its destination on the lower board. */
        const val ART_WIDTH = 2172
        const val ART_CROP_TOP = 216
        const val ART_CROP_HEIGHT = 324
        const val TABLEAU_WIDTH = 720
        const val TABLEAU_X = TABLEAU_CENTER_X - TABLEAU_WIDTH / 2

        const val DRAW_WIDTH = STACK_BUTTON_WIDTH
        const val DRAW_X = TABLEAU_CENTER_X - STACK_BUTTON_CENTER_OFFSET - DRAW_WIDTH / 2
        const val DRAW_BACK_WIDTH = 103
        const val DRAW_BACK_HEIGHT = 137
        const val DISCARD_WIDTH = 220
        const val DISCARD_X = TABLEAU_CENTER_X + STACK_BUTTON_CENTER_OFFSET - DISCARD_WIDTH / 2
        const val STACK_OFFSET_Y = 34
        const val STACK_Y = TABLEAU_Y + STACK_OFFSET_Y
        const val BUTTON_GAP = 2
        const val BUTTON_Y = DRAW_BACK_HEIGHT + BUTTON_GAP
        const val PREVIEW_TOP_INSET = 10
        const val INSET = 4
        const val CARD_GAP = 5.0
        const val CARD_ASPECT_HEIGHT = 1.4
        const val DISCARD_CARD_WIDTH = 60.0
        const val BADGE_WIDTH_RATIO = 0.44

        /** The played card in the middle of the tableau: its size, and where the pair of card and text lies. */
        const val ACTIVE_CARD_HEIGHT = 96.0
        const val ACTIVE_CARD_WIDTH = ACTIVE_CARD_HEIGHT / CARD_ASPECT_HEIGHT
        const val ACTIVE_GAP = 10.0
        const val ACTIVE_TEXT_WIDTH = 80.0
        const val ACTIVE_WIDTH = ACTIVE_CARD_WIDTH + ACTIVE_GAP + ACTIVE_TEXT_WIDTH
        const val ACTIVE_X = TABLEAU_CENTER_X - ACTIVE_WIDTH / 2
        const val ACTIVE_Y = TABLEAU_Y + (TABLEAU_WIDTH.toDouble() * ART_CROP_HEIGHT / ART_WIDTH - ACTIVE_CARD_HEIGHT) / 2
        val ACTIVE_FONT = Font(fontWeight = Font.FontWeight.BOLD, size = 20, color = GOLD)
    }
}
