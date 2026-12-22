package service

import entity.ActiveCard
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.HexPosition
import entity.Player
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tests for [GameService.moveFigureWithCard]. */
class MoveFigureWithCardTest {

    /** Root service with a fresh two-player game for every test. */
    private lateinit var rootService: RootService

    private val redFigure = FigureId(RED, 1)
    private val secondRedFigure = FigureId(RED, 2)
    private val blueFigure = FigureId(BLUE, 1)

    private val green = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)
    private val blue = Card(CardColor.BLUE, CardType.SAILOR, strength = 1)
    private val yellow = Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)
    private val white = Card(CardColor.WHITE, CardType.JACK_OF_ALL_TRADES, strength = 1)

    private val pioneer = Card(CardColor.GREEN, CardType.PIONEER, strength = 5, price = 5)
    private val giantMachete = Card(CardColor.GREEN, CardType.GIANT_MACHETE, strength = 6, price = 3, isOneTime = true)

    /** The first red figure starts here. */
    private val redStart = HexPosition(2, 2)

    /** The six neighbors of [redStart], each with a different kind of field. */
    private val jungle = HexPosition(1, 3)
    private val river = HexPosition(1, 2)
    private val village = HexPosition(3, 2)
    private val strongJungle = HexPosition(1, 1)
    private val rubble = HexPosition(2, 1)
    private val goal = HexPosition(2, 3)

    /** The second red figure starts here, next to a base camp. */
    private val secondRedStart = HexPosition(6, 4)
    private val baseCamp = HexPosition(5, 4)

    /** A square board of jungle fields with special fields around both red figures. */
    private val boardFields = (0..6).flatMap { row ->
        (0..6).map { column -> HexPosition(column, row) }
    }.associateWith { "J1" } + mapOf(
        river to "W1",
        village to "V1",
        strongJungle to "J2",
        rubble to "R1",
        goal to "Z",
        baseCamp to "C1"
    )

    private val state get() = checkNotNull(rootService.currentGame).currentState
    private val redPlayer: Player get() = state.players[0]

    /** Starts a two-player game with red first and gives red a known hand. */
    @BeforeTest
    fun setUp() {
        rootService = RootService()
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = boardFields,
            startPositions = listOf(redStart, HexPosition(6, 0), secondRedStart, HexPosition(6, 6))
        )
        redPlayer.cards = listOf(green, blue, yellow, white)
    }

    /** A green card moves the figure onto a jungle field and stays out of the discard stack until turn end. */
    @Test
    fun testGreenCardMovesOntoJungleAndStaysPlayedUntilTurnEnd() {
        val discardBefore = redPlayer.discardStack.size

        rootService.gameService.moveFigureWithCard(green, redFigure, jungle)

        assertEquals(jungle, state.figurePositions[redFigure])
        assertEquals(listOf(blue, yellow, white), redPlayer.cards)
        assertEquals(discardBefore, redPlayer.discardStack.size)
        assertEquals(listOf(green), redPlayer.playedCards)

        rootService.gameService.endTurn()

        assertEquals(discardBefore + 1, redPlayer.discardStack.size)
        assertEquals(green, redPlayer.discardStack.last())
        assertTrue(redPlayer.playedCards.isEmpty())
    }

    /** A blue card fits a river field. */
    @Test
    fun testBlueCardFitsRiver() {
        rootService.gameService.moveFigureWithCard(blue, redFigure, river)
        assertEquals(river, state.figurePositions[redFigure])
    }

    /** A yellow card fits a village field. */
    @Test
    fun testYellowCardFitsVillage() {
        rootService.gameService.moveFigureWithCard(yellow, redFigure, village)
        assertEquals(village, state.figurePositions[redFigure])
    }

    /** A white card fits every kind of landscape field. */
    @Test
    fun testWhiteCardFitsRiver() {
        rootService.gameService.moveFigureWithCard(white, redFigure, river)
        assertEquals(river, state.figurePositions[redFigure])
    }

    /** A card of the wrong color is rejected and nothing changes. */
    @Test
    fun testRejectsCardOfWrongColor() {
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(green, redFigure, river)
        }
        assertNothingChanged()
    }

    /** A card with less strength than the field is rejected. */
    @Test
    fun testRejectsCardThatIsTooWeak() {
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(green, redFigure, strongJungle)
        }
        assertNothingChanged()
    }

    /** Fields without a matching card, like rubble or a base camp, can not be entered with a single card. */
    @Test
    fun testRejectsFieldsWithoutMatchingCard() {
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(white, redFigure, rubble)
        }
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(white, secondRedFigure, baseCamp)
        }
        assertEquals(secondRedStart, state.figurePositions[secondRedFigure])
        assertNothingChanged()
    }

    /** A machete enters a goal field: the figure goes straight to El Dorado and the goal field is free again. */
    @Test
    fun testMacheteMovesTheFigureToElDorado() {
        rootService.gameService.moveFigureWithCard(green, redFigure, goal)

        assertTrue(redFigure in state.arrivedFigures)
        assertNull(state.figurePositions[redFigure])
        assertTrue(goal !in state.figurePositions.values)
        assertEquals(listOf(green), redPlayer.playedCards)
    }

    /** A joker also enters a goal field, because it can be used as a machete. */
    @Test
    fun testJokerMovesTheFigureToElDorado() {
        rootService.gameService.moveFigureWithCard(white, redFigure, goal)
        assertTrue(redFigure in state.arrivedFigures)
    }

    /** A goal field needs a machete, so a paddle is rejected and nothing changes. */
    @Test
    fun testRejectsGoalWithoutMachete() {
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(blue, redFigure, goal)
        }
        assertNothingChanged()
    }

    /** Several cards can be played in one turn, but a played card is gone from the hand and can not be used again. */
    @Test
    fun testSeveralCardsPerTurnButEachCardOnlyOnce() {
        rootService.gameService.moveFigureWithCard(green, redFigure, jungle)
        rootService.gameService.moveFigureWithCard(white, secondRedFigure, HexPosition(5, 5))

        assertEquals(jungle, state.figurePositions[redFigure])
        assertEquals(HexPosition(5, 5), state.figurePositions[secondRedFigure])
        assertEquals(listOf(blue, yellow), redPlayer.cards)
        assertTrue(redPlayer.discardStack.isEmpty())
        assertEquals(listOf(green, white), redPlayer.playedCards)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(green, redFigure, HexPosition(0, 4))
        }
        assertEquals(jungle, state.figurePositions[redFigure])
        assertEquals(listOf(blue, yellow), redPlayer.cards)
        assertEquals(listOf(green, white), redPlayer.playedCards)
    }

    /** After the turn ends, the next player can play a card again. */
    @Test
    fun testNextPlayerCanPlayAgainAfterEndTurn() {
        rootService.gameService.moveFigureWithCard(green, redFigure, jungle)
        rootService.gameService.endTurn()

        val bluePlayer = state.currentPlayer
        bluePlayer.cards = listOf(green)
        rootService.gameService.moveFigureWithCard(green, blueFigure, HexPosition(5, 0))
        assertEquals(HexPosition(5, 0), state.figurePositions[blueFigure])
    }

    /** A card that is not in the hand of the current player is rejected. */
    @Test
    fun testRejectsCardThatIsNotInHand() {
        redPlayer.cards = listOf(yellow)
        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(green, redFigure, jungle)
        }
        assertNothingChanged(listOf(yellow))
    }

    /** A card with more strength than the field needs keeps the rest for further moves. */
    @Test
    fun testCardKeepsItsRemainingStrength() {
        redPlayer.cards = listOf(pioneer)

        rootService.gameService.moveFigureWithCard(pioneer, redFigure, jungle)

        assertEquals(ActiveCard(pioneer, redFigure, 'J', 4), state.activeCard)
    }

    /** A one-time card keeps its remaining strength as well. */
    @Test
    fun testOneTimeCardKeepsItsRemainingStrength() {
        redPlayer.cards = listOf(giantMachete)

        rootService.gameService.moveFigureWithCard(giantMachete, redFigure, jungle)

        assertEquals(ActiveCard(giantMachete, redFigure, 'J', 5), state.activeCard)
    }

    /** A field with a higher strength leaves less. */
    @Test
    fun testStrongerFieldLeavesLessStrength() {
        redPlayer.cards = listOf(pioneer)

        rootService.gameService.moveFigureWithCard(pioneer, redFigure, strongJungle)

        assertEquals(ActiveCard(pioneer, redFigure, 'J', 3), state.activeCard)
    }

    /** A card that is exactly enough leaves nothing. */
    @Test
    fun testExactCardLeavesNoStrength() {
        rootService.gameService.moveFigureWithCard(green, redFigure, jungle)

        assertEquals(ActiveCard(green, redFigure, 'J', 0), state.activeCard)
    }

    /** A figure that arrives in El Dorado loses the strength that is left. */
    @Test
    fun testArrivalDropsTheActiveCard() {
        redPlayer.cards = listOf(pioneer)

        rootService.gameService.moveFigureWithCard(pioneer, redFigure, goal)

        assertTrue(redFigure in state.arrivedFigures)
        assertNull(state.activeCard)
    }

    /** A new card replaces the remaining strength of the card before. */
    @Test
    fun testNewCardReplacesTheRemainingStrength() {
        redPlayer.cards = listOf(pioneer, green)

        rootService.gameService.moveFigureWithCard(pioneer, redFigure, jungle)
        rootService.gameService.moveFigureWithCard(green, secondRedFigure, HexPosition(5, 5))

        assertEquals(ActiveCard(green, secondRedFigure, 'J', 0), state.activeCard)
    }

    /** A rejected move does not change the remaining strength. */
    @Test
    fun testRejectedMoveKeepsTheActiveCard() {
        redPlayer.cards = listOf(pioneer, blue)
        rootService.gameService.moveFigureWithCard(pioneer, redFigure, jungle)

        assertFailsWith<IllegalArgumentException> {
            rootService.gameService.moveFigureWithCard(blue, secondRedFigure, HexPosition(5, 5))
        }

        assertEquals(ActiveCard(pioneer, redFigure, 'J', 4), state.activeCard)
    }

    /** The state before the move is saved for undo, including the active card from before. */
    @Test
    fun testUndoHistoryKeepsTheOldActiveCard() {
        redPlayer.cards = listOf(pioneer)
        state.activeCard = ActiveCard(white, redFigure, 'J', 2)

        rootService.gameService.moveFigureWithCard(pioneer, redFigure, jungle)

        val undo = checkNotNull(rootService.currentGame).undoStack.last()
        assertEquals(ActiveCard(white, redFigure, 'J', 2), undo.activeCard)
    }

    /** The views hear about the new remaining strength once, after the figure and the card. */
    @Test
    fun testRefreshesAfterRemainingStrengthChanged() {
        val events = mutableListOf<String>()
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterFigureMoved(figure: FigureId) {
                events += "moved"
            }

            override fun refreshAfterCardPlayed() {
                events += "card"
            }

            override fun refreshAfterRemainingStrengthChanged() {
                events += "strength"
            }
        })

        rootService.gameService.moveFigureWithCard(green, redFigure, jungle)

        assertEquals(listOf("moved", "card", "strength"), events)
    }

    /** The GUI is told about the played card after the figure moved. */
    @Test
    fun testRefreshesAfterCardPlayed() {
        val events = mutableListOf<String>()
        rootService.gameService.addRefreshable(object : Refreshable {
            override fun refreshAfterFigureMoved(figure: FigureId) {
                events += "moved"
            }

            override fun refreshAfterCardPlayed() {
                events += "card"
            }
        })

        rootService.gameService.moveFigureWithCard(green, redFigure, jungle)

        assertEquals(listOf("moved", "card"), events)
    }

    /** Without a running game the move is not possible. */
    @Test
    fun testRejectsMoveWithoutGame() {
        assertFailsWith<IllegalStateException> {
            RootService().gameService.moveFigureWithCard(green, redFigure, jungle)
        }
    }

    /**
     * Checks that a rejected move left the game as it was.
     *
     * @param hand The hand the red player should still have.
     */
    private fun assertNothingChanged(hand: List<Card> = listOf(green, blue, yellow, white)) {
        assertEquals(redStart, state.figurePositions[redFigure])
        assertEquals(hand, redPlayer.cards)
        assertTrue(redPlayer.discardStack.isEmpty())
        assertTrue(redPlayer.playedCards.isEmpty())
    }
}
