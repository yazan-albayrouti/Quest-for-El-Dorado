package gui.components

import entity.Card
import entity.Player
import entity.PlayerColor
import gui.CardImageLoader
import gui.CardInfoPanel
import gui.GuiConstants.CARD_HEIGHT
import gui.GuiConstants.CARD_WIDTH
import gui.GuiConstants.GOLD
import gui.GuiConstants.HAND_AREA_X
import gui.GuiConstants.HAND_AREA_Y
import gui.GuiConstants.STACK_BUTTON_CENTER_OFFSET
import gui.GuiConstants.STACK_BUTTON_WIDTH
import gui.GuiConstants.TABLEAU_CENTER_X
import gui.CardSounds
import gui.displayName
import gui.toPositiveAngle
import service.RootService
import tools.aqua.bgw.animation.FadeAnimation
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.core.BoardGameScene
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.util.Font
import tools.aqua.bgw.visual.ImageVisual
import kotlin.math.abs
import kotlin.math.sin

/**
 * Renders the active player's hand below the tableau and handles hover and selection for card payments.
 * A purple hand card also shows its description above the fan.
 *
 * @param rootService Provides access to the current game.
 * @param scene The scene that plays the fade-in of the description.
 * @param errorLabel The label of the scene that shows errors; a click on a hand card clears it.
 */
class HandController(
    private val rootService: RootService,
    private val scene: BoardGameScene,
    private val errorLabel: Label,
) {

    /** Shows the hand cards of the current player face up, spread out like a fan. */
    private val handCards = Pane<CardView>(
        posX = HAND_AREA_X,
        posY = HAND_AREA_Y,
        width = FAN_WIDTH,
        height = FAN_HEIGHT
    ).apply { isVisible = false }

    /** Caption below the hand cards. */
    private val handLabel = Label(
        posX = TABLEAU_CENTER_X - CAPTION_LABEL_OFFSET - CAPTION_LABEL_WIDTH,
        posY = CAPTION_Y,
        width = CAPTION_LABEL_WIDTH,
        height = CAPTION_HEIGHT,
        text = "Handkarten",
        font = Font(size = CAPTION_FONT_SIZE, color = GOLD, family = "Georgia", fontWeight = Font.FontWeight.BOLD)
    ).apply { isVisible = false }

    /** Indicates the active player's color. */
    private val playerColorIndicator = Label(
        posX = TABLEAU_CENTER_X - COLOR_INDICATOR_SIZE / 2,
        posY = CAPTION_Y,
        width = COLOR_INDICATOR_SIZE,
        height = COLOR_INDICATOR_SIZE
    ).apply { isVisible = false }

    /** Displays the active player below the hand cards. */
    private val playerLabel = Label(
        posX = TABLEAU_CENTER_X + CAPTION_LABEL_OFFSET,
        posY = CAPTION_Y,
        width = CAPTION_LABEL_WIDTH,
        height = CAPTION_HEIGHT,
        font = handLabel.font
    ).apply { isVisible = false }

    /** Description of the purple hand card under the mouse. */
    private val infoPanel = CardInfoPanel()

    /** True while [infoPanel] fades in. */
    private var infoFading = false

    /** The hand fan, captions, color indicator and card description added to the game scene. */
    val components: List<ComponentView> =
        listOf(handCards, handLabel, playerColorIndicator, playerLabel, infoPanel)

    /** Loads the pictures of the cards. */
    private val cardImageLoader = CardImageLoader()

    /** Selected views and their corresponding hand cards, including separate copies of equal cards. */
    val selectedCards = mutableMapOf<CardView, Card>()

    /** The selected hand cards in the order of the map, ready to be given to the service. */
    val selectedHandCards: List<Card> get() = selectedCards.values.toList()

    /** Called whenever the selected cards or the visibility of the hand change. */
    var onSelectionChanged: () -> Unit = {}

    /** True while the hand is shown. */
    val isVisible: Boolean get() = handCards.isVisible

    /** The player whose hand is currently shown. */
    private var displayedPlayer: Player? = null

    /** Maps the existing views to their hand card instances in display order. */
    private val displayedCards = mutableMapOf<CardView, Card>()

    /** The resting height and turn of every card in the fan, so a card can go back to its place. */
    private val cardRestPlaces = mutableMapOf<CardView, Pair<Double, Double>>()

    /**
     * Shows the hand cards of the current player face up below the tableau.
     * Only the current player's cards are shown, so the other hands stay hidden.
     * Spacing and rotation adapt to the number of cards so the fan fits below the tableau.
     * A change of player or hand instances rebuilds the fan and clears the old selection.
     */
    fun showCards() {
        val game = rootService.currentGame ?: return
        val player = game.currentState.currentPlayer

        infoPanel.hide()
        if (displayedPlayer === player && isSameHand(player.cards)) return
        displayedPlayer = player

        playerLabel.text = player.displayName()

        playerColorIndicator.visual = ImageVisual(
            ribbonFile(player.color),
            COLOR_INDICATOR_CROP_SIZE,
            COLOR_INDICATOR_CROP_SIZE,
            COLOR_INDICATOR_CROP_X,
            COLOR_INDICATOR_CROP_Y
        )
        handCards.clear()
        displayedCards.clear()
        cardRestPlaces.clear()
        selectedCards.clear()
        val count = player.cards.size
        // with many cards they move closer together, so the fan stays on the tray
        val spacing = if (count > 1) minOf(CARD_SPACING, maxFanTravel / (count - 1)) else 0.0
        // they also turn and sink less from card to card, so the outer cards never lie too flat
        val bend = if (count > 1) minOf(1.0, (FULL_BEND_CARDS - 1.0) / (count - 1)) else 1.0
        for ((index, card) in player.cards.withIndex()) {
            val offset = index - (count - 1) / 2.0
            val cardView = CardView(
                posX = FAN_WIDTH / 2.0 + offset * spacing - HAND_CARD_WIDTH / 2.0,
                posY = FAN_TOP + abs(offset) * FAN_DROP * bend,
                width = HAND_CARD_WIDTH,
                height = HAND_CARD_HEIGHT,
                front = cardImageLoader.frontImageFor(card.type),
                back = cardImageLoader.backImage
            )
            // a new CardView shows its back side by default, hand cards must be face up
            cardView.showFront()
            val angle = offset * FAN_ANGLE * bend
            // BGW draws negative angles wrong, so the same turn is given as a positive angle, 352 instead of -8
            cardView.rotation = angle.toPositiveAngle()
            liftOnHover(cardView, card, angle)
            cardView.onMouseClicked = { event ->
                if (event.button == MouseButtonType.LEFT_BUTTON) selectCard(card, cardView)
            }
            displayedCards[cardView] = card
            handCards.add(cardView)
        }
        onSelectionChanged()
    }

    /**
     * Changes the opacity of the current card views while keeping their selection and pose.
     *
     * @param playableCards The hand card instances that can be used to move a figure.
     */
    fun highlightPlayableCards(playableCards: List<Card>) {
        for ((view, card) in displayedCards) {
            view.opacity = if (playableCards.any { it === card }) PLAYABLE_CARD_OPACITY else OTHER_CARD_OPACITY
        }
    }

    /**
     * Checks whether the same hand card instances are still displayed in the same order.
     *
     * @param cards The active player's current hand.
     * @return True if the existing card views still represent the hand.
     */
    private fun isSameHand(cards: List<Card>): Boolean =
        displayedCards.size == cards.size && displayedCards.values.zip(cards).all { (viewCard, handCard) ->
            viewCard === handCard
        }

    /**
     * Shows or hides the fan, captions and color indicator together when the market changes visibility.
     *
     * @param visible True when the shop is closed and the hand is shown again.
     */
    fun setVisible(visible: Boolean) {
        if (!visible) infoPanel.hide()
        val show = visible && rootService.currentGame != null
        components.forEach { it.isVisible = show }
        onSelectionChanged()
    }

    /**
     * Lets [cardView] move up and turn straight while the mouse is over it, so it is easy to look at.
     * A selected card stays up when the mouse leaves it.
     *
     * @param cardView The hand card that reacts to the mouse.
     * @param card The card of the view.
     * @param angle The turn of the card in the fan in degrees, negative for cards on the left.
     */
    private fun liftOnHover(cardView: CardView, card: Card, angle: Double) {
        val restY = cardView.posY
        val restRotation = angle.toPositiveAngle()
        cardRestPlaces[cardView] = Pair(restY, restRotation)
        cardView.onMouseEntered = {
            cardView.posY = restY - HOVER_LIFT
            cardView.rotation = (angle * HOVER_TURN).toPositiveAngle()
            showInfo(card, cardView)
        }
        cardView.onMouseExited = {
            infoPanel.hide()
            if (cardView !in selectedCards) {
                cardView.posY = restY
                cardView.rotation = restRotation
            }
        }
    }

    /**
     * Shows the description of a purple hand card above the card. Other cards show nothing.
     *
     * @param card The hand card under the mouse.
     * @param cardView The view of that card in the fan.
     */
    private fun showInfo(card: Card, cardView: CardView) {
        val info = rootService.cardInfoService.describe(card) ?: return infoPanel.hide()
        val center = HAND_AREA_X + cardView.posX + HAND_CARD_WIDTH / 2.0
        val x = (center - CardInfoPanel.WIDTH / 2)
            .coerceIn(INFO_MARGIN, scene.width - CardInfoPanel.WIDTH - INFO_MARGIN)
        val y = HAND_AREA_Y + cardView.posY - CardInfoPanel.HEIGHT - INFO_GAP
        // figures and blockades are added after the hand, so the panel has to be brought to the front
        infoPanel.toFront()
        infoPanel.show(info, cardImageLoader.frontImageFor(card.type), x, y)
        // BGW cannot start a second animation on the same component
        if (!infoFading) {
            infoFading = true
            infoPanel.opacity = 0.0
            scene.playAnimation(
                FadeAnimation(infoPanel, 0.0, 1.0, INFO_FADE_DURATION).apply {
                    onFinished = {
                        infoFading = false
                        infoPanel.opacity = 1.0
                    }
                }
            )
        }
    }

    /**
     * Toggles a hand card independently of the other selected cards.
     * Selected cards stay lifted and enlarged in the fan.
     * Every click plays the sound of the card color.
     *
     * @param card The clicked hand card.
     * @param cardView The view of the clicked card in the fan.
     */
    private fun selectCard(card: Card, cardView: CardView) {
        errorLabel.text = ""
        CardSounds.play(card)
        val (restY, restRotation) = cardRestPlaces.getValue(cardView)
        if (selectedCards.remove(cardView) != null) {
            cardView.scaleX = 1.0
            cardView.scaleY = 1.0
            cardView.posY = restY
            cardView.rotation = restRotation
            onSelectionChanged()
            return
        }

        selectedCards[cardView] = card
        cardView.posY = restY - HOVER_LIFT
        cardView.scaleX = SELECTED_CARD_SCALE
        cardView.scaleY = SELECTED_CARD_SCALE
        // the description would cover the button that plays the card
        infoPanel.hide()
        onSelectionChanged()
    }

    /**
     * Returns the ribbon image of the given player color.
     *
     * @param color The color of the player.
     * @return The corresponding ribbon file name.
     */
    private fun ribbonFile(color: PlayerColor): String = when (color) {
        PlayerColor.BLUE -> "hand_ribbon_blue.png"
        PlayerColor.RED -> "hand_ribbon_red.png"
        PlayerColor.WHITE -> "hand_ribbon_white.png"
        PlayerColor.YELLOW -> "hand_ribbon_yellow.png"
    }

    private companion object {
        /** Opacity of a card that can be used to move a figure. */
        const val PLAYABLE_CARD_OPACITY = 1.0

        /** Opacity of a card that is currently unavailable for movement. */
        const val OTHER_CARD_OPACITY = 0.80

        const val CAPTION_Y = 1060
        const val CAPTION_HEIGHT = 20
        const val CAPTION_LABEL_WIDTH = 150
        const val CAPTION_FONT_SIZE = 19
        const val CAPTION_INDICATOR_GAP = 10
        const val COLOR_INDICATOR_SIZE = CAPTION_HEIGHT
        const val CAPTION_LABEL_OFFSET = COLOR_INDICATOR_SIZE / 2 + CAPTION_INDICATOR_GAP
        const val COLOR_INDICATOR_CROP_SIZE = 62
        const val COLOR_INDICATOR_CROP_X = 70
        const val COLOR_INDICATOR_CROP_Y = 28

        /** The hand fan fits in the lower strip underneath the tableau artwork. */
        const val FAN_WIDTH = (TABLEAU_CENTER_X - HAND_AREA_X) * 2
        const val FAN_HEIGHT = CAPTION_Y - HAND_AREA_Y
        const val HAND_CARD_WIDTH = CARD_WIDTH * 77 / 100
        const val HAND_CARD_HEIGHT = CARD_HEIGHT * 77 / 100
        const val FAN_TOP = 0.0
        const val CARD_SPACING = 73.0

        /** How much each card turns and sinks for every step away from the middle of the fan. */
        const val FAN_ANGLE = 0.8
        const val FAN_DROP = 0.15

        /** Up to this number of cards every card turns by the full angle. */
        const val FULL_BEND_CARDS = 5

        /** How far a card moves up under the mouse and how much of its turn is left. */
        const val HOVER_LIFT = 4.0
        const val HOVER_TURN = 0.3

        /** How much bigger the selected hand card is shown. */
        const val SELECTED_CARD_SCALE = 1.04

        /** Gap to the card, margin to the screen edge and fade-in time of the description. */
        const val INFO_GAP = 16.0
        const val INFO_MARGIN = 10.0
        const val INFO_FADE_DURATION = 180

        /**
         * The outer card centers may travel only within the gap between the stack buttons.
         * Reserve space for the projected width of a rotated, enlarged card and lateral padding.
         * Hover and selection lift the cards vertically without changing their horizontal centers.
         */
        private val maxFanTravel: Double
            get() {
                val maxAngle = Math.toRadians(FAN_ANGLE * (FULL_BEND_CARDS - 1) / 2)
                val projectedWidth = SELECTED_CARD_SCALE * (HAND_CARD_WIDTH + HAND_CARD_HEIGHT * sin(maxAngle))
                return 2 * STACK_BUTTON_CENTER_OFFSET - STACK_BUTTON_WIDTH - 2 * STACK_BUTTON_CLEARANCE - projectedWidth
            }

        private const val STACK_BUTTON_CLEARANCE = 17
    }
}
