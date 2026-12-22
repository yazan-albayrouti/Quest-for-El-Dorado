package service

import entity.ActiveCard
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tests how [GameService.moveFigureWithCards] routes the hand selection from the view. */
class MoveFigureWithCardsTest {
    private val rootService = RootService()
    private val figure = FigureId(RED, 1)
    private val start = HexPosition(0, 0)
    private val jungle = HexPosition(1, 0)
    private val rubble = HexPosition(0, 1)
    private val baseCamp = HexPosition(-1, 0)
    private val green = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val blue = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val game get() = assertNotNull(rootService.currentGame)
    private val player get() = game.currentState.currentPlayer

    /** Places the active figure next to jungle, two-card rubble and a two-symbol base camp. */
    @BeforeTest
    fun setUp() {
        val starts = listOf(start, HexPosition(3, 0), HexPosition(4, 0), HexPosition(5, 0))
        val board = starts.associateWith { "J1" } + mapOf(jungle to "J1", rubble to "R2", baseCamp to "C2")
        rootService.gameService.startGame(listOf(RED, BLUE), boardFields = board, startPositions = starts)
        player.cards = listOf(green, blue)
    }

    /** Routes a single selection on jungle to the existing landscape movement. */
    @Test
    fun testRoutesSingleCardToLandscape() {
        assertEquals(start, game.currentState.figurePositions[figure])

        rootService.gameService.moveFigureWithCards(figure, jungle, listOf(green))

        assertEquals(jungle, game.currentState.figurePositions[figure])
        assertEquals(listOf(blue), player.cards)
        assertEquals(listOf(green), player.playedCards)
    }

    /** Routes two unrelated cards on R2 to rubble payment. */
    @Test
    fun testRoutesTwoCardsToRubble() {
        assertEquals(start, game.currentState.figurePositions[figure])

        rootService.gameService.moveFigureWithCards(figure, rubble, listOf(green, blue))

        assertEquals(rubble, game.currentState.figurePositions[figure])
        assertTrue(player.cards.isEmpty())
        assertEquals(listOf(green, blue), player.playedCards)
    }

    /** Routes a multiple selection on C2 to permanent removal. */
    @Test
    fun testRoutesTwoCardsToBaseCamp() {
        val draw = player.drawStack.toList()

        rootService.gameService.moveFigureWithCards(figure, baseCamp, listOf(green, blue))

        assertEquals(baseCamp, game.currentState.figurePositions[figure])
        assertTrue(player.cards.isEmpty())
        assertTrue(player.playedCards.isEmpty())
        assertTrue(player.discardStack.isEmpty())
        assertEquals(draw, player.drawStack)
    }

    /** Paying for rubble with cards drops the strength that was left of the card before. */
    @Test
    fun testRubblePaymentDropsTheRemainingStrength() {
        game.currentState.activeCard = ActiveCard(blue, figure, 'J', 2)

        rootService.gameService.moveFigureWithCards(figure, rubble, listOf(green, blue))

        assertNull(game.currentState.activeCard)
    }

    /** Paying for a base camp with cards drops the strength that was left of the card before. */
    @Test
    fun testBaseCampPaymentDropsTheRemainingStrength() {
        game.currentState.activeCard = ActiveCard(blue, figure, 'J', 2)

        rootService.gameService.moveFigureWithCards(figure, baseCamp, listOf(green, blue))

        assertNull(game.currentState.activeCard)
    }

    /** Applies the destination's two-card cost even when the view submits a single card. */
    @Test
    fun testRejectsSingleCardForTwoSymbolBaseCamp() = assertRejectedSelection(baseCamp, listOf(green))

    /** Rejects a missing selection for landscape without changing any payment or position. */
    @Test
    fun testRejectsEmptySelectionForLandscape() = assertRejectedSelection(jungle, emptyList())

    /** Rejects multiple hand cards for landscape instead of adding their strengths. */
    @Test
    fun testRejectsMultipleCardsForLandscape() = assertRejectedSelection(jungle, listOf(green, blue))

    /** Reports the missing game before routing the selected cards. */
    @Test
    fun testRejectsMoveWithoutRunningGame() {
        val emptyRoot = RootService()

        assertFailsWith<IllegalStateException> {
            emptyRoot.gameService.moveFigureWithCards(figure, rubble, listOf(green))
        }

        assertNull(emptyRoot.currentGame)
    }

    /**
     * Checks that an invalid hand selection cannot affect the live game or its history.
     *
     * @param target The requested destination.
     * @param selection The invalid selection to submit.
     */
    private fun assertRejectedSelection(target: HexPosition, selection: List<Card>) {
        val before = game.currentState.clone()
        game.redoStack.add(before)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCards(figure, target, selection)
        }

        assertEquals(before, game.currentState)
        assertEquals(before.currentPlayerIndex, game.currentState.currentPlayerIndex)
        assertEquals(before.currentPlayer.drawStack, player.drawStack)
        assertEquals(before.currentPlayer.coins, player.coins)
        assertTrue(player.playedCards.isEmpty())
        assertTrue(player.discardStack.isEmpty())
        assertTrue(game.undoStack.isEmpty())
        assertEquals(listOf(before), game.redoStack)
    }
}
