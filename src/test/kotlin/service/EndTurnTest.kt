package service

import entity.ActiveCard
import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.Player
import entity.PlayerColor
import entity.PlayerType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Tests for the function [GameService.endTurn].
 */
class EndTurnTest {

    /** Cards with different strengths, so the order of drawn cards can be checked. */
    private val greenOne = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val greenTwo = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)
    private val blueOne = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val yellowOne = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val yellowTwo = Card(CardColor.YELLOW, CardType.PHOTOGRAPHER, strength = 2)

    /**
     * Small helper that counts how often the end turn refresh was called and remembers the winners of the game end.
     */
    private class TestRefreshable : Refreshable {
        var endTurnCalls = 0
        val winners = mutableListOf<Player>()

        override fun refreshAfterEndTurn() {
            endTurnCalls++
        }

        override fun refreshAfterGameEnd(ranking: List<Player>) {
            winners.add(ranking.first())
        }
    }

    /**
     * Starts a game with three players, so the tests can end turns.
     */
    private fun startGameWithThreePlayers(): RootService {
        val rootService = RootService()
        rootService.gameService.startGame(
            listOf(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.WHITE),
            listOf(PlayerType.LOCAL, PlayerType.LOCAL, PlayerType.LOCAL)
        )
        return rootService
    }

    /**
     * After ending the turn the next player is at turn and the refresh is called once.
     */
    @Test
    fun testEndTurnGoesToNextPlayer() {
        val rootService = startGameWithThreePlayers()
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)

        rootService.gameService.endTurn()

        val state = assertNotNull(rootService.currentGame).currentState
        assertEquals(1, state.currentPlayerIndex)
        assertEquals(PlayerColor.BLUE, state.currentPlayer.color)
        assertEquals(1, refreshable.endTurnCalls)
    }

    /**
     * After the last player the first player is at turn again.
     */
    @Test
    fun testEndTurnAfterLastPlayer() {
        val rootService = startGameWithThreePlayers()

        repeat(3) { rootService.gameService.endTurn() }

        val state = assertNotNull(rootService.currentGame).currentState
        assertEquals(0, state.currentPlayerIndex)
        assertEquals(PlayerColor.RED, state.currentPlayer.color)
    }

    /** Ending a turn keeps the board positions and discards the movement history. */
    @Test
    fun testEndTurnClearsUndoAndRedoHistory() {
        val rootService = RootService()
        val redStart = HexPosition(0, 0)
        val redTarget = HexPosition(1, 0)
        val blueStart = HexPosition(2, 0)
        val starts = listOf(redStart, blueStart, HexPosition(3, 0), HexPosition(4, 0))
        val boardFields = (starts + redTarget).associateWith { "J1" }
        val redFigure = FigureId(PlayerColor.RED, 1)
        rootService.gameService.startGame(
            listOf(PlayerColor.RED, PlayerColor.BLUE),
            listOf(PlayerType.LOCAL, PlayerType.LOCAL),
            boardFields,
            starts
        )
        val game = assertNotNull(rootService.currentGame)
        val positions = game.currentState.figurePositions.toMap()
        rootService.gameService.moveFigure(redFigure, redTarget)
        game.redoStack.add(game.currentState.clone())

        rootService.gameService.endTurn()

        assertTrue(game.undoStack.isEmpty())
        assertTrue(game.redoStack.isEmpty())
        assertEquals(
            positions + (redFigure to redTarget),
            game.currentState.figurePositions
        )
    }

    /** Discards only the outgoing player's played cards and preserves their hand and draw stack. */
    @Test
    fun testEndTurnDiscardsOnlyOutgoingPlayersPlayedCards() {
        val rootService = startGameWithThreePlayers()
        val state = assertNotNull(rootService.currentGame).currentState
        val outgoing = state.currentPlayer
        val incoming = state.players[1]
        val hand = outgoing.cards.toList()
        val draw = outgoing.drawStack.toList()
        val existingDiscard = Card(CardColor.YELLOW, CardType.TRAVELER)
        val played = listOf(
            Card(CardColor.BLUE, CardType.SAILOR),
            Card(CardColor.PURPLE, CardType.COMPASS, isOneTime = true)
        )
        outgoing.discardStack.add(existingDiscard)
        outgoing.playedCards.addAll(played)
        val incomingCards = incoming.cards.toList()

        rootService.gameService.endTurn()

        assertEquals(incoming, state.currentPlayer)
        assertEquals(listOf(existingDiscard) + played, outgoing.discardStack)
        assertTrue(outgoing.playedCards.isEmpty())
        assertEquals(hand, outgoing.cards)
        assertEquals(draw, outgoing.drawStack)
        assertEquals(incomingCards, incoming.cards)
        assertTrue(incoming.discardStack.isEmpty())
    }

    /** The outgoing player's unspent half coin remains theirs. */
    @Test
    fun testEndTurnKeepsUnspentCoinsWithTheirOwner() {
        val rootService = startGameWithThreePlayers()
        val state = assertNotNull(rootService.currentGame).currentState
        val outgoing = state.currentPlayer
        val incoming = state.players[1]
        outgoing.coins = 0.5
        incoming.coins = 2.0

        rootService.gameService.endTurn()

        assertSame(incoming, state.currentPlayer)
        assertEquals(0.5, outgoing.coins)
        assertEquals(2.0, incoming.coins)
        assertEquals(0.0, state.players[2].coins)
    }

    /** Ending a turn with no coins keeps the balance at zero. */
    @Test
    fun testEndTurnKeepsAnEmptyBalance() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer

        rootService.gameService.endTurn()

        assertEquals(0.0, outgoing.coins)
    }

    /** Only the remainder after a purchase survives the end of the turn, and the purchase limit resets. */
    @Test
    fun testEndTurnKeepsPurchaseRemainderAndResetsPurchaseLimit() {
        val rootService = startGameWithThreePlayers()
        val state = assertNotNull(rootService.currentGame).currentState
        val outgoing = state.currentPlayer
        outgoing.coins = 3.5
        rootService.gameService.buyCard(stackIndex = 0, fromMarket = true)
        assertTrue(outgoing.hasBoughtCard)

        rootService.gameService.endTurn()

        assertEquals(2.5, outgoing.coins)
        assertFalse(outgoing.hasBoughtCard)
    }

    /** The next own turn can spend saved and newly earned coins and still permits only one purchase. */
    @Test
    fun testPlayerCanBuyAgainInNextTurn() {
        val rootService = startGameWithThreePlayers()
        val service = rootService.gameService
        val state = assertNotNull(rootService.currentGame).currentState
        val player = state.currentPlayer
        player.cards = listOf(greenOne, greenTwo, blueOne, yellowTwo)
        player.coins = 3.5
        service.buyCard(stackIndex = 0, fromMarket = true)

        repeat(3) { service.endTurn() }
        assertSame(player, state.currentPlayer)
        assertEquals(2.5, player.coins)
        service.sellCards(setOf(0))
        assertEquals(3.0, player.coins)
        service.buyCard(stackIndex = 0, fromMarket = true)
        val discardAfterPurchase = player.discardStack.toList()
        assertFailsWith<IllegalArgumentException> { service.buyCard(stackIndex = 0, fromMarket = true) }

        assertTrue(player.hasBoughtCard)
        assertEquals(2.0, player.coins)
        assertEquals(1, player.playedCards.size)
        assertEquals(2, player.discardStack.size)
        assertEquals(discardAfterPurchase, player.discardStack)
        assertEquals(1, state.shopSlots[0].size)
    }

    /**
     * With fewer than four hand cards, the hand is filled up to four from the top of the draw stack.
     */
    @Test
    fun testEndTurnFillsHandToFour() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne, blueOne)
        outgoing.drawStack.clear()
        outgoing.drawStack.addAll(listOf(yellowOne, greenTwo, yellowTwo))

        rootService.gameService.endTurn()

        assertEquals(listOf(greenOne, blueOne, yellowOne, greenTwo), outgoing.cards)
        assertEquals(listOf(yellowTwo), outgoing.drawStack)
    }

    /**
     * If draw stack and discard stack together have too few cards, all of them are drawn.
     */
    @Test
    fun testEndTurnDrawsOnlyRemainingCards() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne)
        outgoing.drawStack.clear()
        outgoing.drawStack.add(yellowOne)
        outgoing.discardStack.clear()
        outgoing.discardStack.add(greenTwo)

        rootService.gameService.endTurn()

        assertEquals(listOf(greenOne, yellowOne, greenTwo), outgoing.cards)
        assertTrue(outgoing.drawStack.isEmpty())
        assertTrue(outgoing.discardStack.isEmpty())
    }

    /**
     * With four hand cards, no card is drawn.
     */
    @Test
    fun testEndTurnWithFullHandDrawsNothing() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        val hand = outgoing.cards
        val stack = outgoing.drawStack.toList()

        rootService.gameService.endTurn()

        assertEquals(4, hand.size)
        assertEquals(hand, outgoing.cards)
        assertEquals(stack, outgoing.drawStack)
    }

    /**
     * With an empty draw stack, the turn still ends and the next player is at turn.
     */
    @Test
    fun testEndTurnWithEmptyDrawAndDiscardStack() {
        val rootService = startGameWithThreePlayers()
        val state = assertNotNull(rootService.currentGame).currentState
        val outgoing = state.currentPlayer
        outgoing.cards = listOf(greenOne)
        outgoing.drawStack.clear()
        outgoing.discardStack.clear()

        rootService.gameService.endTurn()

        assertEquals(PlayerColor.BLUE, state.currentPlayer.color)
        assertEquals(listOf(greenOne), outgoing.cards)
    }

    /**
     * The drawn cards go to the player whose turn ends, and the hands and draw stacks
     * of the other players stay as they are.
     */
    @Test
    fun testEndTurnDrawsForOutgoingPlayerOnly() {
        val rootService = startGameWithThreePlayers()
        val state = assertNotNull(rootService.currentGame).currentState
        val outgoing = state.currentPlayer
        val others = state.players.filter { it != outgoing }
        val otherHands = others.map { it.cards }
        val otherStacks = others.map { it.drawStack.toList() }
        outgoing.cards = listOf(greenOne)

        rootService.gameService.endTurn()

        assertEquals(4, outgoing.cards.size)
        assertEquals(otherHands, others.map { it.cards })
        assertEquals(otherStacks, others.map { it.drawStack.toList() })
    }

    /**
     * Ending a turn discards played cards, preserves coins, and allows buying again in the next turn.
     * If the draw stack is empty after drawing, the discard stack
     * (with the played cards) is shuffled into it even though the hand is full.
     */
    @Test
    fun testEndTurnStillDiscardsAndResets() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne)
        outgoing.playedCards.add(blueOne)
        outgoing.drawStack.clear()
        outgoing.drawStack.addAll(listOf(yellowOne, greenTwo, yellowTwo))
        outgoing.discardStack.clear()
        outgoing.coins = 2.5
        outgoing.hasBoughtCard = true

        rootService.gameService.endTurn()

        assertEquals(listOf(greenOne, yellowOne, greenTwo, yellowTwo), outgoing.cards)
        assertEquals(listOf(blueOne), outgoing.drawStack)
        assertTrue(outgoing.discardStack.isEmpty())
        assertTrue(outgoing.playedCards.isEmpty())
        assertEquals(2.5, outgoing.coins)
        assertFalse(outgoing.hasBoughtCard)
    }

    /**
     * If the draw stack runs out, the discard stack is shuffled into it and the hand is filled up to four.
     */
    @Test
    fun testEndTurnReshufflesDiscardWhenDrawStackRunsOut() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne)
        outgoing.playedCards.clear()
        outgoing.drawStack.clear()
        outgoing.drawStack.add(yellowOne)
        outgoing.discardStack.clear()
        outgoing.discardStack.addAll(listOf(greenTwo, yellowTwo, blueOne))

        rootService.gameService.endTurn()

        assertEquals(4, outgoing.cards.size)
        assertEquals(listOf(greenOne, yellowOne), outgoing.cards.take(2))
        assertTrue(outgoing.discardStack.isEmpty())
        assertEquals(1, outgoing.drawStack.size)
        assertEquals(
            setOf(greenTwo, yellowTwo, blueOne),
            (outgoing.cards.drop(2) + outgoing.drawStack).toSet()
        )
    }

    /**
     * Cards played in this turn are discarded before drawing, so they can be drawn again
     * when the draw stack is empty.
     */
    @Test
    fun testEndTurnCanDrawPlayedCardsAfterReshuffle() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne)
        outgoing.playedCards.clear()
        outgoing.playedCards.add(blueOne)
        outgoing.drawStack.clear()
        outgoing.discardStack.clear()

        rootService.gameService.endTurn()

        assertEquals(listOf(greenOne, blueOne), outgoing.cards)
        assertTrue(outgoing.playedCards.isEmpty())
        assertTrue(outgoing.discardStack.isEmpty())
    }

    /**
     * With more than four hand cards, no card is drawn, and a draw stack that still has cards
     * is not refilled from the discard stack.
     */
    @Test
    fun testEndTurnWithMoreThanFourCardsDrawsNothing() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne, blueOne, yellowOne, greenTwo, yellowTwo)
        outgoing.playedCards.clear()
        outgoing.discardStack.clear()
        val stack = outgoing.drawStack.toList()
        assertTrue(stack.isNotEmpty())

        rootService.gameService.endTurn()

        assertEquals(listOf(greenOne, blueOne, yellowOne, greenTwo, yellowTwo), outgoing.cards)
        assertEquals(stack, outgoing.drawStack)
        assertTrue(outgoing.discardStack.isEmpty())
    }

    /**
     * With more than four hand cards and an empty draw stack, the discard stack is shuffled
     * into the draw stack, but no card is drawn.
     */
    @Test
    fun testEndTurnWithMoreThanFourCardsAndEmptyDrawStackReshuffles() {
        val rootService = startGameWithThreePlayers()
        val outgoing = assertNotNull(rootService.currentGame).currentState.currentPlayer
        outgoing.cards = listOf(greenOne, blueOne, yellowOne, greenTwo, yellowTwo)
        outgoing.playedCards.clear()
        val discarded = outgoing.drawStack.toList()
        assertTrue(discarded.isNotEmpty())
        outgoing.discardStack.clear()
        outgoing.discardStack.addAll(discarded)
        outgoing.drawStack.clear()

        rootService.gameService.endTurn()

        assertEquals(listOf(greenOne, blueOne, yellowOne, greenTwo, yellowTwo), outgoing.cards)
        assertSameCards(discarded, outgoing.drawStack)
        assertTrue(outgoing.discardStack.isEmpty())
    }

    /**
     * Ending a turn without a running game is not possible.
     */
    @Test
    fun testEndTurnWithoutGame() {
        val rootService = RootService()

        assertFailsWith<IllegalStateException> {
            rootService.gameService.endTurn()
        }
    }

    /**
     * Starts a game without a board and puts every figure on its own field, so nobody has arrived yet.
     * With two players everyone has two figures, otherwise one.
     *
     * @param colors The colors of the players in turn order.
     * @return The root service of the game, with a [TestRefreshable] added.
     */
    private fun startGameWithFigures(vararg colors: PlayerColor): Pair<RootService, TestRefreshable> {
        val rootService = RootService()
        rootService.gameService.startGame(colors.toList())
        val state = assertNotNull(rootService.currentGame).currentState
        val figuresPerPlayer = if (colors.size == 2) 2 else 1
        for ((row, color) in colors.withIndex()) {
            for (number in 1..figuresPerPlayer) {
                state.figurePositions[FigureId(color, number)] = HexPosition(number, row)
            }
        }
        val refreshable = TestRefreshable()
        rootService.gameService.addRefreshable(refreshable)
        return rootService to refreshable
    }

    /**
     * Lets a figure arrive in El Dorado after all figures that have arrived before.
     *
     * @param rootService The root service of the game.
     * @param color The color of the figure.
     * @param number The number of the figure.
     */
    private fun arrive(rootService: RootService, color: PlayerColor, number: Int = 1) {
        val state = assertNotNull(rootService.currentGame).currentState
        state.figurePositions.remove(FigureId(color, number))
        state.arrivedFigures.add(FigureId(color, number))
    }

    /**
     * Without an arrived player the game goes on round after round.
     */
    @Test
    fun testNoGameEndWithoutArrivedPlayer() {
        val (rootService, refreshable) = startGameWithFigures(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.WHITE)

        repeat(6) { rootService.gameService.endTurn() }

        assertEquals(6, refreshable.endTurnCalls)
        assertEquals(0, refreshable.winners.size)
    }

    /**
     * If the first player arrives, the other players still have their turn in the last round.
     * The game ends when the first player would be at turn again.
     */
    @Test
    fun testLastRoundIsPlayedToTheEnd() {
        val (rootService, refreshable) = startGameWithFigures(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.WHITE)
        arrive(rootService, PlayerColor.RED)

        rootService.gameService.endTurn()
        rootService.gameService.endTurn()
        assertEquals(2, refreshable.endTurnCalls)
        assertEquals(0, refreshable.winners.size)

        rootService.gameService.endTurn()
        assertEquals(2, refreshable.endTurnCalls)
        assertEquals(PlayerColor.RED, refreshable.winners.single().color)
    }

    /**
     * If the last player of the round arrives, everyone had the same number of turns, so the game ends at once.
     */
    @Test
    fun testGameEndsAtOnceWhenLastPlayerArrives() {
        val (rootService, refreshable) = startGameWithFigures(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.WHITE)
        repeat(2) { rootService.gameService.endTurn() }
        arrive(rootService, PlayerColor.WHITE)

        rootService.gameService.endTurn()

        assertEquals(2, refreshable.endTurnCalls)
        assertEquals(PlayerColor.WHITE, refreshable.winners.single().color)
    }

    /**
     * With two players the first arrived figure does not start the last round, only the second one does.
     */
    @Test
    fun testTwoPlayersNeedBothFiguresForLastRound() {
        val (rootService, refreshable) = startGameWithFigures(PlayerColor.RED, PlayerColor.BLUE)
        arrive(rootService, PlayerColor.RED, 1)
        repeat(2) { rootService.gameService.endTurn() }
        assertEquals(0, refreshable.winners.size)

        arrive(rootService, PlayerColor.RED, 2)
        rootService.gameService.endTurn()
        assertEquals(0, refreshable.winners.size)

        rootService.gameService.endTurn()
        assertEquals(PlayerColor.RED, refreshable.winners.single().color)
    }

    /**
     * If several players arrive in the same round, the tie rules decide, here the blockade of the second player.
     */
    @Test
    fun testArrivalsInSameRoundUseTieRules() {
        val (rootService, refreshable) = startGameWithFigures(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.WHITE)
        arrive(rootService, PlayerColor.RED)
        rootService.gameService.endTurn()
        arrive(rootService, PlayerColor.BLUE)
        assertNotNull(rootService.currentGame).currentState.players[1].collectedBlockades
            .add(Blockade(2, "V1", boardBefore = 2))

        repeat(2) { rootService.gameService.endTurn() }

        assertEquals(PlayerColor.BLUE, refreshable.winners.single().color)
    }

    /** The strength that is left of the card played last does not last into the next turn. */
    @Test
    fun testEndTurnDropsTheRemainingStrength() {
        val rootService = startGameWithThreePlayers()
        val state = assertNotNull(rootService.currentGame).currentState
        state.activeCard = ActiveCard(greenOne, FigureId(PlayerColor.RED, 1), 'J', 3)

        rootService.gameService.endTurn()

        assertNull(state.activeCard)
    }

    /** The strength is dropped as well when the turn that ends the game is ended. */
    @Test
    fun testEndTurnDropsTheRemainingStrengthWhenTheGameEnds() {
        val (rootService, refreshable) = startGameWithFigures(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.WHITE)
        val state = assertNotNull(rootService.currentGame).currentState
        arrive(rootService, PlayerColor.RED)
        repeat(2) { rootService.gameService.endTurn() }
        state.activeCard = ActiveCard(greenOne, FigureId(PlayerColor.RED, 1), 'J', 2)

        rootService.gameService.endTurn()

        assertEquals(1, refreshable.winners.size)
        assertNull(state.activeCard)
    }

    /** Asserts that both lists contain the same cards, ignoring their order. */
    private fun <T> assertSameCards(expected: List<T>, actual: List<T>) =
        assertEquals(expected.groupingBy { it }.eachCount(), actual.groupingBy { it }.eachCount())
}
