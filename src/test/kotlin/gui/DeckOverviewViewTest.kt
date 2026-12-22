package gui

import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import gui.components.DeckSection
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.gamecomponentviews.TokenView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual
import java.awt.Font
import java.awt.font.FontRenderContext
import javax.imageio.ImageIO
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Exercises the tableau, card payments and shared detail view through the game scene. */
class DeckOverviewViewTest {
    private val root = RootService()
    private val scene = GameScene(root)
    private val game get() = checkNotNull(root.currentGame)
    private val player get() = game.currentState.currentPlayer
    private val images = CardImageLoader()
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val sailor = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, isOneTime = true)

    private val fields get() = scene.boardFields.keys.zip(scene.fieldViews).toMap()
    private val camp = scene.boardFields.entries.first { it.value == "C1" }.key
    private val start = scene.boardFields.entries.first { (position, code) ->
        position.isAdjacentTo(camp) && code.first() in "JWV"
    }.key
    private val rubble = scene.boardFields.entries.first { it.value == "R1" }.key
    private val rubbleStart = scene.boardFields.entries.first { (position, code) ->
        position != start && position.isAdjacentTo(rubble) && code.first() in "JWV"
    }.key

    /** Finds the modal by its artwork, independently of board component order. */
    private val overlay: Pane<*>
        get() = scene.components.filterIsInstance<Pane<*>>().single { pane ->
            pane.components.filterIsInstance<Pane<*>>().any { child ->
                (child.visual as? ImageVisual)?.path == "tableau/deck_overview_background.png"
            }
        }
    private val panel get() = overlay.components.filterIsInstance<Pane<*>>().single()
    private val sections get() = panel.components.filterIsInstance<Pane<*>>()
    private val drawBack get() = scene.components.filterIsInstance<CardView>().single {
        (it.visual as? ImageVisual)?.path == "draw_deck.png"
    }
    private val tableauArt get() = scene.components.filterIsInstance<Label>().single {
        (it.visual as? ImageVisual)?.path == "tableau/expedition_tableau.png"
    }
    private val hand get() = scene.components.filterIsInstance<Pane<*>>().single {
        it.posX == GuiConstants.HAND_AREA_X.toDouble() && it.posY == GuiConstants.HAND_AREA_Y.toDouble()
    }
    private val handCards get() = hand.components.filterIsInstance<CardView>()
    private val handCaption get() = handLabel("Handkarten")
    private val colorIndicator get() = scene.components.filterIsInstance<Label>().single {
        (it.visual as? ImageVisual)?.path?.startsWith("hand_ribbon_") == true
    }

    private fun handLabel(text: String) = scene.components.filterIsInstance<Label>().single { it.text == text }

    /** Places the two red figures next to a base camp and a rubble field on the regular board. */
    @BeforeTest
    fun startGame() {
        val starts = scene.numberedStartPositions.toMutableList()
        starts[0] = start
        starts[2] = rubbleStart
        root.gameService.startGame(
            listOf(RED, BLUE), boardFields = scene.boardFields, startPositions = starts,
            boardTiles = scene.boardTiles, blockadeCount = scene.blockadeCount
        )
    }

    /** The tableau leaves controls clear with both open and closed gaps between terrain boards. */
    @Test
    fun testTableauLayoutLeavesFieldsAndButtonsAccessible() {
        assertTableauFitsBoard()
        game.currentState.blockades.clear()
        scene.refreshAfterStartGame()
        assertTableauFitsBoard()
    }

    /** Checks the occupied tableau bounds against the current positions of the board controls. */
    private fun assertTableauFitsBoard() {
        val art = tableauArt
        val controls = scene.components.filterIsInstance<Button>() +
            fields.values + scene.components.filterIsInstance<TokenView>()
        val draw = area("Nachziehstapel")
        val discard = area("Ablagestapel")
        val playerCaption = handLabel("Rot")
        val tableauViews = listOf(draw, discard, art, hand, handCaption, colorIndicator, playerCaption)
        val artCenter = art.posX + art.width / 2
        assertTrue(art.posY > FORMER_TABLEAU_Y)
        assertTrue(drawBack.posX in art.posX..artCenter)
        assertTrue(drawBack.posY in art.posY..(art.posY + art.height))
        assertTrue(discard.posX in artCenter..(art.posX + art.width))
        assertTrue(discard.posY in art.posY..(art.posY + art.height))
        assertEquals(artCenter, hand.posX + hand.width / 2)
        assertEquals(artCenter, colorIndicator.posX + colorIndicator.width / 2)
        assertTrue(handCaption.posX + handCaption.width < colorIndicator.posX)
        assertTrue(colorIndicator.posX + colorIndicator.width < playerCaption.posX)
        val drawGap = draw.posY + buttonArt("Nachziehstapel").posY - drawBack.posY - drawBack.height
        assertEquals(STACK_CAPTION_GAP, drawGap, 0.001)
        for (area in tableauViews) {
            assertTrue(area.posX >= 0 && area.posX + area.width <= 1920)
            assertTrue(area.posY >= 0 && area.posY + area.height <= 1080)
            val overlap = controls.firstOrNull {
                area.posX < it.posX + it.width && it.posX < area.posX + area.width &&
                    area.posY < it.posY + it.height && it.posY < area.posY + area.height
            }
            assertEquals(
                null, overlap,
                "Tableau area at ${area.posX}, ${area.posY} overlaps a control at ${overlap?.posX}, ${overlap?.posY}"
            )
        }
    }

    /** Shows only active cards, and sorts the detail without changing the stack or game state. */
    @Test
    fun testBrowseAllFourCollectionsWithoutChangingTheGame() {
        player.cards = listOf(sailor, sailor.copy())
        player.drawStack.clear()
        val differentResearcher = researcher.copy(strength = 2)
        player.drawStack.addAll(listOf(traveler, differentResearcher, researcher, researcher.copy()))
        player.discardStack.addAll(List(3) { compass.copy() })
        player.playedCards.add(traveler.copy())
        game.currentState.players[1].cards = listOf(compass.copy(), compass.copy(), compass.copy())
        scene.refreshAfterCardPlayed()
        val before = game.currentState.clone()
        val order = player.drawStack.toList()

        assertEquals(listOf(sailor, sailor).map(::face), handCards.map(::shownFace))
        assertEquals(listOf(face(compass)), previews("Ablagestapel").map(::shownFace))
        val badge = discardBadges().single()
        assertEquals("×3", badge.text)
        assertTrue(drawBack.isVisible)
        assertTrue(previews("Nachziehstapel").isEmpty())
        assertCount("Nachziehstapel", 4)
        assertCount("Ablagestapel", 3)

        val triggers = listOf(drawBack, previews("Ablagestapel").single(), badge)
        for (trigger in triggers) {
            click(trigger)
            assertOverviewOrder()
            assertDetails("Nachziehstapel", 4, researcher, differentResearcher, traveler)
            assertTrue(section("Nachziehstapel").components.filterIsInstance<Label>()
                .any { it.text == "Nach Kartentyp sortiert" })
            assertDetails("Ablagestapel", 3, compass)
            assertDetails("Ausgespielte Karten", 1, traveler)
            assertDetails("Handkarten", 2, sailor)
            assertEquals(listOf("×2"), badges("Nachziehstapel"))
            assertEquals(listOf("×3"), badges("Ablagestapel"))
            assertEquals(listOf("×2"), badges("Handkarten"))
            closeDetails()
        }

        assertOverviewCleared()
        assertEquals(before, game.currentState)
        assertEquals(before.currentPlayer.discardStack, player.discardStack)
        assertEquals(before.currentPlayer.playedCards, player.playedCards)
        order.forEachIndexed { index, card -> assertSame(card, player.drawStack[index]) }
        assertEquals(order, player.drawStack)
        assertTrue(game.undoStack.isEmpty())
        assertTrue(game.redoStack.isEmpty())
    }

    /** Empty card areas keep their counts and can still be browsed. */
    @Test
    fun testEmptyAreasRemainClickable() {
        player.cards = emptyList()
        player.drawStack.clear()
        scene.refreshAfterCardPlayed()

        assertFalse(drawBack.isVisible)
        assertTrue(handCards.isEmpty())
        for (title in listOf("Nachziehstapel", "Ablagestapel")) {
            assertCount(title, 0)
            openDetails(title)
            assertDetails(title, 0)
            assertDetails("Handkarten", 0)
            assertTrue(section(title).components.filterIsInstance<Label>().any { it.text == "Keine Karten vorhanden" })
            assertFalse(arrow(title, "›").isVisible)
            closeDetails()
        }
    }

    /** Clicks at the center of the former button and the former card area. */
    @Test
    fun testFormerPlayedAreaHasNoClickTarget() {
        player.playedCards.add(sailor)
        scene.refreshAfterCardPlayed()

        assertTrue(scene.components.filterIsInstance<Pane<*>>().none { pane ->
            pane.components.filterIsInstance<Label>().any { it.text.startsWith("Ausgespielte Karten") }
        })
        for (y in listOf(FORMER_PLAYED_BUTTON_CENTER_Y, FORMER_PLAYED_PREVIEW_Y)) {
            val event = MouseEvent(MouseButtonType.LEFT_BUTTON, FORMER_PLAYED_CENTER_X, y)
            val targets = clickTargets(scene.components, event.posX.toDouble(), event.posY.toDouble())
            targets.forEach { it.onMouseClicked?.invoke(event) }
            assertTrue(targets.isEmpty())
            assertFalse(overlay.isVisible)
        }

        openDetails("Ablagestapel")
        assertDetails("Ausgespielte Karten", 1, sailor)
    }

    /** Resolves visible click handlers at board coordinates, accounting for nested pane offsets. */
    private fun clickTargets(views: List<ComponentView>, x: Double, y: Double): List<ComponentView> =
        views.filter { view ->
            view.isVisible && x >= view.posX && x < view.posX + view.width &&
                y >= view.posY && y < view.posY + view.height
        }.flatMap { view ->
            val children = if (view is Pane<*>) clickTargets(view.components, x - view.posX, y - view.posY)
            else emptyList()
            children + listOfNotNull(view.takeIf { it.onMouseClicked != null })
        }

    /** The labels fit their buttons and duplicate cards keep a single full-size preview. */
    @Test
    fun testStackLabelsAndGroupedPreviewsFitFromOneToSixtyCards() {
        for (count in listOf(1, 4, 7, 8, 12, 15, 20, 60)) {
            player.drawStack.clear()
            player.drawStack.addAll(List(count) { researcher.copy() })
            player.discardStack.clear()
            player.discardStack.addAll(List(count) { compass.copy() })
            scene.refreshAfterCardPlayed()

            for (section in listOf(DeckSection.DRAW, DeckSection.DISCARD)) {
                val heading = area(section.title).components.filterIsInstance<Label>()
                    .single { it.text == "${section.title} ($count)" }
                val size = heading.font.size.toInt()
                val font = Font(heading.font.family, Font.BOLD, size)
                val context = FontRenderContext(null, true, true)
                assertTrue(size <= 17)
                assertTrue(font.getStringBounds(heading.text, context).width <= heading.width)
                if (size < 17) {
                    val larger = font.deriveFont(size + 1f)
                    assertTrue(larger.getStringBounds(heading.text, context).width > heading.width)
                }
            }
            assertEquals(60.0, previews("Ablagestapel").single().width)
            assertEquals(if (count > 1) listOf("×$count") else emptyList(), discardBadges().map { it.text })
            assertDiscardPreviewLayout()
        }
    }

    /** Distinct card values keep separate previews and their own quantities even in crowded stacks. */
    @Test
    fun testDiscardPreviewKeepsDistinctGroupsVisible() {
        val groups = CardType.entries.map { researcher.copy(type = it) } + researcher.copy(strength = 2)
        player.discardStack.addAll(groups.flatMap { listOf(it, it.copy()) })
        scene.refreshAfterCardPlayed()

        assertCount("Ablagestapel", groups.size * 2)
        assertEquals(groups.map(::face), previews("Ablagestapel").map(::shownFace))
        val badges = discardBadges()
        assertEquals(List(groups.size) { "×2" }, badges.map { it.text })
        for ((card, badge) in previews("Ablagestapel").zip(badges)) {
            assertTrue(badge.posX >= card.posX && badge.posY >= card.posY)
            assertEquals(card.posX + card.width, badge.posX + badge.width, 0.001)
            assertEquals(card.posY + card.height, badge.posY + badge.height, 0.001)
        }
        assertDiscardPreviewLayout()
    }

    /** The moved resources are available and readable from the runtime classpath. */
    @Test
    fun testTableauAssetsLoadFromTheirNewDirectories() {
        for (name in listOf("card_area_buttons.png", "deck_overview_background.png", "expedition_tableau.png")) {
            val resource = checkNotNull(javaClass.getResource("/tableau/$name"))
            assertTrue(ImageIO.read(resource).width > 0)
        }
        for (name in listOf("card_flip.wav", "card_close.wav")) {
            val resource = checkNotNull(javaClass.getResource("/sounds/card/$name"))
            AudioSystem.getAudioInputStream(resource).use { assertTrue(it.frameLength > 0) }
        }
    }

    /** Keeps both stack controls clear when large hands are hovered and selected. */
    @Test
    fun testCardAreaButtonsUseSeparateCropsAndClearTheHand() {
        val draw = buttonArt("Nachziehstapel")
        val discard = buttonArt("Ablagestapel")
        val crops = listOf(draw, discard).map { it.visual as ImageVisual }
        assertEquals(listOf(246, 474), crops.map { it.offsetY })
        listOf(draw, discard).zip(crops).forEach { (art, crop) ->
            assertEquals(crop.width.toDouble() / crop.height, art.width / art.height, 0.001)
        }

        val drawArea = area("Nachziehstapel")
        val leftEdge = drawArea.posX + drawArea.width
        val rightEdge = area("Ablagestapel").posX
        val pointer = MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0)
        for (size in listOf(7, 12, 20)) {
            player.cards = List(size) { researcher.copy() }
            scene.refreshAfterCardPlayed()
            for (card in handCards) {
                assertHandCardClearsTableau(card, leftEdge, rightEdge)
                checkNotNull(card.onMouseEntered)(pointer)
                assertHandCardClearsTableau(card, leftEdge, rightEdge)
                click(card)
                assertHandCardClearsTableau(card, leftEdge, rightEdge)
            }
        }

        for (art in listOf(draw, discard)) {
            click(art)
            assertOverviewOrder()
            closeDetails()
        }
    }

    /**
     * Checks the bounds of a rotated, scaled hand card.
     * @param card The card in its current interaction state.
     * @param leftEdge The right edge of the draw stack button.
     * @param rightEdge The left edge of the discard stack button.
     */
    private fun assertHandCardClearsTableau(card: CardView, leftEdge: Double, rightEdge: Double) {
        val angle = Math.toRadians(card.rotation)
        val sin = abs(sin(angle))
        val cos = abs(cos(angle))
        val width = card.width * card.scaleX
        val height = card.height * card.scaleY
        val halfWidth = (width * cos + height * sin) / 2
        val halfHeight = (width * sin + height * cos) / 2
        val centerX = hand.posX + card.posX + card.width / 2
        val centerY = hand.posY + card.posY + card.height / 2
        val art = tableauArt
        assertTrue(centerX - halfWidth > leftEdge)
        assertTrue(centerX + halfWidth < rightEdge)
        assertTrue(centerY - halfHeight >= art.posY + art.height)
        assertTrue(centerY + halfHeight <= handCaption.posY)
    }

    /** Finds the clickable artwork behind a board collection's dynamic caption. */
    private fun buttonArt(title: String) = area(title).components.filterIsInstance<Label>().single {
        (it.visual as? ImageVisual)?.path == "tableau/card_area_buttons.png"
    }

    /** Only a collection with too many distinct cards receives its own page controls. */
    @Test
    fun testLargeDetailsArePagedWithoutOverlap() {
        player.drawStack.clear()
        player.drawStack.addAll(List(60) { if (it < 12) traveler.copy() else researcher.copy() })
        scene.refreshAfterCardPlayed()
        click(drawBack)
        assertDetails("Nachziehstapel", 60, researcher, traveler)
        assertEquals(listOf("×48", "×12"), badges("Nachziehstapel"))
        assertFalse(arrow("Nachziehstapel", "›").isVisible)
        closeDetails()

        val distinct = CardType.entries.take(9).map { researcher.copy(type = it) }
        player.drawStack.clear()
        player.drawStack.addAll(distinct.reversed())
        player.discardStack.add(traveler)
        val originalOrder = player.drawStack.toList()
        scene.refreshAfterCardPlayed()
        click(drawBack)

        assertDetails("Nachziehstapel", 9, *distinct.take(6).toTypedArray())
        click(arrow("Nachziehstapel", "›"))
        assertDetails("Nachziehstapel", 9, *distinct.drop(6).toTypedArray())
        assertTrue(arrow("Nachziehstapel", "›").isDisabled)
        assertFalse(arrow("Ablagestapel", "›").isVisible)
        assertDetails("Ablagestapel", 1, traveler)
        click(arrow("Nachziehstapel", "‹"))
        assertDetails("Nachziehstapel", 9, *distinct.take(6).toTypedArray())
        closeDetails()

        click(drawBack)
        assertDetails("Nachziehstapel", 9, *distinct.take(6).toTypedArray())
        assertTrue(arrow("Nachziehstapel", "‹").isDisabled)
        assertEquals(originalOrder, player.drawStack)
    }

    /** The real movement callbacks update open card areas and retain hand selection for play. */
    @Test
    fun testRubblePaymentIsDisplayedButBaseCampPaymentIsRemoved() {
        player.cards = listOf(sailor, compass, researcher, traveler, traveler.copy(), researcher.copy(), sailor.copy())
        scene.refreshAfterCardPlayed()
        val figures = scene.components.filterIsInstance<TokenView>()
        val redFigures = game.currentState.figurePositions.keys.zip(figures).toMap()
        click(redFigures.getValue(FigureId(RED, 2)))
        val sailorView = handCards.first()
        click(sailorView)
        assertTrue(sailorView.scaleX > 1)
        click(fields.getValue(rubble))

        assertEquals(rubble, game.currentState.figurePositions[FigureId(RED, 2)])
        assertEquals(6, handCards.size)

        openDetails("Ablagestapel")
        assertDetails("Ausgespielte Karten", 1, sailor)
        root.gameService.moveFigureOntoBaseCamp(FigureId(RED, 1), camp, listOf(compass))
        assertDetails("Ausgespielte Karten", 1, sailor)
        assertEquals(5, handCards.size)
        closeDetails()
        root.gameService.endTurn()
        openDetails("Nachziehstapel")
        assertDetails("Ausgespielte Karten", 0)
        closeDetails()
        root.gameService.endTurn()
        assertEquals(listOf(sailor).map(::face), previews("Ablagestapel").map(::shownFace))
        assertTrue(handCards.none { shownFace(it) == face(compass) })
    }

    /** Purchases appear in the discard strip and in its detail view through the shop refresh. */
    @Test
    fun testBoughtCardAppearsInDiscard() {
        val card = game.currentState.shopSlots.first().last()
        player.coins = card.price.toDouble()
        openDetails("Ablagestapel")
        root.gameService.buyCard(stackIndex = 0, fromMarket = true)

        assertCount("Ablagestapel", 1)
        assertDetails("Ablagestapel", 1, card)
        assertFalse(scene.shopPaneController.isVisible)
    }

    /** Turn changes and game restarts close and clear any open detail of the previous player. */
    @Test
    fun testTurnChangeAndNewGameClearThePreviousCards() {
        player.discardStack.add(compass)
        game.currentState.players[1].discardStack.add(sailor)
        scene.refreshAfterCardPlayed()
        openDetails("Ablagestapel")

        root.gameService.endTurn()

        assertFalse(overlay.isVisible)
        assertOverviewCleared()
        openDetails("Ablagestapel")
        assertDetails("Ablagestapel", 1, sailor)
        assertTrue(handLabel("Blau").isVisible)
        assertEquals("hand_ribbon_blue.png", (colorIndicator.visual as ImageVisual).path)

        startGame()

        assertFalse(overlay.isVisible)
        assertOverviewCleared()
        openDetails("Ablagestapel")
        assertDetails("Ablagestapel", 0)
    }

    /** A modal blocks board actions and never shares the scene with the market. */
    @Test
    fun testDetailsAndMarketAreMutuallyExclusive() {
        player.cards = listOf(compass)
        scene.refreshAfterCardPlayed()
        click(scene.components.filterIsInstance<TokenView>().first())
        click(handCards.single())
        val drawArea = area("Nachziehstapel").components.first()
        click(drawArea)

        clickButton("Markt")
        clickButton("Zug beenden")
        click(fields.getValue(camp))

        assertTrue(overlay.isVisible)
        assertFalse(scene.shopPaneController.isVisible)
        assertEquals(RED, player.color)
        assertEquals(start, game.currentState.figurePositions[FigureId(RED, 1)])
        assertEquals(listOf(compass), player.cards)

        closeDetails()
        clickButton("Markt")
        assertFalse(drawBack.isVisible)
        assertFalse(area("Nachziehstapel").isVisible)
        click(drawArea)
        assertTrue(scene.shopPaneController.isVisible)
        assertFalse(overlay.isVisible)

        val handViews = listOf(hand, handCaption, colorIndicator, handLabel("Rot"))
        assertTrue(handViews.none { it.isVisible })
        scene.refreshAfterCardPlayed()
        assertTrue(handViews.none { it.isVisible })
        scene.shopPaneController.close()
        assertTrue(handViews.all { it.isVisible })
        assertEquals("hand_ribbon_red.png", (colorIndicator.visual as ImageVisual).path)
        assertTrue(drawBack.isVisible)
        assertTrue(area("Nachziehstapel").isVisible)
    }

    /** Checks that distinct previews fit above the discard button without obscuring other cards. */
    private fun assertDiscardPreviewLayout() {
        val cards = previews("Ablagestapel")
        val area = area("Ablagestapel")
        val button = buttonArt("Ablagestapel")
        for (card in cards) {
            assertTrue(card.posX >= 0 && card.posX + card.width <= area.width)
            assertTrue(card.posY >= 0 && card.posY + card.height <= button.posY)
        }
        assertEquals(STACK_CAPTION_GAP, button.posY - cards.maxOf { it.posY + it.height }, 0.001)
        for (row in cards.groupBy { it.posY }.values) {
            assertTrue(row.zipWithNext().all { (first, next) -> first.posX + first.width <= next.posX })
        }
        val firstOfEachRow = cards.distinctBy { it.posY }
        assertTrue(firstOfEachRow.zipWithNext().all { (first, next) -> first.posY + first.height <= next.posY })
    }

    /**
     * Checks the total, images and non-overlapping cell bounds of the visible detail page.
     *
     * @param title The requested section.
     * @param total The total number of cards across all pages.
     * @param visible The expected cards on the current page.
     */
    private fun assertDetails(title: String, total: Int, vararg visible: Card) {
        assertTrue(overlay.isVisible)
        val section = section(title)
        assertTrue(section.components.filterIsInstance<Label>().any { it.text == "($total)" })
        val gallery = gallery(section)
        val cards = gallery.components.filterIsInstance<CardView>()
        assertEquals(visible.map(::face), cards.map(::shownFace))
        for (card in cards) {
            assertTrue(card.posX + card.width <= gallery.width && card.posY + card.height <= gallery.height)
        }
        cards.groupBy { it.posY }.values.forEach { row ->
            assertTrue(row.zipWithNext().all { (first, next) -> first.posX + first.width <= next.posX })
        }
    }

    /** Verifies that the overview presents the four collections in the reference image's grid order. */
    private fun assertOverviewOrder() {
        val artwork = panel.visual as ImageVisual
        val source = ImageIO.read(checkNotNull(javaClass.getResource("/${artwork.path}")))
        assertEquals(source.width, artwork.width)
        assertEquals(source.height, artwork.height)
        assertEquals(source.width.toDouble(), panel.width)
        assertEquals(source.height.toDouble(), panel.height)
        assertEquals(0, artwork.offsetX)
        assertEquals(0, artwork.offsetY)
        assertTrue(panel.components.none { it is Button })
        assertEquals(Visual.EMPTY, panel.components.filterIsInstance<Label>().single().visual)
        val played = section("Ausgespielte Karten")
        val hand = section("Handkarten")
        val draw = section("Nachziehstapel")
        val discard = section("Ablagestapel")
        assertTrue(played.posX < hand.posX && played.posY < draw.posY)
        assertEquals(played.posX, draw.posX)
        assertEquals(hand.posX, discard.posX)
        assertEquals(played.posY, hand.posY)
        assertEquals(draw.posY, discard.posY)
    }

    /** Verifies that hidden galleries retain no cards across game or player changes. */
    private fun assertOverviewCleared() = assertTrue(sections.all { gallery(it).components.isEmpty() })

    /** Returns the detail section matching the given collection title. */
    private fun section(title: String): Pane<*> = sections[DeckSection.entries.single { it.title == title }.ordinal]

    /** Returns only the page contents container of the given detail section. */
    private fun gallery(section: Pane<*>) = section.components.filterIsInstance<Pane<*>>().single()

    /** Reads the quantity overlays in display order. */
    private fun badges(title: String) = gallery(section(title)).components.filterIsInstance<Label>()
        .map { it.text }.filter { it.startsWith("×") }

    /** Returns a navigation arrow scoped to a single collection. */
    private fun arrow(title: String, text: String) =
        section(title).components.filterIsInstance<Button>().single { it.text == text }

    /** Returns the board pane with the named card collection. */
    private fun area(title: String): Pane<*> = scene.components.filterIsInstance<Pane<*>>().single { pane ->
        pane.components.filterIsInstance<Label>().any { it.text.startsWith("$title (") }
    }

    /** Returns the face-up card labels in the given preview area. */
    private fun previews(title: String) = area(title).components.filterIsInstance<Label>()
        .filter { (it.visual as? ImageVisual)?.path == "card_images.png" }

    private fun discardBadges() = area("Ablagestapel").components.filterIsInstance<Label>()
        .filter { it.text.startsWith("×") }

    /** Checks the total printed on the board. */
    private fun assertCount(title: String, count: Int) =
        assertTrue(area(title).components.filterIsInstance<Label>().any { it.text == "$title ($count)" })

    /** Clicks the background of an entire card area. */
    private fun openDetails(title: String) = click(area(title).components.first())

    /** Clicks the transparent hit area over the close icon. */
    private fun closeDetails() = click(panel.components.filterIsInstance<Label>().single())

    /** Identifies an expected card face by its crop in the sprite sheet. */
    private fun face(card: Card) = imageLocation(images.frontImageFor(card.type))

    /** Identifies the face shown on an existing view. */
    private fun shownFace(view: ComponentView) = imageLocation(view.visual as ImageVisual)

    /** Uses crop coordinates and file path to compare displayed images. */
    private fun imageLocation(image: ImageVisual) = Triple(image.path, image.offsetX, image.offsetY)

    /** Sends a left click to a component's existing handler. */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }

    /** Clicks a button on the board. */
    private fun clickButton(text: String) =
        click(scene.components.filterIsInstance<Button>().single { it.text == text })

    private companion object {
        const val FORMER_TABLEAU_Y = 770.0
        const val STACK_CAPTION_GAP = 2.0
        const val FORMER_PLAYED_CENTER_X = 1421
        const val FORMER_PLAYED_BUTTON_CENTER_Y = 640
        const val FORMER_PLAYED_PREVIEW_Y = 700
    }
}
