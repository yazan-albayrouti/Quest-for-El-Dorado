package service

import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.DoradoGame
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Tests the cards returned by [MovementService.getPlayableCards]. */
class GetPlayableCardsTest {

    /** Services used to prepare the game and query its playable cards. */
    private val root = RootService()

    /** Two separate starts per player, assigned in alternating turn order. */
    private val starts = listOf(HexPosition(0, 0), HexPosition(10, 0), HexPosition(20, 0), HexPosition(30, 0))

    /** Default destination adjacent to the first red figure. */
    private val neighbor = HexPosition(1, 0)

    /** The active player's first figure. */
    private val red = FigureId(RED, 1)

    /** The active player's second figure. */
    private val otherRed = FigureId(RED, 2)

    /** A figure belonging to the opponent. */
    private val blue = FigureId(BLUE, 1)

    /** A jungle card below the J2 strength threshold. */
    private val greenOne = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    /** A jungle card that exactly meets the J2 threshold. */
    private val greenTwo = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)

    /** A jungle card above the J2 threshold. */
    private val greenThree = Card(CardColor.GREEN, CardType.TRAILBLAZER, strength = 3)

    /** A river card that can also clear the test blockade. */
    private val blueOne = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)

    /** A village card. */
    private val yellowOne = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)

    /** A joker below the J2 strength threshold. */
    private val whiteOne = Card(CardColor.WHITE, CardType.JACK_OF_ALL_TRADES, strength = 1)

    /** A joker that exactly meets the J2 threshold. */
    private val whiteTwo = Card(CardColor.WHITE, CardType.ADVENTURER, strength = 2)

    /** An action card that can help pay for a special field. */
    private val purple = Card(CardColor.PURPLE, CardType.COMPASS)

    /** Rejects wrong colors and insufficient strength for both terrain cards and jokers. */
    @Test
    fun testJungleRequiresTheMatchingColorOrJokerAndEnoughStrength() {
        val hand = listOf(greenOne, greenThree, blueOne, whiteOne, whiteTwo, greenTwo)
        startGame(mapOf(neighbor to "J2"), hand)

        val playable = root.movementService.getPlayableCards()

        assertEquals(listOf(greenThree, whiteTwo, greenTwo), playable)
    }

    /** River and village fields accept their own colors and white jokers. */
    @Test
    fun testRiverAndVillageHaveTheirOwnColors() {
        startGame(
            mapOf(neighbor to "W1", HexPosition(-1, 0) to "V1"),
            listOf(greenOne, blueOne, yellowOne, whiteOne, purple)
        )

        val playable = root.movementService.getPlayableCards(red)

        assertEquals(listOf(blueOne, yellowOne, whiteOne), playable)
    }

    /** Occupied, mountainous and distant fields do not provide movement options. */
    @Test
    fun testIgnoresOccupiedMountainsAndDistantFields() {
        val occupied = HexPosition(-1, 0)
        val game = startGame(
            mapOf(occupied to "J1", neighbor to "M", HexPosition(2, 0) to "J1", HexPosition(0, 1) to "W1"),
            listOf(greenOne, blueOne)
        )
        game.currentState.figurePositions[blue] = occupied

        val playable = root.movementService.getPlayableCards(red)

        assertEquals(listOf(blueOne), playable)
    }

    /** A fitting card counts for the field behind a blockade only once the crossing is free. */
    @Test
    fun testOnlyFreeBoardTransitionsCount() {
        val game = startGame(
            mapOf(neighbor to "J1"), listOf(greenOne, blueOne),
            boardTiles = mapOf(starts.first() to 1, neighbor to 2)
        )
        game.currentState.blockades.add(Blockade(1, "W1", boardBefore = 1))

        val blocked = root.movementService.getPlayableCards(red)
        root.gameService.clearBlockade(listOf(blueOne), red, neighbor)
        val opened = root.movementService.getPlayableCards(red)

        assertTrue(blocked.isEmpty())
        assertEquals(listOf(greenOne), opened)
    }

    /** R2 needs two distinct cards and accepts any one of three cards as part of a payment. */
    @Test
    fun testRubbleMakesEveryCardPlayableWhenTheHandIsLargeEnough() {
        val player = startGame(mapOf(neighbor to "R2"), listOf(purple)).currentState.currentPlayer

        val insufficient = root.movementService.getPlayableCards()
        player.cards = listOf(purple, yellowOne)
        val exact = root.movementService.getPlayableCards()
        player.cards = listOf(purple, blueOne, yellowOne)
        val extra = root.movementService.getPlayableCards()

        assertTrue(insufficient.isEmpty())
        assertEquals(listOf(purple, yellowOne), exact)
        assertEquals(listOf(purple, blueOne, yellowOne), extra)
    }

    /** R1 rejects an empty hand and accepts a single card, including an action card. */
    @Test
    fun testOneCardCanPayForRubbleOne() = assertSpecialFieldPayment("R1", 1)

    /** C1 can be entered with any single card. */
    @Test
    fun testOneCardCanPayForBaseCampOne() = assertSpecialFieldPayment("C1", 1)

    /** C2 needs two cards and cannot be entered with just one. */
    @Test
    fun testTwoCardsCanPayForBaseCampTwo() = assertSpecialFieldPayment("C2", 2)

    /** C3 needs three cards and cannot be entered with just two. */
    @Test
    fun testThreeCardsCanPayForBaseCampThree() = assertSpecialFieldPayment("C3", 3)

    /** C4 needs four cards and cannot be entered with just three. */
    @Test
    fun testFourCardsCanPayForBaseCampFour() = assertSpecialFieldPayment("C4", 4)

    /** Invalid special field codes cannot make every card playable. */
    @Test
    fun testInvalidSpecialFieldCodesDoNotCount() {
        startGame(mapOf(neighbor to "R3", HexPosition(-1, 0) to "C5"), List(5) { purple.copy() })

        val playable = root.movementService.getPlayableCards()

        assertTrue(playable.isEmpty())
    }

    /** The default combines the own figures' options, and a figure-specific query narrows them. */
    @Test
    fun testCombinesOwnFiguresAndCanCheckEachSeparately() {
        startGame(
            mapOf(neighbor to "J1", HexPosition(21, 0) to "W1", HexPosition(11, 0) to "V1"),
            listOf(yellowOne, blueOne, greenOne)
        )

        val combined = root.movementService.getPlayableCards()
        val first = root.movementService.getPlayableCards(red)
        val second = root.movementService.getPlayableCards(otherRed)
        val opposing = root.movementService.getPlayableCards(blue)
        val unknown = root.movementService.getPlayableCards(FigureId(RED, 3))

        assertEquals(listOf(blueOne, greenOne), combined)
        assertEquals(listOf(greenOne), first)
        assertEquals(listOf(blueOne), second)
        assertTrue(opposing.isEmpty())
        assertTrue(unknown.isEmpty())
    }

    /** An arrived figure no longer contributes any options to either kind of query. */
    @Test
    fun testArrivalRemovesTheFiguresMovementOptions() {
        val goal = HexPosition(-1, 0)
        val game = startGame(
            mapOf(neighbor to "J1", goal to "Z", HexPosition(21, 0) to "W1"), listOf(greenOne, blueOne)
        )

        val before = root.movementService.getPlayableCards()
        root.gameService.moveFigure(red, goal)
        val after = root.movementService.getPlayableCards()
        val arrived = root.movementService.getPlayableCards(red)

        assertEquals(listOf(greenOne, blueOne), before)
        assertTrue(red in game.currentState.arrivedFigures)
        assertEquals(listOf(blueOne), after)
        assertTrue(arrived.isEmpty())
    }

    /** A goal field accepts a green card or joker with enough machetes. */
    @Test
    fun testGoalHighlightsCardsThatMeetItsMacheteRequirement() {
        startGame(mapOf(neighbor to "Z2"), listOf(greenOne, greenTwo, whiteTwo, blueOne))

        val playable = root.movementService.getPlayableCards()

        assertEquals(listOf(greenTwo, whiteTwo), playable)
    }

    /** The city of El Dorado itself is not a movement destination. */
    @Test
    fun testCityOfElDoradoDoesNotMakeCardsPlayable() {
        startGame(mapOf(neighbor to "E"), listOf(greenTwo, whiteTwo))

        val playable = root.movementService.getPlayableCards()

        assertTrue(playable.isEmpty())
    }

    /** Value-equal cards still count as two separate payment instances. */
    @Test
    fun testKeepsEqualCardsByIdentityAndInHandOrder() {
        val second = purple.copy()
        val player = startGame(mapOf(neighbor to "R2"), listOf(purple, purple)).currentState.currentPlayer

        val repeatedReference = root.movementService.getPlayableCards()
        player.cards = listOf(purple, second)
        val distinctCards = root.movementService.getPlayableCards()

        assertTrue(repeatedReference.isEmpty())
        assertEquals(2, distinctCards.size)
        assertSame(purple, distinctCards[0])
        assertSame(second, distinctCards[1])
    }

    /** Before a game is started, the query returns an empty list. */
    @Test
    fun testReturnsEmptyListWithoutGame() {
        val playable = root.movementService.getPlayableCards()

        assertTrue(playable.isEmpty())
    }

    /** A successful query leaves the game state, original cards, history and refresh count intact. */
    @Test
    fun testQueryDoesNotChangeTheGameOrTriggerRefreshes() {
        val game = startGame(mapOf(neighbor to "J1"), listOf(greenOne, blueOne))
        val state = game.currentState
        val player = state.currentPlayer
        player.coins = 1.5
        player.hasBoughtCard = true
        player.playedCards.add(purple)
        player.discardStack.add(yellowOne)
        game.undoStack.add(state.clone())
        game.redoStack.add(state.clone())
        val before = state.clone()
        val undoEntry = game.undoStack.single()
        val redoEntry = game.redoStack.single()
        val refresh = RefreshCounter()
        root.gameService.addRefreshable(refresh)

        val playable = root.movementService.getPlayableCards()

        assertSame(greenOne, playable.single())
        assertSame(state, game.currentState)
        assertSame(greenOne, player.cards[0])
        assertSame(blueOne, player.cards[1])
        assertStateEquals(before, state)
        assertSame(undoEntry, game.undoStack.single())
        assertSame(redoEntry, game.redoStack.single())
        assertStateEquals(before, undoEntry)
        assertStateEquals(before, redoEntry)
        assertEquals(0, refresh.calls)
    }

    /**
     * Checks that an adjacent special field accepts any card when the hand reaches its cost.
     *
     * @param fieldCode The adjacent special field to test.
     * @param requiredCards The expected minimum number of cards.
     */
    private fun assertSpecialFieldPayment(fieldCode: String, requiredCards: Int) {
        val payment = listOf(purple, greenOne, blueOne, yellowOne).take(requiredCards)
        val player = startGame(mapOf(neighbor to fieldCode), payment.dropLast(1)).currentState.currentPlayer

        val insufficient = root.movementService.getPlayableCards()
        player.cards = payment
        val exact = root.movementService.getPlayableCards()

        assertTrue(insufficient.isEmpty())
        assertEquals(payment, exact)
    }

    /**
     * Starts a game on a small board with fixed figure positions and the requested hand.
     *
     * @param fields The extra field codes by position.
     * @param cards The active player's hand.
     * @param boardTiles The optional tile IDs for the blockade test.
     * @return The prepared game.
     */
    private fun startGame(
        fields: Map<HexPosition, String>,
        cards: List<Card>,
        boardTiles: Map<HexPosition, Int> = emptyMap()
    ): DoradoGame {
        val board = starts.withIndex().associate { (index, position) -> position to "S" + (index + 1) } + fields
        root.gameService.startGame(
            listOf(RED, BLUE), boardFields = board, startPositions = starts, boardTiles = boardTiles
        )
        return checkNotNull(root.currentGame).also { it.currentState.currentPlayer.cards = cards }
    }

    /**
     * Compares a complete state, including mutable properties outside data class equality.
     *
     * @param expected The state snapshot.
     * @param actual The current game or history state.
     */
    private fun assertStateEquals(expected: GameState, actual: GameState) {
        assertEquals(expected, actual)
        assertEquals(expected.currentPlayerIndex, actual.currentPlayerIndex)
        expected.players.zip(actual.players).forEach { (before, after) ->
            assertEquals(before.coins, after.coins)
            assertEquals(before.hasBoughtCard, after.hasBoughtCard)
            assertEquals(before.playedCards, after.playedCards)
            assertEquals(before.drawStack, after.drawStack)
            assertEquals(before.discardStack, after.discardStack)
            assertEquals(before.collectedBlockades, after.collectedBlockades)
        }
    }

    /** Counts all game service refresh notifications. */
    private class RefreshCounter : Refreshable {
        /** The number of received notifications. */
        var calls = 0
            private set

        /** Records a game start. */
        override fun refreshAfterStartGame() { calls++ }

        /**
         * Records a figure movement.
         *
         * @param figure The figure that moved.
         */
        override fun refreshAfterFigureMoved(figure: FigureId) { calls++ }

        /** Records a card play. */
        override fun refreshAfterCardPlayed() { calls++ }

        /** Records the end of a turn. */
        override fun refreshAfterEndTurn() { calls++ }

        /**
         * Records a removed blockade.
         *
         * @param blockade The blockade that was cleared.
         */
        override fun refreshAfterBlockadeCleared(blockade: Blockade) { calls++ }

        /** Records a card sale. */
        override fun refreshAfterCardSold() { calls++ }

        /** Records a card purchase. */
        override fun refreshAfterCardBought() { calls++ }

        /**
         * Records a moved market stack.
         *
         * @param supplyIndex The former supply slot.
         * @param marketIndex The new market slot.
         */
        override fun refreshAfterSupplyStackMoved(supplyIndex: Int, marketIndex: Int) { calls++ }
    }
}
