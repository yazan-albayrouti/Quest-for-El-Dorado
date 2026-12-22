package gui.components

import entity.Card
import entity.GameState
import gui.CardImageLoader
import gui.CardInfoPanel
import gui.GuiConstants.BUTTON_FILE
import gui.GuiConstants.CARD_HEIGHT
import gui.GuiConstants.CARD_WIDTH
import gui.GuiConstants.GOLD
import gui.GuiConstants.HIDDEN_X
import gui.CardSounds
import gui.HandCardLayout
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
import tools.aqua.bgw.visual.Visual

/**
 * Class that includes everything shown in the shop and everything that opens, closes and updates it.
 *
 * The scene has to add [openButton], [backdrop], the pane itself in this order.
 * The pane starts closed.
 *
 * @param rootService The rootService of the current game.
 * @param canOpen Whether the shop can open without covering another modal view.
 * @param onPiecesVisible Called with false when the shop opens and with true when it closes,
 * so the scene can hide the figures and the hand, which lie on top of the shop.
 */
class ShopPaneController(
    private val rootService: RootService,
    private val canOpen: () -> Boolean = { true },
    private val onPiecesVisible: (Boolean) -> Unit,
) :
    Pane<ComponentView>(
        posX = SHOP_X,
        posY = SHOP_Y,
        width = SHOP_WIDTH,
        height = SHOP_HEIGHT,
        visual = ImageVisual(SHOP_BACKGROUND_FILE),
    ) {

    /** Loads the pictures of the cards. */
    private val cardImageLoader = CardImageLoader()

    /** The places in the hand of the cards the player chose to pay with. */
    val paymentCards = mutableSetOf<Int>()

    /** Headings above the three areas of the shop, so the player sees which cards are which. */
    private val shopHeadings = listOf(
        createShopHeading("Vorrat", x = 30, y = 2),
        createShopHeading("Markt", x = 30, y = 472),
        createShopHeading("Deine Handkarten", x = 1195, y = 2)
    )

    /** The stack whose top card the player wants to buy, or null when no card is chosen. */
    var chosenShopStack: ShopStack? = null

    /** Badges and frames in the shop; they are built again together with the cards. */
    val shopMarks = mutableListOf<ComponentView>()

    /** The golden frame of every stack in the shop; only the frame of the chosen stack is visible. */
    val stackFrames = mutableMapOf<ShopStack, Label>()

    /** The golden frame of every hand card in the shop; only the frames of chosen cards are visible. */
    val handFrames = mutableMapOf<Int, Label>()

    /** The card views of the players hand for the shop */
    private val shopHandCardViews = mutableListOf<CardView>()

    /** The card views of the shop cards */
    private val shopCardViews = mutableListOf<CardView>()

    /**
     * The views of every place of the shop, made once when the place is shown first.
     * Building the shop again only changes their pictures and positions: new views made BGW flicker.
     */
    val placeViews = mutableMapOf<ShopStack, PlaceViews>()

    /** Arranges any number of hand cards inside the dark area on the right side of the shop. */
    private val shopHandLayout = HandCardLayout(
        x = SHOP_HAND_X,
        y = SHOP_HAND_Y,
        width = SHOP_HAND_WIDTH,
        height = SHOP_HAND_HEIGHT,
        cardWidth = CARD_WIDTH,
        cardHeight = CARD_HEIGHT
    )

    /** Button that opens the shop. Every visit of the shop starts without a chosen card. */
    val openButton = Button(
        posX = 30,
        posY = 950,
        width = 250,
        height = 100,
        text = "Markt",
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 36, color = GOLD),
        visual = ImageVisual(BUTTON_FILE)
    ).apply {
        onMouseClicked = { open() }
    }

    /**
     * Dark see-through layer over the whole game while the shop is open, so the shop stands out.
     * A click on it, outside the shop, closes the shop.
     */
    val backdrop = Label(
        posX = 0,
        posY = 0,
        width = 1920,
        height = 1080,
        visual = ColorVisual(Color(0, 0, 0)).apply { transparency = SHOP_BACKDROP_TRANSPARENCY }
    ).apply {
        isVisible = false
        onMouseClicked = { close() }
    }

    /** Round button in the upper right corner of the shop that closes it. */
    val closeShopButton = Button(
        posX = 1636,
        posY = 6,
        width = 54,
        height = 54,
        visual = ImageVisual(CLOSE_SHOP_FILE)
    ).apply {
        onMouseClicked = { close() }
    }

    /** Hint next to the heading of the supply, shown while all marketplaces are taken. */
    private val supplyLockedHint = Label(
        posX = 160,
        posY = 2,
        width = 800,
        height = 42,
        text = "– erst kaufbar, wenn im Markt ein Platz frei ist",
        font = Font(size = 22, color = Color(225, 200, 150)),
        alignment = Alignment.CENTER_LEFT
    )

    /**
     * Dark see-through layer over the area of the supply, shown while all marketplaces are taken.
     * One layer over all stacks looks calmer than see-through cards, where the cards below would shine through.
     */
    private val supplyShade = Label(
        posX = 25,
        posY = 45,
        width = 1029,
        height = 424,
        visual = ColorVisual(Color(25, 15, 8)).apply { transparency = SUPPLY_SHADE_TRANSPARENCY }
    )

    /** Description of the purple card under the mouse. */
    private val infoPanel = CardInfoPanel()

    /** The stack under the mouse, or null for a hand card. */
    private var previewStack: ShopStack? = null

    /** Tells the player the next step of buying, below the buttons. */
    private val shopPayHint = Label(
        posX = 1200,
        posY = 745,
        width = 460,
        height = 40,
        text = "",
        font = Font(size = 22, color = Color(225, 200, 150)),
        alignment = Alignment.CENTER_LEFT
    )

    /** Shows how many coins the player has together with the chosen hand cards and the price of the chosen card. */
    private val shopCoins = Label(
        posX = 1200,
        posY = 500,
        width = 460,
        height = 90,
        text = "Münzen: 0",
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 36, color = GOLD),
        alignment = Alignment.CENTER_LEFT
    )

    /** Buys the chosen card; the chosen hand cards are sold first to pay for it. */
    private val shopBuyButton = Button(
        posX = 1200,
        posY = 660,
        width = 350,
        height = 70,
        text = "Kaufen",
        // the same gold as "Zug beenden", so all buttons of the game look alike
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 32, color = GOLD),
        visual = ImageVisual(BUTTON_FILE)
    ).apply {
        onMouseClicked = {
            val chosen = chosenShopStack
            val player = rootService.currentGame?.currentState?.currentPlayer
            // after a purchase nothing more may be paid, so the chosen cards stay in the hand
            if (chosen != null && player != null && !player.hasBoughtCard) {
                try {
                    // the chosen hand cards pay first, with the same value the shop shows;
                    // a copy is given, because the refresh after selling forgets the chosen cards
                    if (paymentCards.isNotEmpty()) rootService.gameService.sellCards(paymentCards.toSet())
                    rootService.gameService.buyCard(chosen.index, chosen.inMarket)
                } catch (e: IllegalArgumentException) {
                    shopPayHint.text = e.message ?: "Diese Karte kann gerade nicht gekauft werden."
                }
            }
        }
    }

    /** Sells the chosen hand cards for their coins without buying anything. */
    private val shopSellButton = Button(
        posX = 1200,
        posY = 590,
        width = 350,
        height = 70,
        text = "Verkaufen",
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 32, color = GOLD),
        visual = ImageVisual(BUTTON_FILE)
    ).apply {
        onMouseClicked = {
            if (paymentCards.isNotEmpty()) {
                try {
                    // a copy is given, because the refresh after selling forgets the chosen cards
                    // while the service may still work with them
                    rootService.gameService.sellCards(paymentCards.toSet())
                } catch (e: IllegalArgumentException) {
                    shopPayHint.text = e.message ?: "Diese Karten können gerade nicht verkauft werden."
                }
            }
        }
    }

    init {
        isVisible = false
        addAll(
            closeShopButton, supplyLockedHint,
            shopCoins, shopBuyButton, shopSellButton,
            shopPayHint
        )
        shopHeadings.forEach { add(it) }
    }

    /**
     * Opens the shop when allowed, without a chosen card and without chosen hand cards,
     * and puts it with its dark backdrop on top of everything else.
     */
    fun open() {
        if (!canOpen()) return
        chosenShopStack = null
        paymentCards.clear()
        update()
        backdrop.isVisible = true
        backdrop.toFront()
        this.toFront()
    }

    /**
     * Closes the shop: hides it, its dark backdrop and the card preview,
     * and lets the scene show its figures, hand cards and draw stack again.
     * The cards chosen to pay are forgotten.
     */
    fun close() {
        paymentCards.clear()
        this.isVisible = false
        backdrop.isVisible = false
        hideCardPreview()
        onPiecesVisible(true)
    }

    /** Forgets the hand cards that were chosen to pay, for example when the turn ends. */
    fun forgetPayment() {
        paymentCards.clear()
    }

    /**
     * Shows the hand without the sold cards and the new coins, in the open shop.
     * The chosen card of the market stays chosen, so the player can buy it next.
     */
    fun onCardSold() {
        showShopPlayerHand()
        showShopChoice()
    }

    /**
     * Shows the shop again without the bought card, with the coins that are left and the new hand.
     * Nothing is chosen anymore, so the next card has to be chosen again.
     */
    fun onCardBought() {
        chosenShopStack = null
        paymentCards.clear()
        update()
    }

    /**
     * Updates the shop after a supply stack moves into the market.
     * The cards are displayed immediately at their new positions.
     * A selected supply stack remains selected at its new position.
     *
     * @param supplyIndex The previous position in the supply.
     * @param marketIndex The new position in the market.
     */
    fun onSupplyStackMoved(supplyIndex: Int, marketIndex: Int) {
        if (!this.isVisible) return
        if (chosenShopStack == ShopStack(inMarket = false, index = supplyIndex)) {
            chosenShopStack = ShopStack(inMarket = true, index = marketIndex)
        }
        update()
    }

    /**
     * Creates a heading of the shop in the same gold as the buttons.
     * It lies on the wooden edge just above the area it names.
     *
     * @param text The name of the area.
     * @param x The left edge of the heading inside the shop.
     * @param y The upper edge of the heading inside the shop.
     *
     * @return A label that shows the heading.
     */
    private fun createShopHeading(text: String, x: Int, y: Int) = Label(
        posX = x,
        posY = y,
        // narrow enough that the heading of the hand ends before the close button and does not catch its clicks
        width = 420,
        height = 42,
        text = text,
        font = Font(fontWeight = Font.FontWeight.BOLD, size = 30, color = GOLD),
        alignment = Alignment.CENTER_LEFT
    )

    /**
     * Builds the shop again with all cards in shopSupply and shopSlots, the hand of the player
     * and the coins. It is only called when the shop is opened; a click inside only changes the frames.
     */
    fun update() {
        val state = rootService.currentGame?.currentState ?: return

        shopCardViews.forEach { it.removeFromParent() }
        shopCardViews.clear()
        shopMarks.forEach { it.removeFromParent() }
        shopMarks.clear()
        stackFrames.clear()
        handFrames.clear()

        showShopSupply(state)
        showShopSlots(state)
        showShopPlayerHand()
        showShopChoice()

        this.isVisible = true
        this.closeShopButton.isVisible = true
        onPiecesVisible(false)
    }

    /**
     * Renders the cards in the shop supply.
     * A card from the supply can only be bought while a place in the market is free,
     * so as long as all marketplaces are taken, the supply is greyed out and a hint says why.
     */
    fun showShopSupply(state: GameState) {
        val supplyOpen = rootService.shopService.isSupplyOpen()
        supplyLockedHint.isVisible = !supplyOpen

        state.shopSupply.take(SUPPLY_STACK_COUNT).forEachIndexed { stackIndex, stack ->
            val place = supplyPlace(stackIndex)
            if (stack.isEmpty()) showEmptyPlace(place, "Leer") else showShopStack(stack, place, buyable = supplyOpen)
        }
        // the shade is added after the views of the supply, so it lies on top of them
        if (supplyShade.parent == null) this.add(supplyShade)
        supplyShade.isVisible = !supplyOpen
        // the shade catches the mouse, so the locked stacks get hover areas on top of it
        if (!supplyOpen) {
            state.shopSupply.take(SUPPLY_STACK_COUNT).forEachIndexed { stackIndex, stack ->
                if (stack.isNotEmpty()) addSupplyPeek(stack, supplyPlace(stackIndex))
            }
        }
    }

    /**
     * Adds an invisible area over a locked supply stack, so the top card is still shown big on hover.
     *
     * @param cards The cards of the stack, the last one lies on top.
     * @param place Where the stack lies in the shop.
     */
    private fun addSupplyPeek(cards: List<Card>, place: StackPlace) {
        val shown = cards.takeLast(MAX_STACK_SIZE)
        val top = place.y - shown.lastIndex * place.overlap
        val height = place.y + place.height - top
        val peek = Label(place.x, top, place.width, height, visual = Visual.EMPTY)
        stackPreviewOnHover(peek, shown.last(), place, top, height)
        addShopMark(peek)
    }

    /**
     * Renders the cards in the shop slots for the player to buy.
     * An empty marketplace is marked as free, so the player sees that the supply can be bought from now.
     */
    fun showShopSlots(state: GameState) {
        state.shopSlots.forEachIndexed { slotIndex, slot ->
            val place = marketPlace(slotIndex)
            if (slot.isEmpty()) showEmptyPlace(place, "Platz frei") else showShopStack(slot, place, buyable = true)
        }
    }

    /**
     * Shows one stack of the shop: its cards, a badge with the number of cards
     * and, when the player chose this stack, a golden frame around it.
     * A click on a buyable stack chooses it as the card to buy.
     *
     * @param cards The cards of the stack, the last card lies on top.
     * @param place Where the stack lies in the shop.
     * @param buyable True when a card of this stack may be bought now.
     */
    fun showShopStack(cards: List<Card>, place: StackPlace, buyable: Boolean) {
        val views = viewsAt(place.stack)
        val shown = cards.takeLast(MAX_STACK_SIZE)
        val top = place.y - shown.lastIndex * place.overlap
        val height = place.y + place.height - top
        val choose: (Any) -> Unit = {
            if (buyable) {
                CardSounds.play(shown.last())
                chooseShopStack(place.stack)
            }
        }
        // every part of the stack shows the top card big, next to the whole stack
        val preview = { part: ComponentView -> stackPreviewOnHover(part, shown.last(), place, top, height) }

        views.cards.forEachIndexed { cardIndex, view ->
            val card = shown.getOrNull(cardIndex)
            if (card == null) {
                hideShopView(view)
                return@forEachIndexed
            }
            view.frontVisual = cardImageLoader.frontImageFor(card.type)
            view.showFront()
            val y = place.y - (shown.lastIndex - cardIndex) * place.overlap
            moveShopView(view, place.x, y, place.width, place.height)
            view.onMouseClicked = choose
            preview(view)
        }

        // the badge starts at the upper edge of the stack, so in the supply it lies fully inside the dark shade
        views.badge.text = "×${cards.size}"
        moveShopView(views.badge, place.x + place.width - BADGE_INSET, top, BADGE_SIZE, BADGE_SIZE)
        views.badge.onMouseClicked = choose
        preview(views.badge)

        // the frame is only shown or hidden later, so a click does not change the cards
        val margin = FRAME_MARGIN
        moveShopView(views.frame, place.x - margin, top - margin, place.width + 2 * margin, height + 2 * margin)
        views.frame.onMouseClicked = choose
        preview(views.frame)
        stackFrames[place.stack] = views.frame

        hideShopView(views.empty)
    }

    /**
     * Returns where a stack of the supply lies in the shop: 2 rows of 6 stacks above the market.
     *
     * @param index The index of the stack in the supply.
     *
     * @return The place of the stack.
     */
    fun supplyPlace(index: Int) = StackPlace(
        stack = ShopStack(inMarket = false, index = index),
        x = SHOP_STACK_X + index % SHOP_STACKS_PER_ROW * SHOP_STACK_DISTANCE,
        y = SUPPLY_ROW_Y[index / SHOP_STACKS_PER_ROW],
        width = SHOP_SUPPLY_CARD_WIDTH,
        height = SHOP_SUPPLY_CARD_HEIGHT,
        overlap = SUPPLY_CARD_OVERLAP
    )

    /**
     * Returns where a stack of the market lies in the shop: one row of 6 stacks at the bottom.
     *
     * @param index The index of the place in the market.
     *
     * @return The place of the stack.
     */
    fun marketPlace(index: Int) = StackPlace(
        stack = ShopStack(inMarket = true, index = index),
        x = SHOP_STACK_X + index * SHOP_STACK_DISTANCE,
        y = MARKET_ROW_Y,
        width = CARD_WIDTH,
        height = CARD_HEIGHT,
        overlap = MARKET_CARD_OVERLAP
    )

    /**
     * Marks a place of the shop where no stack lies anymore: a dark area with a short text.
     * It uses the empty mark of the place, so nothing is made or removed.
     *
     * @param place The place without cards.
     * @param text What the place says, for example that it is free.
     */
    private fun showEmptyPlace(place: StackPlace, text: String) {
        val views = viewsAt(place.stack)
        (views.cards + views.badge + views.frame).forEach { hideShopView(it) }
        views.empty.text = text
        moveShopView(views.empty, place.x, place.y, place.width, place.height)
    }

    /**
     * Returns the views of a place of the shop, and makes them the first time the place is shown.
     * They are added in the order cards, badge, frame and empty mark, so each one lies on top of the one before.
     *
     * @param stack The place in the supply or in the market.
     *
     * @return The views of that place.
     */
    private fun viewsAt(stack: ShopStack): PlaceViews = placeViews.getOrPut(stack) {
        val views = PlaceViews(
            cards = List(MAX_STACK_SIZE) {
                CardView(
                    posX = HIDDEN_X, posY = 0, width = CARD_WIDTH, height = CARD_HEIGHT,
                    front = Visual.EMPTY, back = cardImageLoader.backImage
                )
            },
            badge = Label(
                posX = HIDDEN_X, posY = 0, width = BADGE_SIZE, height = BADGE_SIZE,
                font = Font(fontWeight = Font.FontWeight.BOLD, size = 17, color = GOLD),
                visual = ImageVisual(STACK_BADGE_FILE)
            ),
            frame = createSelectionFrame(0, 0, 0, 0).apply { posX = HIDDEN_X },
            empty = Label(
                posX = HIDDEN_X, posY = 0, width = CARD_WIDTH, height = CARD_HEIGHT,
                font = Font(fontWeight = Font.FontWeight.BOLD, size = 20, color = GOLD),
                visual = ColorVisual(Color(25, 15, 8)).apply { transparency = EMPTY_PLACE_TRANSPARENCY }
            )
        )
        (views.cards + views.badge + views.frame + views.empty).forEach { this.add(it) }
        views
    }

    /**
     * Puts a view of the shop at a place and gives it a size.
     *
     * @param view The view to move.
     * @param x The new left edge.
     * @param y The new upper edge.
     * @param width The new width.
     * @param height The new height.
     */
    private fun moveShopView(view: ComponentView, x: Int, y: Int, width: Int, height: Int) {
        view.posX = x.toDouble()
        view.posY = y.toDouble()
        view.width = width.toDouble()
        view.height = height.toDouble()
    }

    /**
     * Takes a view of the shop away without removing it: it lies outside the screen and reacts to nothing.
     *
     * @param view The view to hide.
     */
    private fun hideShopView(view: ComponentView) {
        view.posX = HIDDEN_X
        view.posY = 0.0
        view.onMouseClicked = null
        view.onMouseEntered = null
        view.onMouseExited = null
    }

    /**
     * Shows the card information, if available, when the
     * mouse enters the component and hides it when the mouse leaves.
     *
     * @param part The card view, badge or frame the mouse can be over.
     * @param card The card whose information is displayed.
     * @param x The left edge of the area of the card or stack in the shop.
     * @param y The upper edge of that area.
     * @param width The width of that area.
     * @param height The height of that area.
     */
    private fun previewOnHover(part: ComponentView, card: Card, x: Int, y: Int, width: Int, height: Int) {
        part.onMouseEntered = {
            previewStack = null
            showInfo(card, x, y, width, height)
        }
        part.onMouseExited = { hideCardPreview() }
    }

    /**
     * Like [previewOnHover], but remembers the stack, so the description can tell if the card can be bought.
     *
     * @param part The component the mouse can be over.
     * @param card The top card of the stack.
     * @param place Where the stack lies in the shop.
     * @param top The upper edge of the whole stack.
     * @param height The height of the whole stack.
     */
    private fun stackPreviewOnHover(part: ComponentView, card: Card, place: StackPlace, top: Int, height: Int) {
        part.onMouseEntered = {
            previewStack = place.stack
            showInfo(card, place.x, top, place.width, height)
        }
        part.onMouseExited = { hideCardPreview() }
    }

    /**
     * Shows the description of the card under the mouse next to its area: on the right when there is
     * room in the shop, else on the left, so the panel never covers the hovered card.
     * The panel is centered vertically on the area and kept inside the shop.
     * For a shop stack ([previewStack] is set), the description also considers the chosen payment cards.
     * Cards without a description hide the panel.
     *
     * @param card The card that is described.
     * @param x The left edge of the area of the card or stack in the shop.
     * @param y The upper edge of that area.
     * @param width The width of that area.
     * @param height The height of that area.
     */
    private fun showInfo(card: Card, x: Int, y: Int, width: Int, height: Int) {
        val stack = previewStack
        val info = if (stack == null) {
            rootService.cardInfoService.describe(card)
        } else {
            val player = checkNotNull(rootService.currentGame).currentState.currentPlayer
            val payment = paymentCards.mapNotNull { player.cards.getOrNull(it) }
            rootService.cardInfoService.describeInShop(card, fromSupply = !stack.inMarket, payment = payment)
        } ?: return infoPanel.hide()

        val right = x + width + PREVIEW_GAP.toDouble()
        val panelX = if (right + CardInfoPanel.WIDTH <= this.width) right else x - PREVIEW_GAP - CardInfoPanel.WIDTH
        val panelY = (y + height / 2.0 - CardInfoPanel.HEIGHT / 2.0)
            .coerceIn(0.0, this.height - CardInfoPanel.HEIGHT)
        infoPanel.show(info, cardImageLoader.frontImageFor(card.type), panelX, panelY)
    }

    /**
     * Hides the info panel of purple cards.
     */
    fun hideCardPreview() {
        infoPanel.hide()
    }

    /**
     * Chooses the stack whose top card the player wants to buy.
     *
     * @param stack The chosen stack.
     */
    private fun chooseShopStack(stack: ShopStack) {
        chosenShopStack = stack
        showShopChoice()
    }

    /**
     * Shows the golden frames of the chosen stack and of the chosen hand cards, and the coins.
     * It only shows or hides frames that already exist; the cards themselves stay as they are,
     * because building them again on every click made the following clicks get lost.
     * The frames start empty, so they are only drawn here.
     */
    fun showShopChoice() {
        stackFrames.forEach { (stack, frame) -> showFrame(frame, stack == chosenShopStack) }
        handFrames.forEach { (index, frame) -> showFrame(frame, index in paymentCards) }
        showShopPlayerCoins()
    }

    /**
     * Shows or hides a golden frame by changing its picture. The frame itself always stays visible,
     * because BGW did not always show a change of isVisible when it was switched quickly.
     *
     * @param frame The frame of a stack or a hand card.
     * @param shown True when the frame is drawn.
     */
    private fun showFrame(frame: Label, shown: Boolean) {
        frame.visual = if (shown) ImageVisual(SELECTION_FRAME_FILE) else Visual.EMPTY
    }

    /**
     * Adds a badge or a frame to the shop, so it is removed again with the cards.
     *
     * @param mark The component to add.
     */
    private fun addShopMark(mark: ComponentView) {
        this.add(mark)
        shopMarks.add(mark)
    }

    /**
     * Creates a golden frame that marks a chosen card or stack. Its inside is see-through.
     * It starts empty; [showFrame] draws it when the card or stack is chosen.
     *
     * @param x The left edge of the marked area.
     * @param y The upper edge of the marked area.
     * @param width The width of the marked area.
     * @param height The height of the marked area.
     * @param margin How far the frame reaches over the marked area on every side.
     *
     * @return A label that shows the frame a little larger than the marked area.
     */
    private fun createSelectionFrame(x: Int, y: Int, width: Int, height: Int, margin: Int = FRAME_MARGIN) = Label(
        posX = x - margin,
        posY = y - margin,
        width = width + 2 * margin,
        height = height + 2 * margin,
        visual = Visual.EMPTY
    )

    /**
     * Renders the hand cards of the current player in the shop.
     * A click on a hand card chooses it for paying or takes it back; chosen cards get a golden frame.
     * When the hand changes while the shop is open, the old frames and the old choice are removed,
     * because the cards have new places in the hand.
     */
    fun showShopPlayerHand() {
        val player = rootService.currentGame?.currentState?.currentPlayer ?: return

        shopHandCardViews.forEach { it.removeFromParent() }
        shopHandCardViews.clear()
        handFrames.values.forEach { if (it.parent != null) it.removeFromParent() }
        shopMarks.removeAll(handFrames.values.toSet())
        handFrames.clear()
        paymentCards.clear()

        val places = shopHandLayout.arrange(player.cards.size)
        player.cards.forEachIndexed { index, card ->
            val place = places[index]
            val togglePayment: (Any) -> Unit = {
                CardSounds.play(card)
                if (!paymentCards.remove(index)) paymentCards.add(index)
                showShopChoice()
            }

            val cardView = CardView(
                posX = place.x,
                posY = place.y,
                width = place.width,
                height = place.height,
                front = cardImageLoader.frontImageFor(card.type),
                back = cardImageLoader.backImage
            ).apply {
                showFront()
                onMouseClicked = togglePayment
            }
            // the preview lies next to the whole area, so it covers no other hand card
            previewOnHover(cardView, card, SHOP_HAND_X, place.y, SHOP_HAND_WIDTH, place.height)

            this.add(cardView)
            shopHandCardViews.add(cardView)
            val frame = createSelectionFrame(
                place.x, place.y, place.width, place.height, HAND_FRAME_MARGIN
            ).apply { onMouseClicked = togglePayment }
            previewOnHover(frame, card, SHOP_HAND_X, place.y, SHOP_HAND_WIDTH, place.height)
            addShopMark(frame)
            handFrames[index] = frame
        }
        if (infoPanel.parent != null) infoPanel.removeFromParent()
        this.add(infoPanel)
        hideCardPreview()
    }

    /**
     * Shows how many coins the player has together with the chosen hand cards, and the price of the
     * chosen card. "Kaufen" is only active when a card is chosen, the coins are enough
     * and no card was bought in this turn yet.
     */
    private fun showShopPlayerCoins() {
        val state = rootService.currentGame?.currentState ?: return
        val player = state.currentPlayer
        val payment = paymentCards.map { player.cards[it] }
        val chosen = chosenShopStack
        val stack = when {
            chosen == null -> null
            chosen.inMarket -> state.shopSlots.getOrNull(chosen.index)
            else -> state.shopSupply.getOrNull(chosen.index)
        }
        val card = stack?.lastOrNull()

        val coins = coinText(rootService.shopService.availableCoins(payment))
        shopCoins.text = if (card == null) "Münzen: $coins" else "Münzen: $coins von ${card.price}"

        val enough = card != null && !player.hasBoughtCard && rootService.shopService.canAfford(card, payment)
        shopBuyButton.isDisabled = !enough
        shopBuyButton.opacity = if (enough) 1.0 else DISABLED_OPACITY
        shopPayHint.text = when {
            player.hasBoughtCard -> "Du hast in diesem Zug schon eine Karte gekauft."
            // a one-time card that pays with its coins, like the propeller plane, leaves the game afterwards
            payment.any { rootService.shopService.leavesGameWhenPaid(it) } ->
                "Einmal-Karte: kommt danach aus dem Spiel."

            card == null -> "Wähle eine Karte aus dem Markt."
            !enough -> "Klicke Handkarten an, um zu bezahlen."
            else -> "Genug Münzen – du kannst kaufen."
        }
    }

    /**
     * Writes a number of coins as text, for example 2.5 coins as "2½".
     *
     * @param coins The number of coins, which can end with a half coin.
     *
     * @return The number as text for the player.
     */
    private fun coinText(coins: Double): String {
        val whole = coins.toInt()
        return when {
            coins == whole.toDouble() -> "$whole"
            whole == 0 -> "½"
            else -> "$whole½"
        }
    }

    private companion object {
        /** Position and size of the shop on the scene and its background picture. */
        const val SHOP_X = 100
        const val SHOP_Y = 50
        const val SHOP_WIDTH = 1700
        const val SHOP_HEIGHT = 850
        const val SHOP_BACKGROUND_FILE = "shop/shop_background.png"
        const val SHOP_BACKDROP_TRANSPARENCY = 0.6

        const val CLOSE_SHOP_FILE = "shop/close_button.png"
        const val SHOP_SUPPLY_CARD_WIDTH = 120
        const val SHOP_SUPPLY_CARD_HEIGHT = 174
        const val SHOP_STACK_X = 30
        const val SHOP_STACK_DISTANCE = 175
        const val SHOP_STACKS_PER_ROW = 6
        const val SUPPLY_STACK_COUNT = 12
        val SUPPLY_ROW_Y = listOf(80, 290)
        const val MARKET_ROW_Y = 565
        const val SUPPLY_CARD_OVERLAP = 16
        const val MARKET_CARD_OVERLAP = 18
        const val EMPTY_PLACE_TRANSPARENCY = 0.5
        const val MAX_STACK_SIZE = 3
        const val BADGE_SIZE = 44
        const val BADGE_INSET = 30
        const val SUPPLY_SHADE_TRANSPARENCY = 0.8
        const val PREVIEW_GAP = 16
        const val STACK_BADGE_FILE = "shop/stack_badge.png"
        const val SELECTION_FRAME_FILE = "shop/selection_frame.png"
        const val FRAME_MARGIN = 10

        /** The dark area for the hand cards on the background picture of the shop. */
        const val SHOP_HAND_X = 1192
        const val SHOP_HAND_Y = 44
        const val SHOP_HAND_WIDTH = 336
        const val SHOP_HAND_HEIGHT = 422

        /** The frame of a hand card is narrower than the gap between the cards, so it covers no other card. */
        const val HAND_FRAME_MARGIN = 6
        const val DISABLED_OPACITY = 0.45
    }
}

/**
 * A stack of cards in the shop.
 *
 * @property inMarket True for a place in the market, false for a stack of the supply.
 * @property index The place of the stack in the market or in the supply.
 */
data class ShopStack(val inMarket: Boolean, val index: Int)

/**
 * The views of one place of the shop, which are used again every time the shop is shown.
 *
 * @property cards The cards of the stack, the last one lies on top.
 * @property badge The badge with the number of cards.
 * @property frame The golden frame that shows that the stack is chosen.
 * @property empty The mark that is shown instead of the stack when the place is empty.
 */
class PlaceViews(val cards: List<CardView>, val badge: Label, val frame: Label, val empty: Label)

/**
 * Where a stack of the shop is shown.
 *
 * @property stack The stack that is shown.
 * @property x The left edge of the stack.
 * @property y The upper edge of the top card; the cards below lie a little higher.
 * @property width The width of one card.
 * @property height The height of one card.
 * @property overlap How far each card below sticks out above the next one.
 */
data class StackPlace(
    val stack: ShopStack,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val overlap: Int
)
