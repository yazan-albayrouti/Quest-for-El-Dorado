package gui

import entity.LeaderboardEntry
import service.RootService
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.core.MenuScene
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual

/**
 * Scene that shows the global leaderboard over all games, sorted by wins.
 *
 * The three best players stand on wooden boards in the order 2, 1, 3, the winner in the middle and highest.
 * All other players follow on a wooden board below the podium, each one on a parchment row.
 * The data comes from the leaderboard service; [refresh] reads it again every time the scene is opened.
 *
 * @param app The main [SopraApplication] that shows the main menu again.
 * @param rootService The [RootService] that holds the leaderboard service.
 */
class LeaderboardScene(
    private val app: SopraApplication,
    private val rootService: RootService
) : MenuScene(1920, 1080, background = ImageVisual(FOLDER + "background.png")) {

    /** The title "Bestenliste" in the gold lettering of the logo. */
    private val title = Label(
        posX = CENTER_X - TITLE_WIDTH / 2, posY = TITLE_Y, width = TITLE_WIDTH, height = TITLE_HEIGHT,
        visual = ImageVisual(FOLDER + "title.png")
    )

    /** The three places of the podium, from left to right: second, first and third place. */
    private val podium = listOf(
        PodiumPlace(rank = 2, left = PODIUM_LEFT, width = SIDE_WIDTH, height = SECOND_HEIGHT, color = SILVER),
        PodiumPlace(
            rank = 1, left = PODIUM_LEFT + SIDE_WIDTH + PODIUM_GAP, width = FIRST_WIDTH, height = FIRST_HEIGHT,
            color = GOLD_METAL
        ),
        PodiumPlace(
            rank = 3, left = PODIUM_LEFT + SIDE_WIDTH + FIRST_WIDTH + 2 * PODIUM_GAP, width = SIDE_WIDTH,
            height = THIRD_HEIGHT, color = BRONZE
        )
    )

    /** The panel behind the list of the other players, its picture fits the number of rows. */
    private val listPanel = Label(
        posX = PODIUM_LEFT - SHADOW, posY = LIST_TOP - SHADOW, width = STAND_WIDTH + 2 * SHADOW, height = 0
    )

    /** One row for each player after the podium. */
    private val rows = List(MAX_ROWS) { index -> ListRow(LIST_TOP + ROW_PADDING + index * ROW_HEIGHT) }

    /** Shown instead of the podium as long as nobody has won a game. */
    private val emptyText = Label(
        posX = PODIUM_LEFT, posY = LIST_TOP, width = STAND_WIDTH, height = ROW_HEIGHT + ROW_PADDING,
        text = "Noch keine Platzierungen.", font = Font(size = 28, color = INK, family = TEXT_FAMILY)
    )

    /** The picture of the back button, with its shadow. */
    private val backPicture = Label(width = BACK_WIDTH + 2 * SHADOW, height = BACK_HEIGHT + 2 * SHADOW)

    /** Goes back to the main menu. The button itself is transparent, its look comes from [backPicture]. */
    private val backButton = Button(
        width = BACK_WIDTH, height = BACK_HEIGHT, text = "Zurück",
        font = Font(size = 30, color = LIGHT_GOLD, family = NUMBER_FAMILY, fontWeight = Font.FontWeight.BOLD),
        visual = Visual.EMPTY
    ).apply {
        onMouseEntered = { backPicture.visual = ImageVisual(FOLDER + "back_hover.png") }
        onMouseExited = { backPicture.visual = ImageVisual(FOLDER + "back.png") }
        onMouseClicked = { app.showMenuScene(app.mainmenuScene) }
    }

    /**
     * Adds all parts to the scene. The background of a menu is a bit transparent by default,
     * here it covers everything behind it.
     */
    init {
        backgroundOpacity = 1.0
        addComponents(title)
        podium.forEach { addComponents(it.parts) }
        addComponents(listPanel)
        rows.forEach { addComponents(it.parts) }
        addComponents(emptyText, backPicture, backButton)
    }

    /**
     * Reads the leaderboard again and shows it: the best three on the podium, the next ones in the list.
     * Places that have no player stay hidden. Without any win the scene says that there are no places yet.
     */
    fun refresh() {
        val entries = rootService.leaderboardService.entries()
        for (place in podium) place.show(entries.getOrNull(place.rank - 1))

        val others = entries.drop(PODIUM_PLACES).take(MAX_ROWS)
        for ((index, row) in rows.withIndex()) row.show(PODIUM_PLACES + index + 1, others.getOrNull(index))

        val rowCount = if (entries.isEmpty()) 1 else others.size
        listPanel.isVisible = rowCount > 0
        if (rowCount > 0) {
            listPanel.visual = ImageVisual(FOLDER + "list_$rowCount.png")
            listPanel.height = (rowCount * ROW_HEIGHT + 2 * ROW_PADDING + 2 * SHADOW).toDouble()
        }
        emptyText.isVisible = entries.isEmpty()

        val listBottom = if (rowCount > 0) LIST_TOP + rowCount * ROW_HEIGHT + 2 * ROW_PADDING else PODIUM_BOTTOM
        backButton.posX = (CENTER_X - BACK_WIDTH / 2).toDouble()
        backButton.posY = (listBottom + BACK_GAP).toDouble()
        backPicture.posX = backButton.posX - SHADOW
        backPicture.posY = backButton.posY - SHADOW
        backPicture.visual = ImageVisual(FOLDER + "back.png")
    }

    /**
     * One place of the podium: a wooden board with the place in a hexagon, the name on parchment and the wins.
     * All cards stand on the same line at the bottom, the first one is the highest.
     *
     * @property rank The place on the podium, 1 to 3.
     * @param left The left side of the card.
     * @param width The width of the card.
     * @param height The height of the card.
     * @param color The color of the metal of the place number in the hexagon.
     */
    private class PodiumPlace(val rank: Int, left: Int, width: Int, height: Int, color: Color) {

        /** The card with its frame and shadow. */
        private val card = Label(
            posX = left - SHADOW, posY = PODIUM_BOTTOM - height - SHADOW,
            width = width + 2 * SHADOW, height = height + 2 * SHADOW,
            visual = ImageVisual(FOLDER + "podium_$rank.png")
        )

        /** The big number of the place. */
        private val place = Label(
            posX = left, posY = PODIUM_BOTTOM - CARD_PADDING - WINS_HEIGHT - LINE_GAP - NAME_HEIGHT - PLACE_HEIGHT,
            width = width, height = PLACE_HEIGHT, text = rank.toString(),
            font = Font(
                size = if (rank == 1) 56 else 50, color = color, family = NUMBER_FAMILY,
                fontWeight = Font.FontWeight.BOLD
            )
        )

        /** The name of the player. */
        private val name = Label(
            posX = left, posY = PODIUM_BOTTOM - CARD_PADDING - WINS_HEIGHT - LINE_GAP - NAME_HEIGHT,
            width = width, height = NAME_HEIGHT,
            font = Font(size = if (rank == 1) 40 else 36, color = INK, family = TEXT_FAMILY)
        )

        /** The number of wins. */
        private val wins = Label(
            posX = left, posY = PODIUM_BOTTOM - CARD_PADDING - WINS_HEIGHT, width = width, height = WINS_HEIGHT,
            font = Font(size = 24, color = LIGHT_GOLD, family = NUMBER_FAMILY)
        )

        /** All parts of the place, from the lowest to the highest. */
        val parts = listOf(card, place, name, wins)

        /**
         * Shows the player of this place, or hides the place if there is none.
         *
         * @param entry The player on this place, or null.
         */
        fun show(entry: LeaderboardEntry?) {
            parts.forEach { it.isVisible = entry != null }
            if (entry == null) return
            name.text = shortName(entry.name)
            wins.text = winsText(entry.wins)
        }
    }

    /**
     * One row of the list below the podium: the place, the name and the wins.
     *
     * @param posY The upper side of the row.
     */
    private class ListRow(posY: Int) {

        /** The place of the player. */
        private val place = Label(
            posX = PODIUM_LEFT + LIST_INSET, posY = posY, width = PLACE_COLUMN, height = ROW_HEIGHT,
            alignment = Alignment.CENTER_LEFT,
            font = Font(size = 28, color = INK, family = NUMBER_FAMILY, fontWeight = Font.FontWeight.BOLD)
        )

        /** The name of the player. */
        private val name = Label(
            posX = PODIUM_LEFT + LIST_INSET + PLACE_COLUMN, posY = posY, width = NAME_COLUMN, height = ROW_HEIGHT,
            alignment = Alignment.CENTER_LEFT, font = Font(size = 32, color = INK, family = TEXT_FAMILY)
        )

        /** The number of wins, on the right side. */
        private val wins = Label(
            posX = PODIUM_LEFT + STAND_WIDTH - LIST_INSET - WINS_COLUMN, posY = posY, width = WINS_COLUMN,
            height = ROW_HEIGHT, alignment = Alignment.CENTER_RIGHT,
            font = Font(size = 24, color = INK, family = NUMBER_FAMILY, fontWeight = Font.FontWeight.BOLD)
        )

        /** All parts of the row. */
        val parts = listOf(place, name, wins)

        /**
         * Shows the player of this row, or hides the row if there is none.
         *
         * @param rank The place of the row.
         * @param entry The player on this place, or null.
         */
        fun show(rank: Int, entry: LeaderboardEntry?) {
            parts.forEach { it.isVisible = entry != null }
            if (entry == null) return
            place.text = rank.toString()
            name.text = shortName(entry.name)
            wins.text = winsText(entry.wins)
        }
    }

    /** The pictures, places, sizes and colors of the scene. */
    private companion object {
        const val FOLDER = "leaderboard/"
        const val TEXT_FAMILY = "Cormorant Garamond"

        /** Cormorant writes the 1 like an I, so all numbers use Cinzel, whose digits are always clear. */
        const val NUMBER_FAMILY = "Cinzel"

        /** The dark brown of the writing on parchment. */
        val INK = Color(60, 36, 18)
        val LIGHT_GOLD = Color(255, 226, 163)
        val GOLD_METAL = Color(240, 191, 103)
        val SILVER = Color(184, 197, 187)
        val BRONZE = Color(203, 142, 101)

        /** The width of the shadow around every picture of a card, the list and the button. */
        const val SHADOW = 26

        const val CENTER_X = 960
        const val TITLE_WIDTH = 688
        const val TITLE_HEIGHT = 181
        const val TITLE_Y = 8

        /** The podium: the left side, the bottom line, the gap between the cards and their sizes. */
        const val STAND_WIDTH = 920
        const val PODIUM_LEFT = CENTER_X - STAND_WIDTH / 2
        const val PODIUM_BOTTOM = 560
        const val PODIUM_GAP = 16
        const val SIDE_WIDTH = 278
        const val FIRST_WIDTH = 328
        const val FIRST_HEIGHT = 291
        const val SECOND_HEIGHT = 260
        const val THIRD_HEIGHT = 235
        const val PODIUM_PLACES = 3

        /** The inside of a card, from the bottom upwards. */
        const val CARD_PADDING = 22
        const val WINS_HEIGHT = 36
        const val LINE_GAP = 14
        const val NAME_HEIGHT = 50
        const val PLACE_HEIGHT = 90

        /** The list below the podium. */
        const val LIST_TOP = PODIUM_BOTTOM + 14
        const val ROW_HEIGHT = 64
        const val ROW_PADDING = 4
        const val MAX_ROWS = 4
        const val LIST_INSET = 60
        const val PLACE_COLUMN = 72
        const val NAME_COLUMN = 520
        const val WINS_COLUMN = 240

        /** The back button below the list. */
        const val BACK_WIDTH = 260
        const val BACK_HEIGHT = 70
        const val BACK_GAP = 22

        /** Names longer than this are shortened, so they always fit on a card. */
        const val MAX_NAME_LENGTH = 14

        /**
         * Shortens a long name, so it fits on a card.
         *
         * @param name The name of a player.
         *
         * @return The name, or its beginning with "…" if it is too long.
         */
        fun shortName(name: String): String =
            if (name.length <= MAX_NAME_LENGTH) name else name.take(MAX_NAME_LENGTH - 1) + "…"

        /**
         * Writes the number of wins, for example "1 Sieg" or "12 Siege".
         *
         * @param wins The number of wins.
         *
         * @return The text for the wins.
         */
        fun winsText(wins: Int): String = if (wins == 1) "1 Sieg" else "$wins Siege"
    }
}
