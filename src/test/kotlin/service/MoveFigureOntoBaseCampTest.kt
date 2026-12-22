package service

import entity.ActiveCard
import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Tests base camp costs, permanent card removal and atomic movement in [GameService.moveFigureOntoBaseCamp]. */
class MoveFigureOntoBaseCampTest {
    private val rootService = RootService()
    private val service = rootService.gameService
    private val game get() = assertNotNull(rootService.currentGame)
    private val state get() = game.currentState
    private val player get() = state.currentPlayer
    private val red = FigureId(RED, 2)
    private val blue = FigureId(BLUE, 1)
    private val start = HexPosition(0, 0)
    private val camp = HexPosition(1, 0)
    private val nextCamp = HexPosition(2, 0)
    private val goal = HexPosition(0, -1)
    private val scout = Card(CardColor.GREEN, CardType.SCOUT, strength = 2, price = 1)
    private val compass = Card(CardColor.PURPLE, CardType.COMPASS, price = 2, isOneTime = true)
    private val sailor = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val pioneer = Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5)
    private var refreshCalls = 0

    /** Starts a two-player game and counts figure and hand notifications. */
    @BeforeTest
    fun setUp() {
        startGame()
        service.addRefreshable(object : Refreshable {
            /** Counts notifications for moved figures. */
            override fun refreshAfterFigureMoved(figure: FigureId) { refreshCalls++ }

            /** Counts notifications for hand changes. */
            override fun refreshAfterCardPlayed() { refreshCalls++ }
        })
    }

    /**
     * Places the second red figure next to the first camp and seeds both history stacks.
     * @param campCode The field code to place at [camp].
     */
    private fun startGame(campCode: String = "C1") {
        val starts = listOf(HexPosition(3, 3), HexPosition(1, -1), start, HexPosition(4, 3))
        val board = starts.associateWith { "J1" } + mapOf(camp to campCode, nextCamp to "C1", goal to "Z")
        service.startGame(
            listOf(RED, BLUE), boardFields = board, startPositions = starts, boardTiles = mapOf(start to 1, camp to 2)
        )
        game.undoStack.add(state.clone())
        player.cards = listOf(scout, compass)
        player.coins = 1.5
        player.playedCards.add(sailor)
        player.discardStack.add(Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1))
        game.redoStack.add(state.clone())
    }

    /** Gives [figure] a played card with strength left for jungle fields. */
    private fun givePool(figure: FigureId = red): ActiveCard =
        ActiveCard(pioneer, figure, 'J', 2).also { state.activeCard = it }

    /** Removes only the selected compass from the game, including through the discard phase. */
    @Test
    fun testRemovesOneTimeActionCardWithoutDrawingAndKeepsEqualHandCard() {
        val outgoing = player
        val otherCompass = compass.copy()
        outgoing.cards = listOf(otherCompass, compass, scout)
        val expected = state.clone().apply {
            currentPlayer.cards = listOf(otherCompass, scout)
            figurePositions[red] = camp
        }

        service.moveFigureOntoBaseCamp(red, camp, listOf(compass))

        assertStateEquals(expected, state)
        assertSame(otherCompass, outgoing.cards[0])
        assertSame(scout, outgoing.cards[1])
        assertSame(sailor, outgoing.playedCards.single())
        assertTrue((state.shopSlots + state.shopSupply).all { stack -> stack.none { it === compass } })

        service.endTurn()

        assertEquals(expected.currentPlayer.discardStack + sailor, outgoing.discardStack)
        assertTrue(outgoing.playedCards.isEmpty())
        // the end of the turn fills the hand of 2 cards up to 4 from the draw stack
        assertEquals(expected.currentPlayer.drawStack.drop(2), outgoing.drawStack)
    }

    /** Pays C2 to C4 by count with two distinct scouts, a cartographer and a treasure chest. */
    @Test
    fun testPaysEachHigherStrengthWithExactlyItsSymbolCount() {
        val cards = listOf(
            scout, scout.copy(), Card(CardColor.PURPLE, CardType.CARTOGRAPHER, price = 4),
            Card(CardColor.YELLOW, CardType.TREASURE_CHEST, strength = 4, price = 3, isOneTime = true)
        )
        for (cost in 2..4) {
            startGame("C$cost")
            player.cards = cards + compass
            val expected = state.clone().apply {
                currentPlayer.cards = currentPlayer.cards.drop(cost)
                figurePositions[red] = camp
            }

            service.moveFigureOntoBaseCamp(red, camp, cards.take(cost))

            assertStateEquals(expected, state)
            assertSame(compass, player.cards.last())
        }
    }

    /** Charges each camp separately and rejects reusing the first camp's payment. */
    @Test
    fun testConsecutiveCampsRequireFreshHandCards() {
        service.moveFigureOntoBaseCamp(red, camp, listOf(scout))
        assertRejected(target = nextCamp, cards = listOf(scout))

        service.moveFigureOntoBaseCamp(red, nextCamp, listOf(compass))

        assertEquals(nextCamp, state.figurePositions[red])
        assertTrue(player.cards.isEmpty())
        assertEquals(listOf(sailor), player.playedCards)
        assertEquals(camp, game.undoStack.last().figurePositions[red])
        assertEquals(listOf(compass), game.undoStack.last().currentPlayer.cards)
    }

    /** Both refreshes observe the final position, hand and history, in their usual order. */
    @Test
    fun testSavesOneCompleteSnapshotAndClearsRedoBeforeRefreshing() {
        val olderSnapshot = game.undoStack.single()
        val before = state.clone()
        val expected = before.clone().apply {
            currentPlayer.cards = listOf(scout)
            figurePositions[red] = camp
        }
        val events = mutableListOf<String>()

        /** Checks the live state and history at the instant a refresh is delivered. */
        fun assertCompletedMove() {
            assertStateEquals(expected, state)
            assertEquals(2, game.undoStack.size)
            assertSame(olderSnapshot, game.undoStack.first())
            assertStateEquals(before, game.undoStack.last())
            assertTrue(game.redoStack.isEmpty())
        }
        service.addRefreshable(object : Refreshable {
            /** Checks that only the second red figure was reported after the action. */
            override fun refreshAfterFigureMoved(figure: FigureId) {
                assertEquals(red, figure)
                assertCompletedMove()
                events.add("figure")
            }

            /** Checks that the hand refresh observes the same completed action. */
            override fun refreshAfterCardPlayed() {
                assertCompletedMove()
                events.add("hand")
            }
        })

        service.moveFigureOntoBaseCamp(red, camp, listOf(compass))

        assertEquals(listOf("figure", "hand"), events)
    }

    /** Rejects selections immediately below and above the required count. */
    @Test
    fun testRejectsUnderpaymentAndOverpayment() {
        assertRejected(cards = emptyList())
        assertRejected(cards = listOf(scout, compass))
        startGame("C2")
        assertRejected(cards = listOf(scout))
    }

    /** A second selection must be a distinct instance from the active player's hand. */
    @Test
    fun testRejectsDuplicateAndForeignCardEvenWithEqualCardsInHand() {
        startGame("C2")
        player.cards = listOf(scout, scout.copy())
        val foreignCard = scout.copy()
        state.players[1].cards = listOf(foreignCard)

        assertRejected(cards = listOf(scout, scout))
        assertRejected(cards = listOf(scout, foreignCard))
    }

    /** A card already played cannot pay even if its equal is still available. */
    @Test
    fun testRejectsAnAlreadyPlayedCard() {
        player.cards = listOf(sailor.copy())

        assertRejected(cards = listOf(sailor))
    }

    /** Only an active player's existing figure still on the board can enter the camp. */
    @Test
    fun testRejectsOpposingUnknownAndArrivedFigures() {
        assertRejected(figure = blue)
        assertRejected(figure = FigureId(RED, 3))
        service.moveFigure(red, goal)
        assertRejected()
    }

    /** Rejects a camp two steps away and a neighboring position outside the board. */
    @Test
    fun testRejectsNonAdjacentAndMissingFields() {
        assertRejected(target = nextCamp)
        assertRejected(target = HexPosition(-1, 0))
    }

    /** Both a friendly and an opposing figure block the destination. */
    @Test
    fun testRejectsCampOccupiedByEitherPlayer() {
        for (occupant in listOf(FigureId(RED, 1), blue)) {
            startGame()
            state.figurePositions[occupant] = camp

            assertRejected()
        }
    }

    /** Clearing a blockade and entering the camp behind it require separate payments. */
    @Test
    fun testBlockadeMustBeClearedBeforePayingForTheCamp() {
        state.blockades.add(Blockade(1, "J1", boardBefore = 1))
        assertRejected()

        service.clearBlockade(listOf(scout), red, camp)
        assertNotNull(state.activeCard)
        service.moveFigureOntoBaseCamp(red, camp, listOf(compass))

        assertEquals(camp, state.figurePositions[red])
        assertEquals(listOf(sailor, scout), player.playedCards)
        assertTrue(player.cards.isEmpty())
    }

    /** Landscape, rubble and mountain fields cannot be entered by removing cards. */
    @Test
    fun testRejectsOtherTerrain() {
        for (code in listOf("J1", "R1", "M")) {
            startGame(code)
            assertRejected()
        }
    }

    /** Rejects missing, zero, signed, nonnumeric, padded and unsupported strengths. */
    @Test
    fun testRejectsInvalidCampCodes() {
        val invalidCosts = mapOf("C" to 1, "C0" to 0, "C-1" to 1, "C+1" to 1, "CX" to 1, "C01" to 1, "C5" to 5)
        for ((code, count) in invalidCosts) {
            startGame(code)
            player.cards = List(count) { scout.copy() }

            assertRejected(cards = player.cards)
        }
    }

    /** Reports a missing game before any movement or hand notification. */
    @Test
    fun testRejectsMoveWithoutRunningGame() {
        rootService.currentGame = null

        assertFailsWith<IllegalStateException> { service.moveFigureOntoBaseCamp(red, camp, listOf(scout)) }

        assertNull(rootService.currentGame)
        assertEquals(0, refreshCalls)
    }

    /** Paying for a base camp plays another card, so the strength left before can not be used anymore. */
    @Test
    fun testRemainingStrengthIsLostAfterPayingBaseCamp() {
        givePool()

        service.moveFigureOntoBaseCamp(red, camp, listOf(scout))

        assertNull(state.activeCard)
        assertFailsWith<IllegalArgumentException> { service.moveFigureWithRemainingStrength(red, start) }
        assertEquals(camp, state.figurePositions[red])
    }

    /** It does not matter which figure pays: the strength of the other figure is dropped as well. */
    @Test
    fun testPayingBaseCampDropsTheStrengthOfTheOtherFigure() {
        givePool(FigureId(RED, 1))

        service.moveFigureOntoBaseCamp(red, camp, listOf(scout))

        assertNull(state.activeCard)
    }

    /** A rejected payment keeps the active card. */
    @Test
    fun testRejectedBaseCampPaymentKeepsTheActiveCard() {
        val before = givePool()

        assertRejected(cards = emptyList())

        assertEquals(before, state.activeCard)
    }

    /** The state saved for undo still holds the active card that is dropped. */
    @Test
    fun testUndoHistoryKeepsTheDroppedActiveCard() {
        val before = givePool()

        service.moveFigureOntoBaseCamp(red, camp, listOf(scout))

        assertEquals(before, game.undoStack.last().activeCard)
    }

    /** The views hear that the strength is gone, after the figure and the cards. */
    @Test
    fun testViewsAreToldWhenPayingBaseCampDropsTheActiveCard() {
        givePool()
        val events = mutableListOf<String>()
        service.addRefreshable(object : Refreshable {
            override fun refreshAfterFigureMoved(figure: FigureId) {
                events.add("figure")
            }

            override fun refreshAfterCardPlayed() {
                events.add("hand")
            }

            override fun refreshAfterRemainingStrengthChanged() {
                events.add("strength")
            }
        })

        service.moveFigureOntoBaseCamp(red, camp, listOf(scout))

        assertEquals(listOf("figure", "hand", "strength"), events)
    }

    /** Without an active card nobody is told about the strength. */
    @Test
    fun testPayingBaseCampWithoutActiveCardTellsNobodyAboutTheStrength() {
        var calls = 0
        service.addRefreshable(object : Refreshable {
            override fun refreshAfterRemainingStrengthChanged() {
                calls++
            }
        })

        service.moveFigureOntoBaseCamp(red, camp, listOf(scout))

        assertEquals(0, calls)
    }

    /**
     * Checks that rejection preserves the live state, hand instances, both histories and refresh count.
     * @param figure The requested figure.
     * @param target The requested destination.
     * @param cards The selected payment.
     */
    private fun assertRejected(figure: FigureId = red, target: HexPosition = camp, cards: List<Card> = listOf(scout)) {
        val before = state.clone()
        val hand = player.cards.toList()
        val undo = game.undoStack.map { it.clone() }
        val redo = game.redoStack.map { it.clone() }
        val callsBefore = refreshCalls

        assertFailsWith<IllegalArgumentException> { service.moveFigureOntoBaseCamp(figure, target, cards) }

        assertStateEquals(before, state)
        hand.zip(player.cards).forEach { (original, current) -> assertSame(original, current) }
        assertEquals(undo.size, game.undoStack.size)
        assertEquals(redo.size, game.redoStack.size)
        undo.zip(game.undoStack).forEach { (previous, current) -> assertStateEquals(previous, current) }
        redo.zip(game.redoStack).forEach { (previous, current) -> assertStateEquals(previous, current) }
        assertEquals(callsBefore, refreshCalls)
    }

    /**
     * Compares the complete state, including properties outside the data class constructors.
     * @param expected The independently prepared state.
     * @param actual The live state or history entry.
     */
    private fun assertStateEquals(expected: GameState, actual: GameState) {
        assertEquals(expected, actual)
        assertEquals(expected.currentPlayerIndex, actual.currentPlayerIndex)
        expected.players.zip(actual.players).forEach { (before, after) ->
            assertEquals(before.coins, after.coins)
            assertEquals(before.drawStack, after.drawStack)
            assertEquals(before.discardStack, after.discardStack)
            assertEquals(before.playedCards, after.playedCards)
            assertEquals(before.collectedBlockades, after.collectedBlockades)
        }
    }
}
