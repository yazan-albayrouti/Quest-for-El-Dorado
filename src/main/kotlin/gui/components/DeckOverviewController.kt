package gui.components

import entity.Card
import entity.Player
import gui.AudioPlayback
import gui.CardImageLoader
import gui.GuiConstants.GOLD
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.ImageVisual

/**
 * Defines the four collections in overview reading order.
 *
 * @property title The section heading.
 * @property cardsOf Reads the corresponding collection from the active player.
 */
internal enum class DeckSection(val title: String, val cardsOf: (Player) -> List<Card>) {
    PLAYED("Ausgespielte Karten", Player::playedCards),
    HAND("Handkarten", Player::cards),
    DRAW("Nachziehstapel", Player::drawStack),
    DISCARD("Ablagestapel", Player::discardStack)
}

/**
 * Displays all four card collections of the active player in one read-only modal.
 *
 * @param rootService Provides the active player's card collections.
 * @param canOpen Whether another modal view prevents this view from opening.
 */
internal class DeckOverviewController(
    private val rootService: RootService,
    private val canOpen: () -> Boolean,
) {
    private val images = CardImageLoader()

    /** Full-scene backdrop that consumes clicks outside the framed panel. */
    private val overlay = Pane<ComponentView>(width = SCENE_WIDTH, height = SCENE_HEIGHT).apply {
        zIndex = 10
        isVisible = false
        add(Label(
            width = SCENE_WIDTH, height = SCENE_HEIGHT,
            visual = ColorVisual(Color(0, 0, 0)).apply { transparency = 0.62 }
        ).apply { onMouseClicked = { } })
    }

    /** Uses the finished artwork at its native pixel size to match its printed sections exactly. */
    private val panel = Pane<ComponentView>(
        posX = (SCENE_WIDTH - ART_WIDTH) / 2.0, posY = (SCENE_HEIGHT - ART_HEIGHT) / 2.0,
        width = ART_WIDTH, height = ART_HEIGHT, visual = ImageVisual(BACKGROUND_FILE, ART_WIDTH, ART_HEIGHT)
    )

    /** Individual sections maintain their own page while the overview is open. */
    private val sections = listOf(
        SectionView(DeckSection.PLAYED, LEFT_X, UPPER_Y, UPPER_HEIGHT, countX = 502),
        SectionView(DeckSection.HAND, RIGHT_X, UPPER_Y, UPPER_HEIGHT, countX = 389),
        SectionView(DeckSection.DRAW, LEFT_X, LOWER_Y, LOWER_HEIGHT, countX = 438),
        SectionView(DeckSection.DISCARD, RIGHT_X, LOWER_Y, LOWER_HEIGHT, countX = 406)
    )

    /** The modal layer added above normal gameplay components. */
    val component: ComponentView get() = overlay

    /** Whether the overview is currently blocking board interaction. */
    val isVisible: Boolean get() = overlay.isVisible

    init {
        for (section in sections) panel.add(section.view)
        // The circular close icon is part of the artwork. Only its hit area is added here.
        panel.add(Label(
            posX = CLOSE_X, posY = CLOSE_Y, width = CLOSE_SIZE, height = CLOSE_SIZE
        ).apply {
            onMouseClicked = {
                if (this@DeckOverviewController.isVisible) {
                    close()
                    AudioPlayback.playEffect(CLOSE_SOUND)
                }
            }
        })
        overlay.add(panel)
    }

    /** Opens the complete overview from the draw or discard stack. */
    fun open() {
        if (isVisible || rootService.currentGame == null || !canOpen()) return
        overlay.isVisible = true
        refresh()
        AudioPlayback.playEffect(OPEN_SOUND)
    }

    /** Closes the modal and clears card views and page state for the next opening. */
    fun close() {
        overlay.isVisible = false
        sections.forEach { it.clear() }
    }

    /** Refreshes all four collections from the active player without changing any cards. */
    fun refresh() {
        if (!isVisible) return
        val player = rootService.currentGame?.currentState?.currentPlayer ?: return close()
        sections.forEach { it.show(player) }
    }

    /**
     * Renders one collection and owns its local page controls.
     *
     * @param section The collection presented by this view.
     * @param x The section's left offset inside the modal panel.
     * @param y The section's top offset inside the modal panel.
     * @param height The space inside the painted frame.
     * @param countX The start of the count immediately after this section's printed heading.
     */
    private inner class SectionView(private val section: DeckSection, x: Int, y: Int, height: Int, countX: Int) {
        val view = Pane<ComponentView>(posX = x, posY = y, width = SECTION_WIDTH, height = height)
        private val navY = height - NAV_HEIGHT - 5
        private val count = label(countX, 0, 85, 44, 27).apply { alignment = Alignment.CENTER_LEFT }
        private val empty = label(
            0, (height + HEADER_CLEARANCE - MESSAGE_HEIGHT) / 2, SECTION_WIDTH, MESSAGE_HEIGHT, 24
        )
        private val sortingNote = label(95, 55, SECTION_WIDTH - 190, 27, 18)
        private val gallery = Pane<ComponentView>(
            posX = 10, posY = navY - CARD_HEIGHT - 5, width = SECTION_WIDTH - 20, height = CARD_HEIGHT
        )
        private val pageLabel = label(SECTION_WIDTH / 2 - 60, navY, 120, NAV_HEIGHT, 17)
        private val previous = arrow("‹", SECTION_WIDTH / 2 - 100, -1)
        private val next = arrow("›", SECTION_WIDTH / 2 + 60, 1)
        private var page = 0

        init {
            view.add(count)
            view.add(empty)
            view.add(sortingNote)
            view.add(gallery)
            view.add(previous)
            view.add(pageLabel)
            view.add(next)
        }

        /** Clears the display until an active player opens the overview again. */
        fun clear() {
            gallery.clear()
            count.text = ""
            empty.text = ""
            sortingNote.text = ""
            pageLabel.text = ""
            listOf(previous, pageLabel, next).forEach { it.isVisible = false }
            page = 0
        }

        /**
         * Groups only equal card values. Draw cards use a canonical order even within a card type.
         *
         * @param player The player whose collection is shown.
         */
        fun show(player: Player) {
            val cards = section.cardsOf(player)
            val counts = cards.cardGroups()
            val groups = if (section == DeckSection.DRAW) {
                counts.sortedWith { first, second -> DRAW_ORDER.compare(first.key, second.key) }
            } else {
                counts
            }
            count.text = "(${cards.size})"
            empty.text = if (cards.isEmpty()) "Keine Karten vorhanden" else ""
            sortingNote.text = if (section == DeckSection.DRAW && cards.isNotEmpty()) {
                "Nach Kartentyp sortiert"
            } else {
                ""
            }
            showPage(groups)
        }

        /**
         * Displays the current group page and hides navigation for short and empty collections.
         *
         * @param groups Distinct cards with physical card counts in display order.
         */
        private fun showPage(groups: List<Map.Entry<Card, Int>>) {
            val lastPage = groups.lastIndex.coerceAtLeast(0) / GROUPS_PER_PAGE
            page = page.coerceIn(0, lastPage)
            listOf(previous, pageLabel, next).forEach { it.isVisible = lastPage > 0 }
            previous.isDisabled = page == 0
            next.isDisabled = page == lastPage
            pageLabel.text = if (lastPage > 0) "${page + 1} / ${lastPage + 1}" else ""

            gallery.clear()
            val visible = groups.drop(page * GROUPS_PER_PAGE).take(GROUPS_PER_PAGE)
            val occupied = visible.size * CARD_STEP - CARD_GAP
            val start = (gallery.width - occupied) / 2
            visible.forEachIndexed { index, group ->
                val x = start + index * CARD_STEP
                gallery.add(CardView(
                    posX = x, posY = 0, width = CARD_WIDTH, height = CARD_HEIGHT,
                    front = images.frontImageFor(group.key.type)
                ).apply { showFront() })
                if (group.value > 1) gallery.add(cardQuantityBadge(
                    x = x + CARD_WIDTH - BADGE_SIZE, y = CARD_HEIGHT - BADGE_SIZE,
                    size = BADGE_SIZE, count = group.value
                ))
            }
        }

        /**
         * Creates an arrow scoped to this section.
         *
         * @param text The arrow glyph.
         * @param x Its horizontal offset.
         * @param direction The signed change in page number.
         */
        private fun arrow(text: String, x: Int, direction: Int): Button =
            Button(
                posX = x, posY = navY, width = NAV_HEIGHT, height = NAV_HEIGHT, text = text,
                font = Font(size = 23, color = GOLD, fontWeight = Font.FontWeight.BOLD),
                visual = ImageVisual(CARD_QUANTITY_BADGE_FILE)
            ).apply {
                onMouseClicked = {
                    if (this@DeckOverviewController.isVisible && isVisible && !isDisabled) {
                        page += direction
                        refresh()
                    }
                }
            }
    }

    private companion object {
        const val SCENE_WIDTH = 1920
        const val SCENE_HEIGHT = 1080
        const val BACKGROUND_FILE = "tableau/deck_overview_background.png"
        const val OPEN_SOUND = "sounds/card/card_flip.wav"
        const val CLOSE_SOUND = "sounds/card/card_close.wav"

        /** The background and its interaction bounds measured in unscaled artwork pixels. */
        const val ART_WIDTH = 1672
        const val ART_HEIGHT = 941
        const val LEFT_X = 105
        const val RIGHT_X = 857
        const val UPPER_Y = 222
        const val LOWER_Y = 505
        const val SECTION_WIDTH = 710
        const val UPPER_HEIGHT = 248
        const val LOWER_HEIGHT = 282
        const val CLOSE_X = 1513
        const val CLOSE_Y = 56
        const val CLOSE_SIZE = 86
        const val HEADER_CLEARANCE = 58
        const val MESSAGE_HEIGHT = 42
        const val NAV_HEIGHT = 28
        const val CARD_WIDTH = 99
        const val CARD_HEIGHT = 138
        const val CARD_GAP = 15
        const val CARD_STEP = CARD_WIDTH + CARD_GAP
        const val BADGE_SIZE = 38.0
        const val GROUPS_PER_PAGE = 6

        /** Breaks ties between variants without falling back to their actual stack order. */
        val DRAW_ORDER = compareBy(Card::type, Card::color, Card::strength, Card::price, Card::isOneTime)

        /** Creates gold text for the dynamic information layered over the artwork. */
        fun label(x: Int, y: Int, width: Int, height: Int, size: Int) = Label(
            posX = x, posY = y, width = width, height = height, alignment = Alignment.CENTER,
            font = Font(size = size, color = GOLD, family = "Georgia", fontWeight = Font.FontWeight.BOLD)
        )
    }
}
