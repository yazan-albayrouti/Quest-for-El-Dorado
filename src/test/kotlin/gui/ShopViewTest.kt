package gui

import entity.Card
import entity.CardColor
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
import tools.aqua.bgw.visual.ImageVisual
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests the shop in the [GameScene] with clicks on the cards. The player has a researcher and a traveler.
 */
class ShopViewTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    /** The shop is the only pane that contains buttons. */
    private val shop: Pane<*>
        get() = scene.components.filterIsInstance<Pane<*>>().first { pane -> pane.components.any { it is Button } }

    /** The text that shows the coins of the player. */
    private val coins: String
        get() = shop.components.filterIsInstance<Label>().first { it.text.startsWith("Münzen") }.text

    /** The hint below the buttons that tells the player the next step. */
    private val hint: String
        get() = shop.components.filterIsInstance<Label>().first { it.posY == 745.0 }.text

    private val buyButton: Button
        get() = shop.components.filterIsInstance<Button>().first { it.text == "Kaufen" }

    /** The hand cards on the right side of the shop. */
    private val handViews: List<CardView>
        get() = shop.components.filterIsInstance<CardView>().filter { it.posX >= 1190 }

    /** The top cards of the stacks in the market from left to right. */
    private val marketViews: List<CardView>
        get() = shop.components.filterIsInstance<CardView>().filter { it.posX < 1190 && it.posY == 565.0 }

    /** Starts a game and opens the shop before every test. */
    @BeforeTest
    fun openShop() {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions
        )
        state.currentPlayer.cards = listOf(
            Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1),
            Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
        )
        clickButton("Markt")
    }

    /**
     * Clicks a component with the left mouse button.
     *
     * @param view The component to click.
     */
    private fun click(view: ComponentView) {
        checkNotNull(view.onMouseClicked)(MouseEvent(MouseButtonType.LEFT_BUTTON, 0, 0))
    }

    /**
     * Clicks the button on the scene with the given text.
     *
     * @param text The text of the button.
     */
    private fun clickButton(text: String) = click(scene.components.filterIsInstance<Button>().first { it.text == text })

    /** Reopening the market shows each player's own balance and enables buying with saved coins. */
    @Test
    fun testMarketShowsSavedCoinsOnTheNextOwnTurn() {
        click(handViews[0])
        click(handViews[1])
        click(shop.components.filterIsInstance<Button>().single { it.text == "Verkaufen" })
        assertEquals("Münzen: 1½", coins)

        rootService.gameService.endTurn()
        clickButton("Markt")
        assertEquals("Münzen: 0", coins)
        rootService.gameService.endTurn()
        clickButton("Markt")
        assertEquals("Münzen: 1½", coins)
        click(marketViews[0])

        assertEquals("Münzen: 1½ von 1", coins)
        assertFalse(buyButton.isDisabled)
        click(buyButton)
        assertEquals("Münzen: ½", coins)
        assertTrue(buyButton.isDisabled)
    }

    /** The coins follow the chosen cards, and a card can only be bought when the coins are enough. */
    @Test
    fun testCoinsFollowTheChosenCards() {
        assertEquals("Münzen: 0", coins)

        // the scout in the first market place costs 1 coin
        click(marketViews[0])
        assertEquals("Münzen: 0 von 1", coins)

        click(handViews[0])
        assertEquals("Münzen: ½ von 1", coins)
        assertTrue(buyButton.isDisabled)

        click(handViews[1])
        assertEquals("Münzen: 1½ von 1", coins)
        assertFalse(buyButton.isDisabled)

        click(handViews[1])
        assertEquals("Münzen: ½ von 1", coins)
        assertTrue(buyButton.isDisabled)
    }

    /** Selling the chosen cards removes them from the shop, and the coins stay the same as shown before. */
    @Test
    fun testSellingKeepsTheShownCoins() {
        click(marketViews[0])
        click(handViews[0])
        click(handViews[1])
        assertEquals("Münzen: 1½ von 1", coins)

        click(shop.components.filterIsInstance<Button>().first { it.text == "Verkaufen" })

        assertEquals("Münzen: 1½ von 1", coins)
        assertTrue(handViews.isEmpty())
        assertFalse(buyButton.isDisabled)
    }

    /** When a propeller plane is chosen to pay, the shop tells the player that it leaves the game afterwards. */
    @Test
    fun testShopWarnsThatThePropellerPlaneLeavesTheGame() {
        state.currentPlayer.cards = listOf(
            Card(CardColor.WHITE, CardType.PROP_PLANE, strength = 4, price = 4, isOneTime = true)
        )
        clickButton("Markt")
        click(marketViews[0])

        click(handViews[0])

        assertEquals("Münzen: 4 von 1", coins)
        assertEquals("Einmal-Karte: kommt danach aus dem Spiel.", hint)
    }

    /**
     * Returns the texts of the labels in the shop at the given place.
     *
     * @param x The left edge of the place.
     * @param y The upper edge of the place.
     *
     * @return The texts of the labels that start there.
     */
    private fun labelsAt(x: Double, y: Double): List<String> =
        shop.components.filterIsInstance<Label>().filter { it.posX == x && it.posY == y }.map { it.text }

    /** An empty market place is marked as free, where its stack lay before. */
    @Test
    fun testEmptyMarketPlaceIsMarkedAsFree() {
        state.shopSlots[2].clear()

        clickButton("Markt")

        assertEquals(listOf("Platz frei"), labelsAt(380.0, 565.0))
        assertEquals(5, marketViews.map { it.posX }.distinct().size)
    }

    /** A stack of the supply that has moved into the market leaves an empty place in the supply. */
    @Test
    fun testMovedSupplyStackLeavesAnEmptyPlace() {
        state.shopSlots[0].clear()
        rootService.shopService.moveSupplyStackToMarket(9)

        clickButton("Markt")

        assertEquals(listOf("Leer"), labelsAt(555.0, 290.0))
        assertTrue(labelsAt(30.0, 565.0).none { it == "Platz frei" })
    }

    /**
     * While the shop is open, a stack that moves from the supply into the market is shown there at once:
     * the free place and the old supply place change, and a chosen supply stack stays chosen.
     */
    @Test
    fun testOpenShopShowsTheMovedStack() {
        state.shopSlots[1].clear()
        clickButton("Markt")
        val price = state.shopSupply[4].last().price
        click(shop.components.filterIsInstance<CardView>().first { it.posX == 730.0 && it.posY == 80.0 })

        rootService.shopService.moveSupplyStackToMarket(4)

        assertTrue(labelsAt(205.0, 565.0).none { it == "Platz frei" })
        assertEquals(listOf("Leer"), labelsAt(730.0, 80.0))
        assertEquals("Münzen: 0 von $price", coins)
    }

    /**
     * When a stack moves from the supply into the market while the shop is open, the marketplace shows
     * the stack's top card immediately, without any animation.
     */
    @Test
    fun testMovedStackAppearsInTheMarketAtOnce() {
        state.shopSlots[3].clear()
        clickButton("Markt")
        val top = state.shopSupply[7].last()

        rootService.shopService.moveSupplyStackToMarket(7)

        val view = shop.components.filterIsInstance<CardView>().single { it.posX == 555.0 && it.posY == 565.0 }
        val expected = CardImageLoader().frontImageFor(top.type)
        val shown = view.frontVisual as ImageVisual
        assertEquals(
            listOf(expected.path, expected.offsetX, expected.offsetY),
            listOf(shown.path, shown.offsetX, shown.offsetY)
        )
    }

    /** Buying a supply card with the button moves the rest of its stack onto the free market place. */
    @Test
    fun testBuyingFromTheSupplyFillsTheFreePlace() {
        state.shopSlots[0].clear()
        state.currentPlayer.coins = 10.0
        clickButton("Markt")
        click(shop.components.filterIsInstance<CardView>().first { it.posX == 30.0 && it.posY == 80.0 })

        click(buyButton)

        assertEquals(listOf("Leer"), labelsAt(30.0, 80.0))
        assertTrue(labelsAt(30.0, 565.0).none { it == "Platz frei" })
        assertEquals(2, state.shopSlots[0].size)
    }

    /** Opening the shop again starts without chosen cards. */
    @Test
    fun testReopeningStartsWithoutAChoice() {
        click(marketViews[0])
        click(handViews[1])

        clickButton("Markt")

        assertEquals("Münzen: 0", coins)
        assertTrue(buyButton.isDisabled)
    }

    /** The draw stack is hidden behind the open shop, and an empty draw stack stays hidden afterwards. */
    @Test
    fun testDrawStackIsHiddenWhenItIsEmptyOrTheShopIsOpen() {
        val drawStack = scene.components.filterIsInstance<CardView>().first()
        assertFalse(drawStack.isVisible)

        rootService.gameService.endTurn()
        assertTrue(drawStack.isVisible)

        state.currentPlayer.drawStack.clear()
        clickButton("Markt")
        rootService.gameService.endTurn()
        rootService.gameService.endTurn()
        assertFalse(drawStack.isVisible)
    }
}
