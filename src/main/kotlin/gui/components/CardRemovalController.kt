package gui.components

import entity.Card
import gui.AudioPlayback
import gui.CardImageLoader
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.core.Color

/**
 * Window in which the player chooses the hand cards that an action card removes from the game.
 * It stays open until the player has decided.
 *
 * @param rootService Provides the hand and the service that removes the cards.
 */
internal class CardRemovalController(private val rootService: RootService) : ActionWindow(WIDTH, HEIGHT) {

    private val images = CardImageLoader()

    private val drawnText = text(0, 100, WIDTH, 34, 23, LILAC)
    private val task = text(0, 136, WIDTH, 38, 27, WHITE, bold = true)
    private val status = text(0, STATUS_Y, WIDTH, 32, 21, LIGHT_GOLD)

    /** Holds the hand cards, it is filled again for every decision. */
    private val gallery = Pane<ComponentView>(posX = 0, posY = GALLERY_Y, width = WIDTH, height = GALLERY_HEIGHT)

    /** Removes the marked cards. */
    val removeButton = button("Entfernen", WIDTH / 2 - BUTTON_WIDTH - BUTTON_GAP / 2, BUTTON_Y) {
        finish(slots.filter { it.isMarked }.map { it.card })
    }

    /** Goes on without removing a card. */
    val keepButton = button("Alle behalten", WIDTH / 2 + BUTTON_GAP / 2, BUTTON_Y) { finish(emptyList()) }

    /** The hand cards that are shown, from left to right. */
    private var slots = emptyList<CardSlot>()

    /** How many cards may be removed now. */
    private val allowed: Int get() = rootService.currentGame?.currentState?.pendingRemovals ?: 0

    init {
        listOf(drawnText, task, gallery, status, removeButton, keepButton).forEach { window.add(it) }
    }

    /**
     * Opens the window if the played card lets the player remove cards.
     *
     * @param playedCard The action card that was played.
     * @param drawnCards The cards it has drawn, they are marked as new.
     */
    fun open(playedCard: Card, drawnCards: List<Card>) {
        val player = rootService.currentGame?.currentState?.currentPlayer
        if (player == null || allowed == 0) return
        title.text = rootService.cardInfoService.nameOf(playedCard.type)
        drawnText.text = when (drawnCards.size) {
            0 -> "Du konntest keine Karte ziehen."
            1 -> "Du hast 1 Karte gezogen."
            else -> "Du hast ${drawnCards.size} Karten gezogen."
        }
        task.text = if (allowed == 1) {
            "Du darfst 1 Karte für immer aus dem Spiel entfernen."
        } else {
            "Du darfst bis zu $allowed Karten für immer aus dem Spiel entfernen."
        }
        showCards(player.cards, drawnCards)
        showStatus()
        isVisible = true
    }

    /** Closes the window as soon as there is nothing left to decide. */
    fun refresh() {
        if (allowed == 0) isVisible = false
    }

    /**
     * Places the cards side by side. With many cards they get smaller, so they never overlap.
     *
     * @param cards The hand cards.
     * @param drawnCards The cards that are marked as new.
     */
    private fun showCards(cards: List<Card>, drawnCards: List<Card>) {
        gallery.clear()
        val space = WIDTH - 2 * INSET
        val cardWidth = minOf(CARD_WIDTH, (space - (cards.size - 1) * CARD_GAP) / cards.size)
        val left = (WIDTH - cards.size * cardWidth - (cards.size - 1) * CARD_GAP) / 2
        slots = cards.mapIndexed { index, card ->
            CardSlot(card, left + index * (cardWidth + CARD_GAP), cardWidth, isNew = drawnCards.any { it === card })
        }
        slots.forEach { slot -> slot.views.forEach { gallery.add(it) } }
    }

    /** Marks or unmarks a card. If only one card may be removed, the new choice replaces the old one. */
    private fun toggle(slot: CardSlot) {
        val marked = slots.filter { it.isMarked }
        when {
            slot.isMarked -> slot.mark(false)
            allowed == 1 -> {
                marked.forEach { it.mark(false) }
                slot.mark(true)
            }
            marked.size < allowed -> slot.mark(true)
            else -> {
                status.text = "Mehr als $allowed Karten kannst du nicht entfernen."
                return
            }
        }
        showStatus()
    }

    /** Shows how many cards are marked. Without a marked card there is nothing to remove. */
    private fun showStatus() {
        val marked = slots.count { it.isMarked }
        status.text =
            if (marked == 0) "Klicke auf eine Karte, um sie zu markieren." else "$marked von $allowed markiert"
        removeButton.setEnabled(marked > 0)
    }

    /**
     * Gives the decision to the service. The window closes with the refresh after it.
     *
     * @param cards The cards to remove, or an empty list to keep all of them.
     */
    private fun finish(cards: List<Card>) {
        try {
            rootService.actionCardService.removeCards(cards)
            if (cards.isNotEmpty()) AudioPlayback.playEffect(REMOVE_SOUND)
        } catch (e: IllegalStateException) {
            status.text = e.message ?: FALLBACK_ERROR
        } catch (e: IllegalArgumentException) {
            status.text = e.message ?: FALLBACK_ERROR
        }
    }

    /**
     * One hand card in the window with its marks.
     *
     * @property card The hand card.
     * @param x The left edge of the card.
     * @param width The width of the card.
     * @param isNew True if the card was just drawn.
     */
    private inner class CardSlot(val card: Card, x: Int, width: Int, isNew: Boolean) {

        private val height = width * CARD_HEIGHT / CARD_WIDTH
        private val top = (GALLERY_HEIGHT - height) / 2

        /** Red frame around a marked card. */
        private val frame = plate(x - 6, top - 6, width + 12, height + 12, rounded(RED, 12))
        private val picture = CardView(
            posX = x, posY = top, width = width, height = height, front = images.frontImageFor(card.type)
        ).apply { showFront() }

        /** Darkens a marked card. */
        private val shade = plate(x, top, width, height, rounded(DARK_RED, 8, transparency = 0.55))
        private val cross = text(x, top, width, height, width * 3 / 5, WHITE, bold = true).apply { text = "✕" }
        private val badge = text(x + width / 2 - 34, top - 13, 68, 26, 15, WHITE, bold = true)

        /** All parts from the lowest to the highest. */
        val views: List<ComponentView> = listOf(frame, picture, shade, cross, badge)

        /** True if the card is going to be removed. */
        var isMarked = false
            private set

        init {
            if (isNew) {
                badge.text = "NEU"
                badge.visual = rounded(TEAL, 13)
            }
            // the parts lie on top of each other, so each of them has to react
            views.forEach { it.onMouseClicked = { toggle(this) } }
            mark(false)
        }

        /** Shows or hides the red marks of the card. */
        fun mark(marked: Boolean) {
            isMarked = marked
            listOf(frame, shade, cross).forEach { it.isVisible = marked }
        }
    }

    /** The sizes and colors of the window. */
    private companion object {
        const val WIDTH = 1300
        const val HEIGHT = 640
        const val INSET = 50

        const val GALLERY_Y = 186
        const val GALLERY_HEIGHT = 300
        const val CARD_WIDTH = 190
        const val CARD_HEIGHT = 266
        const val CARD_GAP = 22

        const val STATUS_Y = 494
        const val BUTTON_Y = 542

        const val REMOVE_SOUND = "sounds/card/card_close.wav"
        const val FALLBACK_ERROR = "Die Karten können nicht entfernt werden."

        val RED = Color(215, 60, 60)
        val DARK_RED = Color(95, 10, 15)
        val TEAL = Color(30, 135, 115)
    }
}
