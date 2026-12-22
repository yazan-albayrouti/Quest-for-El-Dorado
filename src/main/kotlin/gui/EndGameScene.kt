package gui

import entity.Player
import gui.background.BackgroundAnimations
import service.RootService
import tools.aqua.bgw.animation.Animation
import tools.aqua.bgw.animation.DelayAnimation
import tools.aqua.bgw.animation.FadeAnimation
import tools.aqua.bgw.animation.MovementAnimation
import tools.aqua.bgw.animation.ParallelAnimation
import tools.aqua.bgw.animation.SequentialAnimation
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.BoardGameApplication
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.core.MenuScene
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.ImageVisual
import java.util.Timer
import kotlin.concurrent.schedule

/**
 * Scene that is shown when the last round is over.
 *
 * The scene plays in the same jungle as the [GameScene], with the same background picture and the same
 * [BackgroundAnimations]. The winner climbs the stairs of the temple and turns into gold in its door.
 * This is what the name El Dorado means: "der Vergoldete", the gilded one.
 * Then the ranking appears on the left side. Players who did not arrive are shown as dark shadows,
 * like the animals of the jungle. At the end the buttons appear and can be clicked.
 *
 * @param app The main [SopraApplication] that shows the other scenes.
 * @param rootService The [RootService] that still holds the ended game.
 */
class EndGameScene(
    private val app: SopraApplication,
    private val rootService: RootService
) : MenuScene(1920, 1080, background = ImageVisual(GAME_BACKGROUND)) {

    /** The moving animals, fireflies and lights of the jungle, the same as in the game. */
    private val jungle = BackgroundAnimations(this)

    /** Loads the pictures of the player figures. */
    private val figureLoader = FigureImageLoader()

    /** Darkens the left side, so the texts can be read on the jungle. */
    private val shade = picture("left_shade.png", 0, 0, 1920, 1080)

    /** Light that falls out of the door of the temple. */
    private val beams = picture("door_beams.png", BEAMS_X, 0, BEAMS_WIDTH, BEAMS_HEIGHT)

    /** Golden glow around the winner in the door. */
    private val halo = Label(
        posX = DOOR_X - HALO_SIZE / 2, posY = DOOR_Y - HALO_SIZE / 2, width = HALO_SIZE, height = HALO_SIZE,
        visual = ImageVisual("background/sun_glow.png")
    )

    /** The winner in their own color, while climbing the stairs. */
    private val climber = Label(
        posX = DOOR_X - FIGURE_SIZE / 2, posY = STAIRS_BOTTOM_Y, width = FIGURE_SIZE, height = FIGURE_SIZE
    )

    /** The winner after the gilding, it appears in the door over the colored figure. */
    private val goldFigure =
        picture("gold_figure.png", DOOR_X - FIGURE_SIZE / 2, FIGURE_DOOR_Y, FIGURE_SIZE, FIGURE_SIZE)

    /** Gold dust that rises out of the door again and again. */
    private val dust = DUST_POSITIONS.map { (x, y) ->
        Label(posX = x, posY = y, width = DUST_SIZE, height = DUST_SIZE, visual = ImageVisual("background/firefly.png"))
    }

    /** The small line above the title. */
    private val subtitle = picture("subtitle.png", SUBTITLE_X, SUBTITLE_Y, SUBTITLE_WIDTH, SUBTITLE_HEIGHT)

    /** The title "Der Vergoldete" in the gold lettering of the logo. */
    private val title = picture("title.png", TITLE_X, TITLE_Y, TITLE_WIDTH, TITLE_HEIGHT)

    /** The ornament under the title, two lines with a diamond, like under the logo. */
    private val ornament = listOf(
        Label(posX = LEFT, posY = ORNAMENT_Y, width = 250, height = 2, visual = ColorVisual(LINE_COLOR)),
        Label(posX = LEFT + 259, posY = ORNAMENT_Y - 6, width = 13, height = 13, visual = ColorVisual(LINE_COLOR))
            .apply { rotation = 45.0 },
        Label(posX = LEFT + 282, posY = ORNAMENT_Y, width = 258, height = 2, visual = ColorVisual(LINE_COLOR))
    )

    /** Two lines that tell who has won and why. */
    private val storyLines = List(2) { index ->
        Label(
            posX = LEFT, posY = STORY_Y + index * STORY_STEP, width = 1000, height = 46,
            font = Font(size = 40, color = CREAM, family = STORY_FAMILY), alignment = Alignment.CENTER_LEFT
        )
    }

    /** One row for each possible player. Rows without a player stay invisible. */
    private val rows = List(MAX_PLAYERS) { index -> ResultRow(ROWS_Y + index * ROW_STEP) }

    /** Opens the menu where a new game can be set up. */
    private val newGameButton = Button(
        posX = LEFT, posY = BUTTONS_Y, width = BUTTON_WIDTH, height = BUTTON_HEIGHT, text = "Neues Spiel",
        font = Font(size = 22, color = DARK_TEXT, family = TITLE_FAMILY, fontWeight = Font.FontWeight.BOLD),
        visual = ImageVisual(FOLDER + "button_gold.png")
    ).apply {
        onMouseEntered = { visual = ImageVisual(FOLDER + "button_gold_hover.png") }
        onMouseExited = { visual = ImageVisual(FOLDER + "button_gold.png") }
        onMouseClicked = { app.showMenuScene(app.startNewGameScene) }
    }

    /** Ends the program. */
    private val quitButton = Button(
        posX = LEFT + BUTTON_WIDTH + BUTTON_GAP, posY = BUTTONS_Y, width = BUTTON_WIDTH, height = BUTTON_HEIGHT,
        text = "Beenden",
        font = Font(size = 22, color = GOLD, family = TITLE_FAMILY, fontWeight = Font.FontWeight.BOLD),
        visual = ImageVisual(FOLDER + "button_frame.png")
    ).apply {
        onMouseEntered = { visual = ImageVisual(FOLDER + "button_frame_hover.png") }
        onMouseExited = { visual = ImageVisual(FOLDER + "button_frame.png") }
        onMouseClicked = { app.exit() }
    }

    /** All parts that appear during the animation, they are invisible before. */
    private val revealedParts: List<ComponentView> =
        listOf(beams, halo, climber, goldFigure, subtitle, title) + ornament + storyLines +
            rows.flatMap { it.parts } + listOf(newGameButton, quitButton)

    /**
     * Adds all parts to the scene, from the lowest to the highest one.
     * The background of a menu is a bit transparent by default, here it covers the game completely.
     */
    init {
        backgroundOpacity = 1.0
        addComponents(jungle.pictures)
        addComponents(shade, beams, halo, climber, goldFigure)
        addComponents(dust)
        addComponents(subtitle, title)
        addComponents(ornament)
        addComponents(storyLines)
        rows.forEach { addComponents(it.parts) }
        addComponents(newGameButton, quitButton)
        dust.forEach { it.opacity = 0.0 }
        // nothing shows and nothing can be clicked before the result is known
        revealedParts.forEach { it.opacity = 0.0 }
        newGameButton.isDisabled = true
        quitButton.isDisabled = true
    }

    /** True as soon as the end is shown completely, so it is never finished twice. */
    private var finished = false

    /**
     * Fills the scene with the result of the ended game and plays the animation of the end.
     * The scene has to be shown already, so the animation can be seen.
     * BGW does not always play an animation to its end. So a timer shows the end anyway a moment after the
     * animation should be over, and the buttons can always be clicked in the end.
     *
     * @param ranking The players who have arrived in El Dorado, the winner first.
     *
     * @throws IllegalArgumentException if [ranking] is empty.
     * @throws IllegalStateException if no game is running.
     */
    fun showResult(ranking: List<Player>) {
        require(ranking.isNotEmpty()) { "Ohne angekommenen Spieler gibt es keinen Sieger." }
        val state = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }.currentState
        val winner = ranking.first()

        storyLines[0].text = "${shortName(winner.name)} hat El Dorado erreicht"
        storyLines[1].text = storyEnding(ranking)
        val rankedColors = ranking.map { it.color }
        val others = state.players.filter { it.color !in rankedColors }
        for ((index, row) in rows.withIndex()) {
            when {
                index < ranking.size -> row.showArrived(index + 1, ranking[index])
                index < ranking.size + others.size -> row.showLost(others[index - ranking.size])
                else -> row.clear()
            }
        }

        // a new game can end here again, so everything starts from the beginning
        revealedParts.forEach { it.opacity = 0.0 }
        climber.visual = figureLoader.imageFor(winner.color)
        climber.posY = STAIRS_BOTTOM_Y.toDouble()
        newGameButton.isDisabled = true
        quitButton.isDisabled = true

        jungle.start()
        val rowCount = ranking.size + others.size
        val reveal = ParallelAnimation(revealAnimations(rowCount, ranking.size))
        reveal.onFinished = {
            showEnd(rowCount, ranking.size)
            playDust()
        }
        playAnimation(reveal)
        Timer(true).schedule(reveal.duration + SAFETY_DELAY) {
            BoardGameApplication.runOnGUIThread { showEnd(rowCount, ranking.size) }
        }
    }

    /**
     * Shows every part as it looks at the end of the animation and lets the buttons be clicked.
     * Calling it again does nothing.
     *
     * @param rowCount How many rows have a player.
     * @param arrivedCount How many of these players have arrived; the other rows are shown fainter.
     */
    private fun showEnd(rowCount: Int, arrivedCount: Int) {
        if (finished) return
        finished = true
        climber.opacity = 0.0
        halo.opacity = HALO_OPACITY
        (listOf(goldFigure, beams, subtitle, title) + ornament + storyLines).forEach { it.opacity = 1.0 }
        for (index in 0 until rowCount) {
            val opacity = if (index < arrivedCount) 1.0 else LOST_OPACITY
            rows[index].parts.forEach { it.opacity = opacity }
        }
        listOf(newGameButton, quitButton).forEach {
            it.opacity = 1.0
            it.isDisabled = false
        }
    }

    /**
     * Builds the animations of the end, all of them start at the same time and wait for their moment.
     * First the winner climbs the stairs and turns into gold, then the texts, the rows and the buttons appear.
     *
     * @param rowCount How many rows have a player.
     * @param arrivedCount How many of these players have arrived; the other rows are shown fainter.
     *
     * @return The animations that are played together.
     */
    private fun revealAnimations(rowCount: Int, arrivedCount: Int): List<Animation> {
        val parts = mutableListOf(
            fade(climber, 0, CLIMB_FADE, 1.0),
            later(
                CLIMB_START,
                MovementAnimation(
                    climber, fromX = climber.posX, toX = climber.posX, fromY = STAIRS_BOTTOM_Y, toY = FIGURE_DOOR_Y,
                    duration = CLIMB_TIME
                )
            ),
            later(GILDING_START, FadeAnimation(climber, 1.0, 0.0, GILDING_TIME)),
            fade(goldFigure, GILDING_START, GILDING_TIME, 1.0),
            fade(halo, GILDING_START, GLOW_TIME, HALO_OPACITY),
            fade(beams, GILDING_START, GLOW_TIME, 1.0),
            fade(subtitle, SUBTITLE_START, TEXT_TIME, 1.0),
            fade(title, TITLE_START, TITLE_TIME, 1.0)
        )
        (ornament + storyLines).forEach { parts += fade(it, STORY_START, TEXT_TIME, 1.0) }
        for (index in 0 until rowCount) {
            val opacity = if (index < arrivedCount) 1.0 else LOST_OPACITY
            rows[index].parts.forEach { parts += fade(it, ROWS_START + index * ROW_DELAY, TEXT_TIME, opacity) }
        }
        val buttonsStart = ROWS_START + rowCount * ROW_DELAY
        parts += fade(newGameButton, buttonsStart, TEXT_TIME, 1.0)
        parts += fade(quitButton, buttonsStart, TEXT_TIME, 1.0)
        return parts
    }

    /**
     * Lets the gold dust rise out of the door and fade, again and again.
     * Every grain starts a bit later, but one round of all grains always takes the same time.
     */
    private fun playDust() {
        val grains = dust.mapIndexed { index, grain ->
            val delay = index * DUST_TIME / (2 * dust.size)
            val rise = DUST_RISE + (index % 3) * DUST_RISE_STEP
            later(
                delay,
                ParallelAnimation(
                    MovementAnimation(grain, byX = 0, byY = -rise, duration = DUST_TIME - delay, persist = false),
                    FadeAnimation(grain, DUST_OPACITY, 0.0, DUST_TIME - delay, persist = false)
                )
            )
        }
        val round = ParallelAnimation(grains)
        round.onFinished = { playDust() }
        playAnimation(round)
    }

    /**
     * Shortens a long name, so it never runs into the next column.
     *
     * @param name The name of a player.
     *
     * @return The name, or its beginning with "…" if it is longer than [MAX_NAME_LENGTH] letters.
     */
    private fun shortName(name: String): String =
        if (name.length <= MAX_NAME_LENGTH) name else name.take(MAX_NAME_LENGTH - 1) + "…"

    /**
     * Tells why the winner has won, by comparing the winner with the second player of the ranking.
     *
     * @param ranking The arrived players, the winner first.
     *
     * @return The second line of the story.
     */
    private fun storyEnding(ranking: List<Player>): String {
        val winner = ranking.first()
        val second = ranking.getOrNull(1) ?: return "und ist als Einziger angekommen."
        val winnerHighest = winner.collectedBlockades.maxOfOrNull { it.number } ?: 0
        val secondHighest = second.collectedBlockades.maxOfOrNull { it.number } ?: 0
        return when {
            winner.collectedBlockades.size != second.collectedBlockades.size -> "und trägt die meisten Blockaden heim."
            winnerHighest != secondHighest -> "und besitzt die Blockade mit der höchsten Nummer."
            else -> "und ist als Erster angekommen."
        }
    }

    /**
     * One row of the ranking: the place, the figure, the name, the blockades and a fine line below.
     *
     * @param posY The upper side of the row.
     */
    private inner class ResultRow(posY: Int) {

        /** The place as a Roman numeral. */
        private val place = Label(
            posX = LEFT, posY = posY, width = 70, height = ROW_HEIGHT,
            font = Font(size = 34, color = CREAM, family = TITLE_FAMILY, fontWeight = Font.FontWeight.BOLD)
        )

        /** The figure in the color of the player, or a dark shadow if the player did not arrive. */
        private val figure = Label(posX = LEFT + 88, posY = posY + 6, width = 58, height = 58)

        /** The name of the player. */
        private val name = Label(
            posX = LEFT + 170, posY = posY, width = 240, height = ROW_HEIGHT, alignment = Alignment.CENTER_LEFT,
            font = Font(size = 34, color = CREAM, family = TITLE_FAMILY, fontWeight = Font.FontWeight.BOLD)
        )

        /** How many blockades the player has, or that the player is still in the jungle. */
        private val info = Label(
            posX = LEFT + 420, posY = posY, width = 210, height = ROW_HEIGHT, alignment = Alignment.CENTER_LEFT,
            font = Font(size = 30, color = CREAM, family = TEXT_FAMILY)
        )

        /** Round chips with the numbers of the collected blockades. */
        private val chips = List(MAX_BLOCKADES) { index ->
            Label(
                posX = LEFT + 630 + index * CHIP_STEP, posY = posY + 15, width = CHIP_SIZE, height = CHIP_SIZE,
                font = Font(size = 24, color = GOLD, family = TEXT_FAMILY),
                visual = ImageVisual("shop/stack_badge.png")
            )
        }

        /** The fine gold line below the row. */
        private val line = Label(
            posX = LEFT, posY = posY + ROW_HEIGHT + 10, width = 760, height = 1,
            visual = ColorVisual(LINE_COLOR).apply { transparency = LINE_TRANSPARENCY }
        )

        /** All parts of the row. */
        val parts: List<Label> = listOf(place, figure, name, info, line) + chips

        /**
         * Shows a player who has arrived in El Dorado, with the place and the blockades.
         *
         * @param rank The place of the player, 1 is the winner.
         * @param player The player of this row.
         */
        fun showArrived(rank: Int, player: Player) {
            place.text = ROMAN_NUMERALS[rank - 1]
            place.font = place.font.copy(color = if (rank == 1) GOLD else CREAM)
            name.font = name.font.copy(color = if (rank == 1) GOLD else CREAM)
            figure.visual = figureLoader.imageFor(player.color)
            name.text = shortName(player.name)
            val numbers = player.collectedBlockades.map { it.number }.sorted()
            info.text = when (numbers.size) {
                0 -> "keine Blockade"
                1 -> "1 Blockade"
                else -> "${numbers.size} Blockaden"
            }
            for ((index, chip) in chips.withIndex()) {
                chip.text = numbers.getOrNull(index)?.toString() ?: ""
                chip.isVisible = index < numbers.size
            }
            line.isVisible = true
        }

        /**
         * Shows a player who did not arrive: without a place and as a dark shadow.
         *
         * @param player The player of this row.
         */
        fun showLost(player: Player) {
            place.text = ""
            figure.visual = ImageVisual(FOLDER + "silhouette_figure.png")
            name.text = shortName(player.name)
            name.font = name.font.copy(color = CREAM)
            info.text = "noch im Dschungel"
            chips.forEach { it.isVisible = false }
            line.isVisible = true
        }

        /** Empties the row, it is not needed in this game. */
        fun clear() {
            place.text = ""
            name.text = ""
            info.text = ""
            figure.visual = ImageVisual(FOLDER + "silhouette_figure.png")
            chips.forEach { it.isVisible = false }
            line.isVisible = false
        }
    }

    /** The pictures, places, times and colors of the scene. */
    private companion object {
        const val GAME_BACKGROUND = "background/game_background.png"
        const val FOLDER = "end_game/"

        /** The fonts that [SopraApplication] loads. */
        const val TITLE_FAMILY = "Cinzel"
        const val TEXT_FAMILY = "Cormorant Garamond"
        const val STORY_FAMILY = "Cormorant Garamond Italic"

        val GOLD = Color(246, 212, 128)
        val CREAM = Color(240, 228, 204)
        val LINE_COLOR = Color(200, 158, 80)
        val DARK_TEXT = Color(52, 30, 6)
        const val LINE_TRANSPARENCY = 0.35

        /** The left side of all texts, and the places of the title, the story and the rows. */
        const val LEFT = 150
        const val SUBTITLE_X = 130
        const val SUBTITLE_Y = 100
        const val SUBTITLE_WIDTH = 560
        const val SUBTITLE_HEIGHT = 57
        const val TITLE_X = 110
        const val TITLE_Y = 126
        const val TITLE_WIDTH = 871
        const val TITLE_HEIGHT = 175
        const val ORNAMENT_Y = 292
        const val STORY_Y = 312
        const val STORY_STEP = 44
        const val ROWS_Y = 460
        const val ROW_STEP = 88
        const val ROW_HEIGHT = 70
        const val MAX_PLAYERS = 4
        const val MAX_BLOCKADES = 6
        const val MAX_NAME_LENGTH = 11
        const val CHIP_SIZE = 40
        const val CHIP_STEP = 46
        const val BUTTONS_Y = 850
        const val BUTTON_WIDTH = 320
        const val BUTTON_HEIGHT = 64
        const val BUTTON_GAP = 30
        val ROMAN_NUMERALS = listOf("I", "II", "III", "IV")

        /** The door of the temple in the background picture, and the stairs below it. */
        const val DOOR_X = 1745
        const val DOOR_Y = 372
        const val FIGURE_SIZE = 74
        const val FIGURE_DOOR_Y = 338
        const val STAIRS_BOTTOM_Y = 526
        const val HALO_SIZE = 340
        const val HALO_OPACITY = 0.9

        /** How long after the planned end of the animation the end is shown anyway, in milliseconds. */
        const val SAFETY_DELAY = 1000L
        const val BEAMS_X = 657
        const val BEAMS_WIDTH = 1263
        const val BEAMS_HEIGHT = 779

        /** The gold dust: where the grains start, how big they are and how they rise. */
        val DUST_POSITIONS = listOf(
            1700 to 380, 1760 to 360, 1730 to 400, 1790 to 390, 1680 to 350, 1745 to 330,
            1810 to 370, 1715 to 420, 1770 to 410, 1660 to 400, 1830 to 345, 1750 to 395
        )
        const val DUST_SIZE = 36
        const val DUST_RISE = 200
        const val DUST_RISE_STEP = 60
        const val DUST_OPACITY = 0.9
        const val DUST_TIME = 6000

        /** When the parts appear and how long it takes, in milliseconds. */
        const val CLIMB_FADE = 500
        const val CLIMB_START = 300
        const val CLIMB_TIME = 2000
        const val GILDING_START = 2300
        const val GILDING_TIME = 800
        const val GLOW_TIME = 1200
        const val SUBTITLE_START = 2800
        const val TITLE_START = 3100
        const val TITLE_TIME = 900
        const val STORY_START = 3600
        const val TEXT_TIME = 600
        const val ROWS_START = 3900
        const val ROW_DELAY = 250
        const val LOST_OPACITY = 0.6

        /**
         * Makes a picture from the resources that can be animated.
         *
         * @param file The picture file in the end_game folder, or a path with a folder.
         * @param posX The left side of the picture.
         * @param posY The upper side of the picture.
         * @param width The width of the picture.
         * @param height The height of the picture.
         *
         * @return The picture as a label.
         */
        fun picture(file: String, posX: Int, posY: Int, width: Int, height: Int): Label = Label(
            posX = posX, posY = posY, width = width, height = height,
            visual = ImageVisual(if ('/' in file) file else FOLDER + file)
        )

        /**
         * Fades [view] in to [opacity], starting after [start] milliseconds.
         *
         * @return The animation.
         */
        fun fade(view: ComponentView, start: Int, duration: Int, opacity: Double): Animation =
            later(start, FadeAnimation(view, 0.0, opacity, duration))

        /**
         * Starts [animation] after [start] milliseconds.
         *
         * @return The animation, with a pause before it if [start] is not 0.
         */
        fun later(start: Int, animation: Animation): Animation =
            if (start > 0) SequentialAnimation(DelayAnimation(start), animation) else animation
    }
}
