package gui

import entity.Card
import entity.CardColor
import entity.CardInfo
import entity.CardType
import entity.GameState
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import service.RootService
import tools.aqua.bgw.components.ComponentView
import tools.aqua.bgw.components.gamecomponentviews.CardView
import tools.aqua.bgw.components.layoutviews.Pane
import tools.aqua.bgw.components.uicomponents.Button
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.event.MouseEvent
import tools.aqua.bgw.visual.Visual
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests the panel that explains the purple action cards, in the hand and in the shop.
 */
class CardInfoViewTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    /** The panel above the hand cards. */
    private val handPanel: CardInfoPanel
        get() = scene.components.filterIsInstance<CardInfoPanel>().single()

    /** The shop, the only pane on the scene with buttons inside. */
    private val shop: Pane<*>
        get() = scene.components.filterIsInstance<Pane<*>>().first { pane -> pane.components.any { it is Button } }

    /** The panel inside the shop. */
    private val shopPanel: CardInfoPanel
        get() = shop.components.filterIsInstance<CardInfoPanel>().single()

    /** The hand cards in the fan from left to right. */
    private val handViews: List<CardView>
        get() = scene.components.filterIsInstance<Pane<*>>()
            .first { pane -> pane.components.isNotEmpty() && pane.components.all { it is CardView } }
            .components.filterIsInstance<CardView>()

    /** Starts a game with a compass and a researcher in the hand of the first player. */
    @BeforeTest
    fun startGame() {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions
        )
        state.currentPlayer.cards = listOf(compass, researcher)
        scene.refreshAfterCardPlayed()
    }

    private fun hover(view: ComponentView) = checkNotNull(view.onMouseEntered)(mouse())

    private fun leave(view: ComponentView) = checkNotNull(view.onMouseExited)(mouse())

    private fun mouse() = MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0)

    /** The texts of the labels in a panel. */
    private fun texts(panel: CardInfoPanel) = panel.components.filterIsInstance<Label>().map { it.text }

    /** The panel shows the name, the price, the one-time badge, the effect, the live hint and the tip of a card. */
    @Test
    fun testPanelShowsEverything() {
        val panel = CardInfoPanel()
        val info = CardInfo("Kompass", 2, true, "Ziehe 3 Karten.", "Spiel ihn spät.", "Viel.")

        panel.show(info, Visual.EMPTY, 10.0, 20.0)

        val texts = texts(panel)
        assertTrue("Kompass" in texts)
        assertTrue("Aktionskarte" in texts)
        assertTrue("2" in texts)
        assertTrue("EINMAL-KARTE" in texts)
        // outside the shop there is no purchase pill
        assertTrue(texts.none { it.startsWith("KAUFBAR") || it.startsWith("ES FEHLEN") })
        assertTrue("Ziehe 3 Karten." in texts)
        assertTrue("Jetzt: Viel." in texts)
        assertTrue("Tipp: Spiel ihn spät." in texts)
        assertEquals(info, panel.shownInfo)
        assertEquals(10.0, panel.posX)
        assertEquals(20.0, panel.posY)
    }

    /** A card that stays in the deck gets the other badge, and without a live hint its band stays empty. */
    @Test
    fun testPanelForCardThatStays() {
        val panel = CardInfoPanel()

        panel.show(CardInfo("Kartograph", 4, false, "Ziehe 2 Karten.", "Früh spielen.", null), Visual.EMPTY, 0.0, 0.0)

        val texts = texts(panel)
        assertTrue("BLEIBT IM DECK" in texts)
        assertTrue(texts.none { it.contains("Jetzt") })
    }

    /** The mouse over a purple hand card shows its description above the card, and leaving it hides it. */
    @Test
    fun testPurpleHandCardShowsDescription() {
        val card = handViews.first()

        hover(card)

        val info = assertNotNull(handPanel.shownInfo)
        assertEquals("Kompass", info.name)
        // the live hint is computed for the player whose hand it is
        assertEquals(rootService.cardInfoService.describe(compass)?.liveHint, info.liveHint)
        assertTrue(handPanel.posX >= 0 && handPanel.posX + CardInfoPanel.WIDTH <= scene.width)
        // the panel ends above the card, so it never covers it
        assertTrue(handPanel.posY + CardInfoPanel.HEIGHT <= GuiConstants.HAND_AREA_Y + card.posY)
        // the panel lies above the figures and blockades
        assertEquals(handPanel, scene.components.last())

        leave(card)

        assertNull(handPanel.shownInfo)
    }

    /** Other hand cards show no description. */
    @Test
    fun testGreenHandCardShowsNothing() {
        hover(handViews.last())

        assertNull(handPanel.shownInfo)
    }

    /** In the shop the description of a purple card lies next to its big picture and inside the shop. */
    @Test
    fun testPurpleShopCardShowsDescription() {
        state.shopSlots[0] = mutableListOf(compass)
        checkNotNull(scene.components.filterIsInstance<Button>().first { it.text == "Markt" }.onMouseClicked)(mouse())
        val market = shop.components.filterIsInstance<CardView>().first { it.posX == 30.0 && it.posY == 565.0 }

        hover(market)

        assertEquals("Kompass", shopPanel.shownInfo?.name)
        // the player has no coins yet, so the pill tells what is missing
        assertTrue("ES FEHLEN 2 MÜNZEN" in texts(shopPanel))
        assertTrue(shopPanel.posX >= 0 && shopPanel.posX + CardInfoPanel.WIDTH <= shop.width)
        assertTrue(shopPanel.posY >= 0 && shopPanel.posY + CardInfoPanel.HEIGHT <= shop.height)
        // the hand panel of the board is not shown at the same time
        assertNull(handPanel.shownInfo)

        leave(market)

        assertNull(shopPanel.shownInfo)
    }
    /** A locked supply stack still shows its description. */
    @Test
    fun testLockedSupplyStillShowsDescription() {
        state.shopSupply[0] = mutableListOf(compass)
        checkNotNull(scene.components.filterIsInstance<Button>().first { it.text == "Markt" }.onMouseClicked)(mouse())
        assertTrue(state.shopSlots.none { it.isEmpty() })
        val peek = shop.components.filterIsInstance<Label>()
            .last { it.posX == 30.0 && it.posY == 80.0 && it.onMouseEntered != null }

        hover(peek)

        assertEquals("Kompass", shopPanel.shownInfo?.name)
    }
    /** The description stays inside the shop and does not cover the card. */
    @Test
    fun testShopDescriptionNeverCoversTheCards() {
        state.shopSupply.forEach { it.clear(); it.add(compass) }
        state.shopSlots.forEach { it.clear(); it.add(compass) }
        checkNotNull(scene.components.filterIsInstance<Button>().first { it.text == "Markt" }.onMouseClicked)(mouse())
        val stacks = shop.components.filterIsInstance<CardView>()
            .filter { it.posY == 80.0 || it.posY == 290.0 || it.posY == 565.0 }
        assertEquals(18, stacks.size)

        stacks.forEach { card ->
            hover(card)
            val left = shopPanel.posX
            val right = left + CardInfoPanel.WIDTH
            assertTrue(left >= 0 && right <= shop.width, "x ${card.posX}")
            assertTrue(shopPanel.posY >= 0 && shopPanel.posY + CardInfoPanel.HEIGHT <= shop.height, "y ${card.posY}")
            assertTrue(right <= card.posX || left >= card.posX + card.width, "covers card ${card.posX}")
            leave(card)
        }
    }
}
