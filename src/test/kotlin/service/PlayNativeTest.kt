package service

import entity.ActiveCard
import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.Player
import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests [ActionCardService.playNative].
 *
 * The test board is one row: the first red figure stands in the middle, each test chooses the field next to it.
 * Behind the field on the other side lies a blockade. The other figures start far away in another row.
 */
class PlayNativeTest {

    private val start = HexPosition(1, 0)
    private val next = HexPosition(0, 0)
    private val behind = HexPosition(2, 0)
    private val far = HexPosition(3, 0)
    private val otherStarts = List(3) { HexPosition(2 * it, 4) }

    private val redFigure = FigureId(RED, 1)
    private val secondRedFigure = FigureId(RED, 2)
    private val blueFigure = FigureId(BLUE, 1)
    private val blockade = Blockade(number = 6, fieldCode = "R2", boardBefore = 1)

    private val native = Card(CardColor.PURPLE, CardType.NATIVE, price = 5)
    private val scientist = Card(CardColor.PURPLE, CardType.SCIENTIST, price = 4)
    private val researcher = Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)

    private lateinit var rootService: RootService
    private val service get() = rootService.actionCardService
    private val state: GameState get() = assertNotNull(rootService.currentGame).currentState
    private val player: Player get() = state.currentPlayer

    /** Starts every test with a jungle field next to the figure. */
    @BeforeTest
    fun startGame() = startGameWith("J1")

    /** Starts a game in which the field [next] has the given code, with a native and a researcher in the hand. */
    private fun startGameWith(code: String) {
        rootService = RootService()
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = (listOf(start, behind, far) + otherStarts).associateWith { "J1" } + (next to code),
            startPositions = listOf(start) + otherStarts,
            blockadeCount = 1,
            boardTiles = mapOf(next to 1, start to 1, behind to 2, far to 2)
        )
        state.blockades.clear()
        state.blockades.add(blockade)
        player.cards = listOf(native, researcher)
    }

    /** The native enters every kind of field for free, and only the native leaves the hand. */
    @Test
    fun testEntersEveryFieldForFree() {
        for (code in listOf("J1", "J5", "W3", "V4", "R1", "R3", "C1", "C3")) {
            startGameWith(code)

            service.playNative(native, redFigure, next)

            assertEquals(next, state.figurePositions[redFigure], code)
            assertEquals(listOf(researcher), player.cards, code)
            // also in a base camp the native is not removed, it stays in the deck
            assertEquals(listOf(native), player.playedCards, code)
        }
    }

    /** At the end of the turn the native lies on the discard stack. */
    @Test
    fun testNativeStaysInTheDeck() {
        val owner = player
        service.playNative(native, redFigure, next)

        rootService.gameService.endTurn()

        assertTrue((owner.discardStack + owner.drawStack).any { it === native })
    }

    /** A goal field can be entered too, and the figure arrives in El Dorado. */
    @Test
    fun testReachesElDorado() {
        startGameWith("Z1")

        service.playNative(native, redFigure, next)

        assertTrue(redFigure in state.arrivedFigures)
        assertFalse(redFigure in state.figurePositions)
    }

    /** Mountains and El Dorado itself stay forbidden, and the card stays in the hand. */
    @Test
    fun testForbiddenFields() {
        for (code in listOf("M", "E")) {
            startGameWith(code)

            assertFailsWith<IllegalArgumentException>(code) { service.playNative(native, redFigure, next) }

            assertEquals(start, state.figurePositions[redFigure])
            assertEquals(listOf(native, researcher), player.cards)
        }
    }

    /** A field with a figure, also an own one, can not be entered. */
    @Test
    fun testOccupiedField() {
        for (figure in listOf(blueFigure, secondRedFigure)) {
            startGameWith("J1")
            state.figurePositions[figure] = next

            assertFailsWith<IllegalArgumentException> { service.playNative(native, redFigure, next) }

            assertEquals(start, state.figurePositions[redFigure])
            assertEquals(listOf(native, researcher), player.cards)
        }
    }

    /** Nobody can cross a blockade onto a mountain, so the blockade stays. */
    @Test
    fun testNoBlockadeInFrontOfAMountain() {
        val game = assertNotNull(rootService.currentGame)
        rootService.currentGame = game.copy(boardFields = game.boardFields + (behind to "M"))

        assertFailsWith<IllegalArgumentException> { service.playNative(native, redFigure, behind) }

        assertEquals(listOf(blockade), state.blockades)
        assertEquals(listOf(native, researcher), player.cards)
    }

    /** The native clears a blockade: the player gets it, and the figure stays in front of it. */
    @Test
    fun testClearsABlockade() {
        service.playNative(native, redFigure, behind)

        assertTrue(state.blockades.isEmpty())
        assertEquals(listOf(blockade), player.collectedBlockades)
        assertEquals(start, state.figurePositions[redFigure])
        assertEquals(listOf(researcher), player.cards)
        assertEquals(listOf(native), player.playedCards)
    }

    /** The native is another card, so the strength that was left of the card before is lost, also at a blockade. */
    @Test
    fun testDropsTheRemainingStrength() {
        for (target in listOf(next, behind)) {
            startGame()
            var strengthRefreshes = 0
            rootService.gameService.addRefreshable(object : Refreshable {
                override fun refreshAfterRemainingStrengthChanged() {
                    strengthRefreshes++
                }
            })
            val before = ActiveCard(researcher, redFigure, terrain = 'J', remainingStrength = 2)
            state.activeCard = before

            service.playNative(native, redFigure, target)

            assertNull(state.activeCard)
            assertEquals(before, assertNotNull(rootService.currentGame).undoStack.last().activeCard)
            assertEquals(1, strengthRefreshes)
        }
    }

    /** After the blockade is gone, a second native enters the field behind it. */
    @Test
    fun testSecondNativeGoesOn() {
        val second = native.copy()
        player.cards = listOf(native, second)

        service.playNative(native, redFigure, behind)
        service.playNative(second, redFigure, behind)

        assertEquals(behind, state.figurePositions[redFigure])
    }

    /** Only one step is possible, only with an own figure, and only with a native from the hand. */
    @Test
    fun testWrongMovesChangeNothing() {
        val before = state.clone()

        assertFailsWith<IllegalArgumentException> { service.playNative(native, redFigure, far) }
        assertFailsWith<IllegalArgumentException> { service.playNative(native, redFigure, start) }
        assertFailsWith<IllegalArgumentException> { service.playNative(native, redFigure, HexPosition(9, 9)) }
        assertFailsWith<IllegalArgumentException> { service.playNative(native, FigureId(RED, 3), next) }
        assertFailsWith<IllegalArgumentException> { service.playNative(researcher, redFigure, next) }
        assertFailsWith<IllegalArgumentException> { service.playNative(native.copy(), redFigure, next) }

        assertEquals(before, state)
    }

    /** A figure of another player can neither move nor clear a blockade. */
    @Test
    fun testOtherFiguresAreRejected() {
        state.figurePositions[blueFigure] = far
        state.figurePositions[redFigure] = otherStarts[0]
        state.figurePositions[blueFigure] = start

        assertFailsWith<IllegalArgumentException> { service.playNative(native, blueFigure, next) }
        assertFailsWith<IllegalArgumentException> { service.playNative(native, blueFigure, behind) }

        assertEquals(1, state.blockades.size)
    }

    /** The native waits while the player has to remove cards. */
    @Test
    fun testWaitsForAnOpenRemoval() {
        player.cards = listOf(scientist, native)
        service.playCard(scientist)

        assertFailsWith<IllegalStateException> { service.playNative(native, redFigure, next) }
        assertFailsWith<IllegalStateException> { service.playNative(native, redFigure, behind) }

        assertEquals(start, state.figurePositions[redFigure])
    }

    /** The state before is saved once for undo, with the native still in the hand. */
    @Test
    fun testStateBeforeIsSaved() {
        val undoStack = assertNotNull(rootService.currentGame).undoStack
        val size = undoStack.size

        service.playNative(native, redFigure, next)

        assertEquals(size + 1, undoStack.size)
        assertEquals(listOf(native, researcher), undoStack.last().currentPlayer.cards)
        assertEquals(start, undoStack.last().figurePositions[redFigure])
    }

    /** Without a running game nothing can be played. */
    @Test
    fun testNeedsARunningGame() {
        assertFailsWith<IllegalStateException> { RootService().actionCardService.playNative(native, redFigure, next) }
    }
}
