package gui

import entity.Blockade
import entity.Card
import entity.FigureId
import entity.HexPosition
import gui.components.ActionCardController
import gui.components.AmbienceController
import gui.components.BlockadeController
import gui.components.BoardController
import gui.components.CardRemovalController
import gui.components.DeckOverviewController
import gui.components.ExpeditionTableauController
import gui.components.FigureController
import gui.components.FreeCardController
import gui.components.HandController
import gui.components.NativeMoveController
import gui.components.ShopPaneController
import gui.components.Track
import service.Refreshable
import service.RootService
import tools.aqua.bgw.components.gamecomponentviews.HexagonView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.BoardGameScene
import tools.aqua.bgw.core.Color
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual

/**
 * Game scene that shows the selected track in [StartNewGameScene] from the rule book as hexagons.
 *
 * Players can move their figures to adjacent fields.
 * The active player's hand and card collections are arranged around an expedition tableau.
 *
 * Each field has a short code. The letter identifies the field type.
 * For terrain fields, the number indicates its strength.
 * For start fields, the number identifies the start position.
 * J is jungle, W is river, V is village, R is rubble, C is a base camp and M is a mountain.
 * S1 to S4 are the numbered start fields, Z is a goal field and E is a part of the golden city El Dorado.
 * The three goal fields are golden jungle fields: they need a machete, and a figure that enters one goes straight
 * to El Dorado. El Dorado itself can not be entered like a field.
 *
 * The field data was checked field by field against pictures of the real boards.
 *
 * The scene itself only creates the controllers, adds their components and passes the refreshes of the
 * service on to them. The work is done by the [BoardController], [FigureController], [BlockadeController],
 * [HandController], [ShopPaneController], [ExpeditionTableauController], [DeckOverviewController]
 * and [AmbienceController].
 *
 * @property rootService Provides access to the current game and its actions.
 */
class GameScene(private val rootService: RootService) : BoardGameScene(), Refreshable {

    /** The field codes of the displayed track, indexed by their offset coordinates. */
    internal var boardFields: Map<HexPosition, String> = emptyMap()
        private set

    /** The hexagons of the displayed track. They lie in a pane, not directly in the scene. */
    internal val fieldViews: List<HexagonView> get() = boardController.fieldViews

    /** The grid positions of the displayed start fields, in numerical order from S1 to S4. */
    internal var numberedStartPositions: List<HexPosition> = emptyList()
        private set

    /** Holds the fields, so a new track stays at the same layer of the scene. */
    private val boardPane = Pane<HexagonView>(posX = 0, posY = 0, width = 1920, height = 1080)

    /** Builds the track and knows where every field and board lies on the screen. */
    private val boardController = BoardController(rootService)

    /**
     * The board of each field of the displayed track, for the service: it decides which move crosses a blockade.
     * The boards are counted along the track with the start board as 0.
     */
    internal val boardTiles: Map<HexPosition, Int> get() = boardController.tileOfField.toMap()

    /** How many blockades the displayed track needs. */
    internal val blockadeCount: Int get() = boardController.blockadePlaces.size

    /** The strip boards of the displayed track. There is no blockade behind them. */
    internal val stripTiles: Set<Int> get() = boardController.stripTiles

    /** Shows an error from the service, for example when no game is running. */
    val errorLabel = Label(
        posX = 1920/2 - 140,
        posY = 940,
        width = 280,
        height = 60,
        text = "",
        isWrapText = true,
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 18, color = Color(240, 90, 70))
    )

    /** The selectable hand cards below the tableau. */
    private val handController = HandController(rootService, this, errorLabel)

    /** The window in which the transmitter takes a free card from the shop. */
    private val freeCardController = FreeCardController(rootService)

    /** The window that opens when an action card lets the player remove cards. */
    private val cardRemovalController = CardRemovalController(rootService)

    /** The figures on the track. */
    private val figureController = FigureController(
        rootService, this, boardController, handController, errorLabel, ::onFigureSelected
    )

    /** The blockades on the track and the counters of the collected blockades. */
    private val blockadeController = BlockadeController(
        rootService, this, boardController, figureController, handController, errorLabel
    )

    /** Lets the player choose a field or a blockade for the native. */
    private val nativeMoveController =
        NativeMoveController(rootService, boardController, blockadeController, figureController, errorLabel)

    /** The button that plays a selected purple card. */
    private val actionCardController =
        ActionCardController(rootService, handController, errorLabel, nativeMoveController, freeCardController::open)

    /** The jungle pictures behind the board and the music. */
    private val ambienceController = AmbienceController(this)

    /** Exits the application when the player chooses to quit from the settings menu. */
    internal var onQuitRequested: (() -> Unit)? = null

    /** The modal settings shown on top of the existing game components. */
    private val settingsMenu by lazy {
        SettingsMenu(this, ambienceController.music, onQuit = { onQuitRequested?.invoke() })
    }

    /** The gear in the upper-right corner of the game scene. */
    private val settingsButton = Button(
        posX = 1840,
        posY = 20,
        width = 68,
        height = 68,
        visual = ImageVisual(SETTINGS_GEAR_FILE)
    ).apply {
        onMouseClicked = { settingsMenu.open() }
    }

    /** The shop with its button to open it and its dark backdrop. */
    val shopPaneController = ShopPaneController(
        rootService, canOpen = ::canOpenShop, onPiecesVisible = ::showPiecesBehindShop
    )

    /** The complete, read-only overview opened from the draw or discard stack. */
    private val deckOverviewController = DeckOverviewController(rootService) { !shopPaneController.isVisible }

    /** The tableau and the clickable draw and discard stacks. */
    private val tableauController = ExpeditionTableauController(rootService, deckOverviewController::open)

    /** Button that ends the turn of the current player, placed right of the hand cards. */
    private val endTurnButton = Button(
        posX = 1920/2 - 140,
        posY = 1000,
        width = 280,
        height = 65,
        text = "Zug beenden",
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 28, color = GuiConstants.GOLD),
        visual = ImageVisual(GuiConstants.BUTTON_FILE)
    ).apply {
        onMouseClicked = {
            if (!deckOverviewController.isVisible) {
                errorLabel.text = ""
                try {
                    rootService.gameService.endTurn()
                } catch (e: IllegalStateException) {
                    errorLabel.text = e.message ?: "Der Zug konnte nicht beendet werden."
                }
                shopPaneController.forgetPayment()
            }
        }
    }

    /**
     * Sets the background, builds the board and adds everything to the scene.
     * The title and the decoration are part of the background picture.
     * The moving jungle pictures are added first, so they stay behind the board.
     * The figures and blockades are added when a game starts, so they lie on top of the board.
     * The animations and the music start when the first game starts.
     */
    init {
        background = ImageVisual(BACKGROUND_FILE)
        boardController.onFieldClicked = { target ->
            if (!deckOverviewController.isVisible && !nativeMoveController.chooseField(target)) {
                figureController.moveSelectedFigure(target)
            }
        }
        // a default board, until another track is chosen in the start menu
        showTrack(Track.GOLDEN_HILLS)

        addComponents(ambienceController.backgroundPictures)
        addComponents(boardPane)
        addComponents(errorLabel, endTurnButton, settingsButton)
        addComponents(shopPaneController.openButton, shopPaneController.backdrop, shopPaneController)
        addComponents(tableauController.components)
        addComponents(actionCardController.playButton)
        addComponents(handController.components)
        addComponents(deckOverviewController.component)
        addComponents(freeCardController.component, cardRemovalController.component)
        rootService.gameService.addRefreshable(this)
    }

    /**
     * Shows the blockades, recreates the displayed tokens and shows the cards of the starting player
     * when a new game starts. The first game also starts the music and the jungle animations.
     */
    override fun refreshAfterStartGame() {
        cardRemovalController.refresh()
        freeCardController.close()
        deckOverviewController.close()
        figureController.reset()
        // a new game starts with the shop closed and all pieces visible
        shopPaneController.close()
        updateBoardPositions()
        blockadeController.showBlockades()
        blockadeController.showCounts()
        figureController.showFigures()
        refreshPlayerCards()
        ambienceController.onGameStarted()
    }

    /**
     * Takes the cleared blockade off the board, closes its gap so that the two boards touch each other,
     * and shows the new number of blockades of its player.
     * The figure stays selected, so the player can go on with another card.
     *
     * @param blockade The blockade that was cleared.
     */
    override fun refreshAfterBlockadeCleared(blockade: Blockade) {
        blockadeController.hide(blockade)
        updateBoardPositions()
        blockadeController.updateCounts()
    }

    /** Refreshes the shown card collections after play or permanent removal. */
    override fun refreshAfterCardPlayed() {
        refreshPlayerCards()
        cardRemovalController.refresh()
    }

    /**
     * Lets the player choose cards to remove, if the played card allows it.
     *
     * @param card The action card that was played.
     * @param drawnCards The cards it has drawn.
     */
    override fun refreshAfterActionCardPlayed(card: Card, drawnCards: List<Card>) {
        cardRemovalController.open(card, drawnCards)
    }

    /** Resets the figure selection and shows the cards of the next player after the turn was ended. */
    override fun refreshAfterEndTurn() {
        deckOverviewController.close()
        figureController.clearSelection()
        refreshPlayerCards()
        if (shopPaneController.isVisible) shopPaneController.close()
    }

    /**
     * Clears the selection and updates or removes the moved figure's token according to the new game state.
     *
     * @param figure The identity of the figure whose position changed.
     */
    override fun refreshAfterFigureMoved(figure: FigureId) {
        figureController.onFigureMoved(figure)
        refreshHandHighlight()
    }

    /** Refreshes the card collections and updates the hand and coins in an open market. */
    override fun refreshAfterCardSold() {
        refreshPlayerCards()
        if (shopPaneController.isVisible) shopPaneController.onCardSold()
    }

    /** Shows the purchased card in the discard pile and updates an open market. */
    override fun refreshAfterCardBought() {
        refreshPlayerCards()
        if (shopPaneController.isVisible) shopPaneController.onCardBought()
    }

    /**
     * Shows the stack that came from the supply sliding down into the market, while the shop is open.
     *
     * @param supplyIndex The place in the supply where the stack lay before.
     * @param marketIndex The place in the market where the stack lies now.
     */
    override fun refreshAfterSupplyStackMoved(supplyIndex: Int, marketIndex: Int) {
        shopPaneController.onSupplyStackMoved(supplyIndex, marketIndex)
    }

    /** Shows or hides the played card in the tableau when its remaining strength changes. */
    override fun refreshAfterRemainingStrengthChanged() {
        tableauController.refreshActiveCard()
    }

    /**
     * Moves the boards and then everything that lies on them. The order matters:
     * the figures and the blockades ask the board where their field lies now.
     */
    private fun updateBoardPositions() {
        boardController.updateBoardPositions()
        figureController.positionAll()
        blockadeController.positionAll()
    }

    /**
     * Hides or shows the figures, the hand cards and the tableau. They lie on top of the shop,
     * so they are hidden while the shop is open; the hand cards are shown inside the shop then.
     *
     * @param visible True when the shop is closed and the pieces are shown again.
     */
    private fun showPiecesBehindShop(visible: Boolean) {
        figureController.setVisible(visible)
        handController.setVisible(visible)
        tableauController.setVisible(visible)
    }

    /** Updates everything that depends on the selected figure. */
    private fun onFigureSelected() {
        refreshHandHighlight()
        nativeMoveController.refresh()
    }

    /** Updates all card views from the active player's current collections. */
    private fun refreshPlayerCards() {
        handController.showCards()
        refreshHandHighlight()
        tableauController.refresh()
        deckOverviewController.refresh()
    }

    /** Replaces the displayed board with the board of [track]. */
    internal fun showTrack(track: Track) {
        boardFields = boardController.createBoard(track)
        numberedStartPositions = boardFields.entries
            .filter { it.value.startsWith("S") }
            .sortedBy { it.value.drop(1).toInt() }
            .map { it.key }
        boardPane.clear()
        boardController.fieldViews.forEach { boardPane.add(it) }
    }

    /** Updates the hand's movement highlights for the selected figure or all active figures. */
    private fun refreshHandHighlight() {
        val playableCards = rootService.movementService.getPlayableCards(figureController.selectedFigure)
        handController.highlightPlayableCards(playableCards)
    }

    /** Returns whether the shop can open without covering the deck overview. */
    private fun canOpenShop(): Boolean = !deckOverviewController.isVisible

    private companion object {
        const val BACKGROUND_FILE = "background/game_background.png"
        const val SETTINGS_GEAR_FILE = "settings/settings_gear.png"
    }
}
