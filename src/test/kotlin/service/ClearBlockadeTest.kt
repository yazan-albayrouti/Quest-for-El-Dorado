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
import kotlin.test.assertTrue

/**
 * Tests how [GameService.clearBlockade] clears a blockade and how [GameService.moveFigure] respects blockades.
 *
 * The test board has one row with the field in front of the blockade on board 1 and two fields behind it
 * on board 2. The first red figure starts in front of the blockade, the other figures start in another row
 * far away. There is one blockade, between the boards 1 and 2; each test chooses its condition.
 */
class ClearBlockadeTest {

    private val inFront = HexPosition(0, 0)
    private val behind = HexPosition(1, 0)
    private val furtherBehind = HexPosition(2, 0)
    private val otherStarts = List(3) { HexPosition(it, 4) }

    private val redFigure = FigureId(RED, 1)
    private val blueFigure = FigureId(BLUE, 1)

    private val greenOne = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val greenTwo = Card(CardColor.GREEN, CardType.SCOUT, strength = 2)
    private val blueTwo = Card(CardColor.BLUE, CardType.CAPTAIN, strength = 2)
    private val whiteTwo = Card(CardColor.WHITE, CardType.ADVENTURER, strength = 2)
    private val yellowOne = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val pioneer = Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5)

    private lateinit var rootService: RootService

    /** The state of the running game. */
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState

    /**
     * Starts a two-player game on the test board before every test.
     */
    @BeforeTest
    fun startGame() {
        rootService = RootService()
        val fields = listOf(inFront, behind, furtherBehind) + otherStarts
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = fields.associateWith { "J1" },
            startPositions = listOf(inFront) + otherStarts,
            blockadeCount = 1,
            boardTiles = mapOf(behind to 2, furtherBehind to 2) + (listOf(inFront) + otherStarts).associateWith { 1 }
        )
    }

    /**
     * Puts a blockade with the given condition between the boards 1 and 2 and gives the red player the cards.
     *
     * @param fieldCode The condition of the blockade.
     * @param hand The hand cards of the red player.
     *
     * @return The blockade on the board.
     */
    private fun prepare(fieldCode: String, vararg hand: Card): Blockade {
        val blockade = Blockade(number = 5, fieldCode = fieldCode, boardBefore = 1)
        state.blockades.clear()
        state.blockades.add(blockade)
        state.currentPlayer.cards = hand.toList()
        return blockade
    }

    /**
     * A figure can not step over a blockade that is still on the board, also not with a fitting card.
     */
    @Test
    fun testBlockadeStopsTheFigure() {
        prepare("J1", greenTwo)

        assertFailsWith<IllegalArgumentException> { rootService.gameService.moveFigure(redFigure, behind) }
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(greenTwo, redFigure, behind)
        }
        assertEquals(inFront, state.figurePositions[redFigure])
    }

    /**
     * A fitting card clears the blockade: it leaves the board and belongs to the player, the card is played,
     * and the figure stays in front of the blockade, because nobody may stand on it.
     */
    @Test
    fun testFittingCardClearsTheBlockade() {
        val blockade = prepare("J2", greenTwo, yellowOne)

        rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, behind)

        assertTrue(state.blockades.isEmpty())
        assertEquals(listOf(blockade), state.currentPlayer.collectedBlockades)
        assertEquals(listOf(yellowOne), state.currentPlayer.cards)
        assertEquals(listOf(greenTwo), state.currentPlayer.playedCards)
        assertTrue(state.currentPlayer.discardStack.isEmpty())
        assertEquals(inFront, state.figurePositions[redFigure])
    }

    /**
     * After the blockade is cleared, the way to the next board is free: the figure steps over with another card.
     */
    @Test
    fun testWayIsFreeAfterClearing() {
        prepare("J2", greenTwo, greenOne)

        rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, behind)
        rootService.gameService.moveFigureWithCard(greenOne, redFigure, behind)

        assertEquals(behind, state.figurePositions[redFigure])
    }

    /**
     * A white joker fits every jungle, river and village blockade, like on a field.
     */
    @Test
    fun testJokerClearsTheBlockade() {
        prepare("J2", whiteTwo)

        rootService.gameService.clearBlockade(listOf(whiteTwo), redFigure, behind)

        assertTrue(state.blockades.isEmpty())
    }

    /**
     * A card that is stronger than the blockade keeps the rest for the figure that cleared it.
     */
    @Test
    fun testCardKeepsItsRemainingStrengthAfterClearing() {
        prepare("J2", pioneer)

        rootService.gameService.clearBlockade(listOf(pioneer), redFigure, behind)

        assertEquals(ActiveCard(pioneer, redFigure, 'J', 3), state.activeCard)
    }

    /**
     * The remaining strength pays for the step over the cleared blockade, without another card.
     */
    @Test
    fun testRemainingStrengthPaysTheStepBehindTheBlockade() {
        prepare("J2", pioneer)
        rootService.gameService.clearBlockade(listOf(pioneer), redFigure, behind)

        rootService.gameService.moveFigureWithRemainingStrength(redFigure, behind)

        assertEquals(behind, state.figurePositions[redFigure])
        assertEquals(ActiveCard(pioneer, redFigure, 'J', 2), state.activeCard)
    }

    /**
     * A card that is exactly enough for the blockade leaves nothing.
     */
    @Test
    fun testExactCardLeavesNoStrengthAfterClearing() {
        prepare("J2", greenTwo)

        rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, behind)

        assertEquals(ActiveCard(greenTwo, redFigure, 'J', 0), state.activeCard)
    }

    /**
     * A white card is bound to the terrain type of the blockade, here the river.
     */
    @Test
    fun testWhiteCardIsBoundToTheTerrainOfTheBlockade() {
        prepare("W1", whiteTwo)

        rootService.gameService.clearBlockade(listOf(whiteTwo), redFigure, behind)

        assertEquals(ActiveCard(whiteTwo, redFigure, 'W', 1), state.activeCard)
    }

    /**
     * The card that clears a blockade replaces the active card from before.
     */
    @Test
    fun testClearingReplacesTheActiveCard() {
        prepare("J1", pioneer)
        state.activeCard = ActiveCard(whiteTwo, redFigure, 'V', 2)

        rootService.gameService.clearBlockade(listOf(pioneer), redFigure, behind)

        assertEquals(ActiveCard(pioneer, redFigure, 'J', 4), state.activeCard)
    }

    /**
     * Clearing a rubble blockade plays other cards, so the strength that was left of the card before is lost.
     */
    @Test
    fun testRubbleBlockadeDropsTheActiveCard() {
        prepare("R1", yellowOne)
        state.activeCard = ActiveCard(whiteTwo, redFigure, 'V', 2)

        rootService.gameService.clearBlockade(listOf(yellowOne), redFigure, behind)

        assertNull(state.activeCard)
    }

    /**
     * The strength that was left of the card before can not be used after a rubble blockade was cleared.
     */
    @Test
    fun testRemainingStrengthIsLostAfterClearingRubble() {
        prepare("R1", yellowOne)
        state.activeCard = ActiveCard(greenTwo, redFigure, 'J', 2)
        rootService.gameService.clearBlockade(listOf(yellowOne), redFigure, behind)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithRemainingStrength(redFigure, behind)
        }

        assertEquals(inFront, state.figurePositions[redFigure])
    }

    /**
     * The views hear that the strength is gone, after the blockade and the cards.
     */
    @Test
    fun testViewsAreToldWhenRubbleBlockadeDropsTheActiveCard() {
        val events = mutableListOf<String>()
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterBlockadeCleared(blockade: Blockade) {
                events += "blockade"
            }

            override fun refreshAfterCardPlayed() {
                events += "card"
            }

            override fun refreshAfterRemainingStrengthChanged() {
                events += "strength"
            }
        })
        prepare("R1", yellowOne)
        state.activeCard = ActiveCard(whiteTwo, redFigure, 'V', 2)

        rootService.gameService.clearBlockade(listOf(yellowOne), redFigure, behind)

        assertEquals(listOf("blockade", "card", "strength"), events)
    }

    /**
     * Without an active card nobody is told about the strength when a rubble blockade is cleared.
     */
    @Test
    fun testRubbleBlockadeWithoutActiveCardTellsNobodyAboutTheStrength() {
        var calls = 0
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterRemainingStrengthChanged() {
                calls++
            }
        })
        prepare("R1", yellowOne)

        rootService.gameService.clearBlockade(listOf(yellowOne), redFigure, behind)

        assertEquals(0, calls)
    }

    /**
     * A rejected clearing of a rubble blockade keeps the active card.
     */
    @Test
    fun testRejectedRubbleClearingKeepsTheActiveCard() {
        prepare("R2", yellowOne)
        val before = ActiveCard(whiteTwo, redFigure, 'V', 2)
        state.activeCard = before

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.clearBlockade(listOf(yellowOne), redFigure, behind)
        }

        assertEquals(before, state.activeCard)
    }

    /**
     * A rejected clearing does not change the active card.
     */
    @Test
    fun testRejectedClearingKeepsTheActiveCard() {
        prepare("J2", greenOne)
        val before = ActiveCard(whiteTwo, redFigure, 'V', 2)
        state.activeCard = before

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.clearBlockade(listOf(greenOne), redFigure, behind)
        }

        assertEquals(before, state.activeCard)
    }

    /**
     * The state before clearing is saved for undo, including the active card from before.
     */
    @Test
    fun testUndoHistoryKeepsTheOldActiveCardWhenClearing() {
        prepare("J1", pioneer)
        val before = ActiveCard(whiteTwo, redFigure, 'V', 2)
        state.activeCard = before

        rootService.gameService.clearBlockade(listOf(pioneer), redFigure, behind)

        assertEquals(before, assertNotNull(rootService.currentGame).undoStack.last().activeCard)
    }

    /**
     * The views hear about the remaining strength after the blockade and the played card.
     */
    @Test
    fun testViewsAreToldAboutTheStrengthAfterClearing() {
        val events = mutableListOf<String>()
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterBlockadeCleared(blockade: Blockade) {
                events += "blockade"
            }

            override fun refreshAfterCardPlayed() {
                events += "card"
            }

            override fun refreshAfterRemainingStrengthChanged() {
                events += "strength"
            }
        })
        prepare("J2", pioneer)

        rootService.gameService.clearBlockade(listOf(pioneer), redFigure, behind)

        assertEquals(listOf("blockade", "card", "strength"), events)
    }

    /**
     * A card of another terrain, a card that is too weak or two cards together do not clear a jungle blockade,
     * and nothing changes.
     */
    @Test
    fun testWrongCardsDoNotClearTheBlockade() {
        val blockade = prepare("J2", blueTwo, greenOne, greenTwo)
        val gameService = rootService.gameService

        assertFailsWith<IllegalArgumentException> { gameService.clearBlockade(listOf(blueTwo), redFigure, behind) }
        assertFailsWith<IllegalArgumentException> { gameService.clearBlockade(listOf(greenOne), redFigure, behind) }
        assertFailsWith<IllegalArgumentException> {
            gameService.clearBlockade(listOf(greenOne, greenTwo), redFigure, behind)
        }

        assertEquals(listOf(blockade), state.blockades)
        assertEquals(3, state.currentPlayer.cards.size)
        assertTrue(state.currentPlayer.collectedBlockades.isEmpty())
    }

    /**
     * A rubble blockade only counts the cards: R2 needs two cards of any kind, one card is not enough.
     */
    @Test
    fun testRubbleBlockadeNeedsAsManyCardsAsItsStrength() {
        prepare("R2", yellowOne, blueTwo)
        val gameService = rootService.gameService

        assertFailsWith<IllegalArgumentException> { gameService.clearBlockade(listOf(yellowOne), redFigure, behind) }
        gameService.clearBlockade(listOf(yellowOne, blueTwo), redFigure, behind)

        assertTrue(state.blockades.isEmpty())
        assertTrue(state.currentPlayer.cards.isEmpty())
        assertEquals(listOf(yellowOne, blueTwo), state.currentPlayer.playedCards)
    }

    /** The cards that paid for a blockade go onto the discard stack at the end of the turn, like all played cards. */
    @Test
    fun testPayingCardsAreDiscardedAtTheEndOfTheTurn() {
        prepare("J2", greenTwo)
        val player = state.currentPlayer
        player.drawStack.add(greenOne)
        rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, behind)

        rootService.gameService.endTurn()

        assertEquals(listOf(greenTwo), player.discardStack)
        assertTrue(player.playedCards.isEmpty())
    }

    /**
     * A blockade also stops a figure that pays for the rubble field behind it.
     * After the blockade is cleared, the rubble field can be entered with another card.
     */
    @Test
    fun testBlockadeInFrontOfRubble() {
        prepare("J2", greenTwo, yellowOne)
        val game = assertNotNull(rootService.currentGame)
        rootService.currentGame = game.copy(boardFields = game.boardFields + (behind to "R1"))
        val gameService = rootService.gameService

        assertFailsWith<IllegalArgumentException> {
            gameService.moveFigureWithCards(redFigure, behind, listOf(yellowOne))
        }
        assertEquals(inFront, state.figurePositions[redFigure])

        gameService.clearBlockade(listOf(greenTwo), redFigure, behind)
        gameService.moveFigureWithCards(redFigure, behind, listOf(yellowOne))

        assertEquals(behind, state.figurePositions[redFigure])
        assertEquals(listOf(greenTwo, yellowOne), state.currentPlayer.playedCards)
    }

    /**
     * Only cards from the hand can pay, and the same card can not pay twice.
     */
    @Test
    fun testCardsHaveToBeInTheHand() {
        prepare("R2", yellowOne)
        val gameService = rootService.gameService

        assertFailsWith<IllegalArgumentException> { gameService.clearBlockade(listOf(greenTwo), redFigure, behind) }
        assertFailsWith<IllegalArgumentException> {
            gameService.clearBlockade(listOf(yellowOne, yellowOne), redFigure, behind)
        }
    }

    /**
     * There is nothing to clear between two fields of the same board.
     */
    @Test
    fun testNoBlockadeThere() {
        prepare("J1", greenTwo)
        rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, behind)
        state.currentPlayer.cards = listOf(greenOne)
        rootService.gameService.moveFigureWithCard(greenOne, redFigure, behind)
        state.currentPlayer.cards = listOf(greenTwo)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, furtherBehind)
        }
    }

    /**
     * Only the current player can clear a blockade, with a figure of the own color.
     */
    @Test
    fun testOnlyTheCurrentPlayerCanClear() {
        prepare("J1", greenTwo)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.clearBlockade(listOf(greenTwo), blueFigure, behind)
        }
    }

    /**
     * Clearing a blockade saves the state before, so it can be undone like a move.
     */
    @Test
    fun testClearingCanBeUndone() {
        val blockade = prepare("J1", greenTwo)
        val game = assertNotNull(rootService.currentGame)
        val undoSize = game.undoStack.size

        rootService.gameService.clearBlockade(listOf(greenTwo), redFigure, behind)

        assertEquals(undoSize + 1, game.undoStack.size)
        assertEquals(listOf(blockade), game.undoStack.last().blockades)
    }

    /**
     * Without a running game no blockade can be cleared.
     */
    @Test
    fun testNoGameIsAnError() {
        assertFailsWith<IllegalStateException> {
            RootService().gameService.clearBlockade(listOf(greenTwo), redFigure, behind)
        }
    }
}
