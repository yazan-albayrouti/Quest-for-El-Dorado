package gui

import entity.PlayerColor
import gui.components.ExclusiveButtonGroup
import gui.components.Track
import service.Refreshable
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.components.uicomponents.TextField
import tools.aqua.bgw.core.Alignment
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.core.MenuScene
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ColorVisual
import tools.aqua.bgw.visual.ImageVisual
import kotlin.collections.forEachIndexed

/**
 * Presents the local player configuration and submits the selected colors in turn order.
 *
 * @param app The main [SopraApplication] containing all other scenes.
 */
class StartNewGameScene(
    private val app: SopraApplication
): MenuScene(1920, 1080, background = ImageVisual("menu_background.jpg")), Refreshable {

    val MENU_BUTTON = ImageVisual("menu_button.png")
    val TEXT_COLOR = Color(228, 173, 63)

    // Colors of the figures/players
    val RED = ColorVisual(Color(231, 76, 70))
    val BLUE = ColorVisual(Color(46, 144, 224))
    val YELLOW = ColorVisual(Color(235, 187, 60))
    val WHITE = ColorVisual(Color(224, 225, 221))

    /** The track the game is going to be played on */
    private var selectedTrack = Track.entries.first()

    private val allColors = PlayerColor.entries.toList()
    private val selectedColors = mutableListOf(
        PlayerColor.RED,
        PlayerColor.BLUE,
        PlayerColor.YELLOW,
        PlayerColor.WHITE
    )

    private val colorVisuals = mapOf(
        PlayerColor.RED to RED,
        PlayerColor.BLUE to BLUE,
        PlayerColor.YELLOW to YELLOW,
        PlayerColor.WHITE to WHITE
    )


    val configurePlayerLabel : Label =
        Label(
            posX = 130,
            posY = 60,
            width=640,
            height = 100,
            text = "Spieler konfigurieren",
            font= Font(size=48, color= Color.WHITE),
            alignment = Alignment.CENTER_LEFT
        )

    val configureLayoutLabel : Label =
        Label(
            posX = 1920/2 + 130,
            posY = 60,
            width=640,
            height = 100,
            text = "Layout konfigurieren",
            font= Font(size=48, color= Color.WHITE),
            alignment = Alignment.CENTER_LEFT
        )

    /**
     * Shows an error message when the game can't be started,
     * for example when two faculties have the same name.
     */
    val errorLabel: Label =
        Label(
            posX = 1920/2 - 500,
            posY = 820,
            width = 1000,
            height = 60,
            text = "",
            font = Font(fontWeight = Font.FontWeight.BOLD, size = 28, color = Color.RED),
            alignment = Alignment.CENTER
        )

    /** Submits the selected players and displayed track to the game service, then opens the board. */
    val startButton: Button =
        Button(
            posX=1920/2 - 200,
            posY=900,
            width=400,
            height=150,
            text="Start",
            font = Font(fontWeight = Font.FontWeight.BOLD, size=72, color = TEXT_COLOR),
            visual = MENU_BUTTON
        ).apply {
            onMouseClicked = {
                errorLabel.text = ""
                try {
                    val playerCount = playerCountSelection.selectedIndex + 2
                    val scene = app.gameScene
                    scene.showTrack(selectedTrack)
                    app.rootService.gameService.startGame(
                        playerColors = selectedColors.take(playerCount),
                        boardFields = scene.boardFields,
                        startPositions = scene.numberedStartPositions,
                        blockadeCount = scene.blockadeCount,
                        boardTiles = scene.boardTiles,
                        stripTiles = scene.stripTiles,
                        playerNames = allNameFields.take(playerCount).map { it.text }
                    )
                    app.showGameScene(scene)
                    app.hideMenuScene(0)
                } catch (e: IllegalArgumentException) {
                    errorLabel.text = e.message ?: "Das Spiel konnte nicht gestartet werden."
                }
            }
        }

    val randomizeButton: Button =
        Button(
            posX=370 - 150,
            posY=850,
            width=300,
            height=100,
            text="Randomize",
            font = Font(fontWeight = Font.FontWeight.BOLD, size=36, color = Color(228, 173, 63)),
            visual = MENU_BUTTON
        ).apply {
            onMouseClicked = {
                val playerCount = playerCountSelection.selectedIndex + 2

                val randomizedPlayers = allNameFields
                    .take(playerCount)
                    .mapIndexed { index, field ->
                        field.text to selectedColors[index]
                    }
                    .shuffled()

                randomizedPlayers.forEachIndexed { index, (name, color) ->
                    allNameFields[index].text = name
                    selectedColors[index] = color
                }

                refreshColorSelection()
            }
        }

    val firstNameTextField: TextField =
        TextField(
            posX = 120,
            posY= 400,
            width=250,
            height = 50,
            font= Font(fontWeight = Font.FontWeight.BOLD, size=24, color = Color.BLACK),
            text = "Player 1",
            visual = RED
        )
    val secondNameTextField: TextField =
        TextField(
            posX = 120,
            posY= 500,
            width=250,
            height = 50,
            font= Font(fontWeight = Font.FontWeight.BOLD, size=24, color = Color.BLACK),
            text = "Player 2",
            visual = BLUE
        )
    val thirdNameTextField: TextField =
        TextField(
            posX = 120,
            posY= 600,
            width=250,
            height = 50,
            font= Font(fontWeight = Font.FontWeight.BOLD, size=24, color = Color.BLACK),
            text = "Player 3",
            visual = YELLOW
        )
    val fourthNameTextField: TextField =
        TextField(
            posX = 120,
            posY= 700,
            width=250,
            height = 50,
            font= Font(fontWeight = Font.FontWeight.BOLD, size=24, color = Color.BLACK),
            text = "Player 4",
            visual = WHITE
        )

    private val playerCountSelection = ExclusiveButtonGroup(
        posX=120,
        posY=250,
        width=475,
        height = 125,
        buttonSize = 125,
        spacing = 25,
        buttonCount = 3,
        initialSelectedIndex = 0
    )

    private val trackButtons: List<Button> = Track.entries.mapIndexed { index, track ->
        Button(
            posX = 1920 / 2 + 130,
            posY = 200 + index * 75,
            width = 640,
            height = 70,
            text = track.displayName,
            font = Font(fontWeight = Font.FontWeight.BOLD, size = 32, color = TEXT_COLOR),
            visual = MENU_BUTTON
        ).apply {
            onMouseClicked = {
                selectedTrack = track
                refreshTrackSelection()
            }
        }
    }


    private val colorSquares: List<List<Label>> =
        allNameFields.indices.map { playerIndex ->
            allColors.mapIndexed { colorIndex, color ->
                Label(
                    posX = 390 + colorIndex * 64,
                    posY = 400 + playerIndex * 100,
                    width = 50,
                    height = 50,
                    text = "",
                    visual = colorVisuals.getValue(color)
                ).apply {
                    onMouseClicked = {
                        selectedColors[playerIndex] = color
                        refreshColorSelection()
                    }
                }
            }
        }

    init {
        playerCountSelection.onSelectionChanged = {
            refreshColorSelection()
        }

        allNameFields.forEachIndexed { index, field ->
            field.isVisible = index < 2
        }

        refreshColorSelection()
        refreshTrackSelection()

        addComponents(
            startButton,
            errorLabel,
            configurePlayerLabel,
            configureLayoutLabel,
            randomizeButton,
            firstNameTextField,
            secondNameTextField,
            thirdNameTextField,
            fourthNameTextField,
            playerCountSelection,
            *colorSquares.flatten().toTypedArray(),
            *trackButtons.toTypedArray()
        )
    }

    private val allNameFields
        get() = listOf(
            firstNameTextField,
            secondNameTextField,
            thirdNameTextField,
            fourthNameTextField
        )


    private fun refreshColorSelection() {
        val playerCount = playerCountSelection.selectedIndex + 2

        allNameFields.forEachIndexed { index, field ->
            field.isVisible = index < playerCount
            field.visual = colorVisuals.getValue(selectedColors[index])
        }

        colorSquares.forEachIndexed { playerIndex, squares ->
            squares.forEachIndexed { colorIndex, square ->
                square.isVisible = playerIndex < playerCount


                square.scale =
                    if (allColors[colorIndex] == selectedColors[playerIndex]) 1.12 else 1.0
            }
        }
    }

    /** Highlights the button of the selected track. */
    private fun refreshTrackSelection() {
        trackButtons.forEachIndexed { index, button ->
            val selected = Track.entries[index] == selectedTrack
            button.scale = if (selected) 1.08 else 1.0
            button.opacity = if (selected) 1.0 else 0.9
        }
    }
}
