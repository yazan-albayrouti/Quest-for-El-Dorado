package gui.components

import entity.Card
import entity.CardColor
import gui.CardImageLoader
import gui.CardSounds
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.core.Color

/**
 * Window in which the player chooses a free card from the shop for the transmitter.
 * The market lies on the left and the supply on the right, both can be chosen at any time.
 * The transmitter is only used up when the player takes a card, so the window can also be closed again.
 *
 * @param rootService Provides the shop and the service that takes the card.
 */
internal class FreeCardController(private val rootService: RootService) : ActionWindow(WIDTH, HEIGHT) {

    private val images = CardImageLoader()

    private val task = text(0, 100, WIDTH, 38, 27, WHITE, bold = true)

    /** The name of the chosen card and what it can do. */
    private val chosenName = text(0, CHOICE_Y, WIDTH, 34, 25, LIGHT_GOLD, bold = true)
    private val chosenEffect = text(60, CHOICE_Y + 36, WIDTH - 120, 30, 20, LILAC)

    /** Holds the stacks of the shop, it is filled again every time the window opens. */
    private val gallery = Pane<ComponentView>(posX = 0, posY = GALLERY_Y, width = WIDTH, height = GALLERY_HEIGHT)

    /** Takes the chosen card. */
    val takeButton = button("Karte nehmen", WIDTH / 2 - BUTTON_WIDTH - BUTTON_GAP / 2, BUTTON_Y) { takeChosen() }

    /** Closes the window without using the transmitter. */
    val cancelButton = button("Abbrechen", WIDTH / 2 + BUTTON_GAP / 2, BUTTON_Y) { close() }

    /** The transmitter that is played. */
    private var transmitter: Card? = null

    /** The stacks that can be chosen. */
    private var slots = emptyList<StackSlot>()

    /** The stack with the golden frame, or null as long as nothing is chosen. */
    private var chosen: StackSlot? = null

    init {
        task.text = "Nimm dir 1 Karte kostenlos. Sie kommt auf deinen Ablagestapel."
        val marketCenter = LEFT + sectionWidth(MARKET_COLUMNS) / 2
        val supplyCenter = SUPPLY_LEFT + sectionWidth(SUPPLY_COLUMNS) / 2
        val marketHeading = text(marketCenter - 200, HEADING_Y, 400, 32, 23, GOLD, bold = true)
        val supplyHeading = text(supplyCenter - 200, HEADING_Y, 400, 32, 23, GOLD, bold = true)
        marketHeading.text = "Markt"
        supplyHeading.text = "Vorrat"
        val divider = plate(SUPPLY_LEFT - SECTION_GAP / 2, HEADING_Y + 6, 2, 452, rounded(GOLD, 1, transparency = 0.5))
        listOf(task, marketHeading, supplyHeading, divider, gallery, chosenName, chosenEffect, takeButton, cancelButton)
            .forEach { window.add(it) }
    }

    /**
     * Opens the window for a transmitter.
     *
     * @param card The transmitter in the hand of the current player.
     */
    fun open(card: Card) {
        val state = rootService.currentGame?.currentState ?: return
        transmitter = card
        title.text = rootService.cardInfoService.nameOf(card.type)
        gallery.clear()
        slots = createSlots(state.shopSlots, LEFT, MARKET_COLUMNS, fromMarket = true) +
            createSlots(state.shopSupply, SUPPLY_LEFT, SUPPLY_COLUMNS, fromMarket = false)
        slots.forEach { slot -> slot.views.forEach { gallery.add(it) } }
        choose(null)
        isVisible = true
    }

    /** Closes the window. The transmitter stays in the hand if no card was taken. */
    fun close() {
        isVisible = false
        transmitter = null
    }

    /**
     * Makes a slot for every stack that still has cards. An empty stack leaves a gap.
     *
     * @param stacks The stacks of the market or of the supply.
     * @param left The left edge of the section.
     * @param columns How many stacks lie next to each other.
     * @param fromMarket True for the stacks of the market.
     *
     * @return The slots in the order of the stacks.
     */
    private fun createSlots(stacks: List<List<Card>>, left: Int, columns: Int, fromMarket: Boolean): List<StackSlot> =
        stacks.mapIndexedNotNull { index, stack ->
            val x = left + index % columns * (CARD_WIDTH + CARD_GAP)
            val y = index / columns * (CARD_HEIGHT + ROW_GAP) + FRAME
            if (stack.isEmpty()) null else StackSlot(stack.last(), stack.size, index, fromMarket, x, y)
        }

    /** Marks a stack and describes its card, or shows that nothing is chosen yet. */
    private fun choose(slot: StackSlot?) {
        chosen = slot
        slots.forEach { it.mark(it === slot) }
        takeButton.setEnabled(slot != null)
        chosenName.text = if (slot == null) {
            "Klicke auf eine Karte, um sie auszuwählen."
        } else {
            "${rootService.cardInfoService.nameOf(slot.card.type)} (sonst ${coinText(slot.card.price)})"
        }
        chosenEffect.text = slot?.let { describe(it.card) } ?: ""
    }

    /** Writes "1 Münze" or for example "2 Münzen". */
    private fun coinText(price: Int) = if (price == 1) "1 Münze" else "$price Münzen"

    /** Says in one line what a card can do. */
    private fun describe(card: Card): String {
        val info = rootService.cardInfoService.describe(card)
        if (info != null) return info.effect
        val symbol = when (card.color) {
            CardColor.GREEN -> "Machete"
            CardColor.BLUE -> "Paddel"
            CardColor.YELLOW -> "Münze"
            else -> "Machete, Paddel oder Münze"
        }
        return "$symbol, Stärke ${card.strength}" + if (card.isOneTime) ". Wirkt nur einmal." else "."
    }

    /** Takes the chosen card, or shows why it is not possible. */
    private fun takeChosen() {
        val slot = chosen ?: return
        val card = transmitter ?: return
        try {
            rootService.actionCardService.takeFreeCard(card, slot.index, slot.fromMarket)
            CardSounds.play(slot.card)
            close()
        } catch (e: IllegalStateException) {
            chosenEffect.text = e.message ?: FALLBACK_ERROR
        } catch (e: IllegalArgumentException) {
            chosenEffect.text = e.message ?: FALLBACK_ERROR
        }
    }

    /**
     * One stack of the shop with its top card and the number of cards.
     *
     * @property card The top card.
     * @param size How many cards the stack has.
     * @property index The index of the stack in the market or in the supply.
     * @property fromMarket True for a stack of the market.
     * @param x The left edge of the card.
     * @param y The upper edge of the card.
     */
    @Suppress("LongParameterList")
    private inner class StackSlot(
        val card: Card, size: Int, val index: Int, val fromMarket: Boolean, x: Int, y: Int
    ) {
        /** Golden frame around the chosen card. */
        private val frame =
            plate(x - FRAME, y - FRAME, CARD_WIDTH + 2 * FRAME, CARD_HEIGHT + 2 * FRAME, rounded(HIGHLIGHT, 12))
        private val picture = CardView(
            posX = x, posY = y, width = CARD_WIDTH, height = CARD_HEIGHT, front = images.frontImageFor(card.type)
        ).apply { showFront() }
        private val badge = cardQuantityBadge(
            x + CARD_WIDTH - BADGE_SIZE + 6, y + CARD_HEIGHT - BADGE_SIZE + 6, BADGE_SIZE, size
        )

        /** All parts from the lowest to the highest. */
        val views: List<ComponentView> = listOf(frame, picture, badge)

        init {
            // the parts lie on top of each other, so each of them has to react
            views.forEach { it.onMouseClicked = { choose(this) } }
        }

        /** Shows or hides the golden frame. */
        fun mark(marked: Boolean) {
            frame.isVisible = marked
        }
    }

    /** The sizes and colors of the window. */
    private companion object {
        const val WIDTH = 1560
        const val HEIGHT = 850

        const val CARD_WIDTH = 140
        const val CARD_HEIGHT = 196
        const val CARD_GAP = 16
        const val ROW_GAP = 26
        const val FRAME = 7
        const val BADGE_SIZE = 44.0

        /** The market has 2 rows with 3 stacks, the supply 2 rows with 6 stacks. */
        const val MARKET_COLUMNS = 3
        const val SUPPLY_COLUMNS = 6
        const val SECTION_GAP = 70
        const val LEFT = (WIDTH - 9 * CARD_WIDTH - 7 * CARD_GAP - SECTION_GAP) / 2
        const val SUPPLY_LEFT = LEFT + 3 * CARD_WIDTH + 2 * CARD_GAP + SECTION_GAP

        const val HEADING_Y = 152
        const val GALLERY_Y = 192
        const val GALLERY_HEIGHT = 2 * CARD_HEIGHT + ROW_GAP + 2 * FRAME
        const val CHOICE_Y = 654
        const val BUTTON_Y = 750

        const val FALLBACK_ERROR = "Die Karte kann nicht genommen werden."
        val HIGHLIGHT = Color(255, 205, 80)

        /** The width of a section with the given number of columns. */
        fun sectionWidth(columns: Int) = columns * CARD_WIDTH + (columns - 1) * CARD_GAP
    }
}
