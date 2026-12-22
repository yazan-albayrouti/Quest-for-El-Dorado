package service

import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.GameState
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import entity.PurchaseHint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests [CardInfoService.describe]: the fixed texts of the purple cards and what they would bring right now.
 */
class CardInfoServiceTest {

    private val rootService = RootService()
    private val service = rootService.cardInfoService

    private val state: GameState get() = checkNotNull(rootService.currentGame).currentState

    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
    private val cartographer = Card(CardColor.PURPLE, CardType.CARTOGRAPHER, price = 4)
    private val transmitter = Card(CardColor.PURPLE, CardType.TRANSMITTER, price = 4, isOneTime = true)
    private val scientist = Card(CardColor.PURPLE, CardType.SCIENTIST, price = 4)
    private val native = Card(CardColor.PURPLE, CardType.NATIVE, price = 5)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    /** Starts a game for two players without a board. */
    private fun startGame() = rootService.gameService.startGame(playerColors = listOf(RED, BLUE))

    /**
     * Starts a game on a small board: the red figures stand on (0, 0) and (2, 0), the blue ones on (1, 0)
     * and (3, 0), and (1, 1) is a mountain next to the red figure on (2, 0).
     *
     * @param extraFields More fields of the board.
     */
    private fun startGameOnBoard(extraFields: Map<HexPosition, String>) {
        val starts = (0..3).map { HexPosition(it, 0) }
        val fields = starts.withIndex().associate { (index, position) -> position to "S${index + 1}" } +
            mapOf(HexPosition(1, 1) to "M", HexPosition(5, 0) to "J1") + extraFields
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = fields,
            startPositions = starts
        )
    }

    /** Only purple cards are described. */
    @Test
    fun testOtherCardsHaveNoDescription() {
        assertNull(service.describe(researcher))
        assertNull(service.describe(Card(CardColor.WHITE, CardType.PROP_PLANE, strength = 4, price = 4)))
    }

    /** Every purple card has a name, its price, an effect and a tip, and the texts stay short. */
    @Test
    fun testEveryPurpleCardIsDescribed() {
        val purpleTypes = listOf(
            CardType.TRANSMITTER, CardType.CARTOGRAPHER, CardType.COMPASS,
            CardType.SCIENTIST, CardType.TRAVEL_LOG, CardType.NATIVE
        )
        purpleTypes.forEach { type ->
            val info = assertNotNull(service.describe(Card(CardColor.PURPLE, type, price = 3)), type.name)
            assertEquals(service.nameOf(type), info.name)
            assertEquals(3, info.price)
            assertFalse(info.isOneTime)
            assertTrue(info.effect.length <= 120, type.name)
            assertTrue(info.tip.length <= 75, type.name)
        }
    }

    /** A one-time card is marked as such with its price, and without a game there is no live hint. */
    @Test
    fun testOneTimeCardWithoutGame() {
        val info = checkNotNull(service.describe(compass))

        assertEquals("Kompass", info.name)
        assertEquals(2, info.price)
        assertTrue(info.isOneTime)
        assertNull(info.liveHint)
    }

    /** The compass tells how many cards it draws from the draw stack. */
    @Test
    fun testCompassCountsTheDrawStack() {
        startGame()
        state.currentPlayer.drawStack.apply { clear(); repeat(5) { add(researcher) } }

        assertEquals("Du ziehst jetzt 3 von 5 Karten in deinem Nachziehstapel.", service.describe(compass)?.liveHint)
    }

    /** With too few cards in the draw stack, the cartographer tells that the discard stack is shuffled. */
    @Test
    fun testCartographerNeedsTheDiscardStack() {
        startGame()
        val player = state.currentPlayer
        player.drawStack.apply { clear(); add(researcher) }
        player.discardStack.apply { clear(); repeat(3) { add(researcher) } }

        assertEquals(
            "Nur noch 1 Karte im Nachziehstapel, dann wird dein Ablagestapel gemischt.",
            service.describe(cartographer)?.liveHint
        )
    }

    /** With almost no cards left, the compass tells how many it can still draw. */
    @Test
    fun testCompassWithAlmostNoCards() {
        startGame()
        val player = state.currentPlayer
        player.drawStack.clear()
        player.discardStack.apply { clear(); add(researcher) }

        assertEquals("Du hast nur noch 1 Karte zum Ziehen.", service.describe(compass)?.liveHint)
    }

    /** The transmitter names the most expensive top card of the shop, and an empty shop. */
    @Test
    fun testTransmitterNamesTheMostExpensiveCard() {
        startGame()
        state.shopSlots.forEach { it.clear() }
        state.shopSupply.forEach { it.clear() }
        state.shopSlots[2].add(Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5))
        state.shopSupply[0].add(Card(CardColor.GREEN, CardType.SCOUT, strength = 2, price = 1))

        assertEquals("Teuerste Karte im Shop: Pionier für 5 Münzen.", service.describe(transmitter)?.liveHint)

        state.shopSlots[2].clear()
        state.shopSupply[0].clear()

        assertEquals("Der Shop ist leer.", service.describe(transmitter)?.liveHint)
    }

    /** The scientist names the weakest hand card; purple cards have no strength and never count. */
    @Test
    fun testScientistNamesTheWeakestCard() {
        startGame()
        val captain = Card(CardColor.BLUE, CardType.CAPTAIN, strength = 3, price = 2)
        state.currentPlayer.cards = listOf(scientist, captain, researcher, compass)

        assertEquals("Schwächste Handkarte: Forscher (Stärke 1).", service.describe(scientist)?.liveHint)

        state.currentPlayer.cards = listOf(scientist, compass)

        assertEquals("Du hast gerade keine Karte zum Entfernen.", service.describe(scientist)?.liveHint)
    }

    /** The native counts the free neighbouring fields, without mountains and fields with a figure. */
    @Test
    fun testNativeCountsFreeNeighbours() {
        startGameOnBoard(mapOf(HexPosition(2, 1) to "J1"))

        assertEquals("Deine Figuren könnten jetzt 1 Nachbarfeld erreichen.", service.describe(native)?.liveHint)
    }

    /** Without a free neighbouring field the native says so, and without a board it says nothing. */
    @Test
    fun testNativeWithoutFreeField() {
        startGameOnBoard(emptyMap())

        assertEquals("Gerade ist kein Nachbarfeld frei.", service.describe(native)?.liveHint)

        startGame()

        assertNull(service.describe(native)?.liveHint)
    }

    /** If the figures can only reach a blockade, the native says that it can be cleared. */
    @Test
    fun testNativeInFrontOfABlockade() {
        val behind = HexPosition(2, 1)
        startGameOnBoard(mapOf(behind to "J1"))
        val game = checkNotNull(rootService.currentGame)
        val tiles = (0..3).associate { HexPosition(it, 0) to 1 } + (behind to 2)
        rootService.currentGame = game.copy(boardTiles = tiles)
        state.blockades.clear()
        state.blockades.add(Blockade(number = 1, fieldCode = "J1", boardBefore = 1))

        assertEquals("Du könntest jetzt eine Barrikade räumen.", service.describe(native)?.liveHint)
    }
    /** The purchase hint counts the coins and the chosen hand cards. */
    @Test
    fun testPurchaseHintCountsTheCoins() {
        startGame()
        state.currentPlayer.coins = 2.0
        val affordable = service.describeInShop(compass, false, emptyList())?.purchase

        assertEquals(PurchaseHint("KAUFBAR · 2 VON 2", true), affordable)

        state.currentPlayer.coins = 0.0
        val traveler = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
        // the traveler pays 1 coin and the researcher half a coin
        val hint = service.describeInShop(compass, false, listOf(traveler, researcher))?.purchase

        assertEquals(PurchaseHint("ES FEHLEN 0,5 MÜNZEN", false), hint)
    }

    /** A supply card is locked while the market is full, and after a purchase nothing more can be bought. */
    @Test
    fun testPurchaseHintLockedAndAlreadyBought() {
        startGame()
        state.currentPlayer.coins = 5.0

        assertEquals(PurchaseHint("GESPERRT", false), service.describeInShop(compass, true, emptyList())?.purchase)

        state.currentPlayer.hasBoughtCard = true

        val bought = service.describeInShop(compass, false, emptyList())?.purchase
        assertEquals(PurchaseHint("SCHON GEKAUFT", false), bought)
    }

    /** Without a game there is no purchase hint, and outside the shop never one. */
    @Test
    fun testNoPurchaseHintOutsideTheShop() {
        assertNull(service.describeInShop(compass, false, emptyList())?.purchase)

        startGame()

        assertNull(service.describe(compass)?.purchase)
        assertNull(service.describeInShop(researcher, false, emptyList()))
    }
}
