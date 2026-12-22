package gui

import entity.PlayerColor.BLUE
import entity.PlayerColor.RED
import service.RootService
import tools.aqua.bgw.components.uicomponents.Label
import tools.aqua.bgw.visual.ImageVisual
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests how the [GameScene] shows the blockades on the connections between the terrain boards.
 */
class BlockadeViewTest {

    private val rootService = RootService()
    private val scene = GameScene(rootService)

    /** The width of one blockade in the picture blockades.png. */
    private val imageWidth = 131

    /** The height of one blockade in blockades.png; the mirrored versions are in the second row. */
    private val imageHeight = 485

    /**
     * Starts a two-player game on the displayed track with one blockade for every connection.
     */
    private fun startGame() {
        rootService.gameService.startGame(
            playerColors = listOf(RED, BLUE),
            boardFields = scene.boardFields,
            startPositions = scene.numberedStartPositions,
            blockadeCount = scene.blockadeCount,
            boardTiles = scene.boardTiles
        )
    }

    /**
     * The service knows the boards of the displayed track: for every blockade there are neighbouring fields
     * on its two boards, and a step between them crosses exactly this blockade.
     */
    @Test
    fun testServiceFindsEveryBlockadeOnTheTrack() {
        startGame()
        val blockades = checkNotNull(rootService.currentGame).currentState.blockades
        val boards = scene.boardTiles

        for (blockade in blockades) {
            val before = boards.filterValues { it == blockade.boardBefore }.keys
            val after = boards.filterValues { it == blockade.boardBefore + 1 }.keys
            val steps = before.flatMap { from ->
                after.filter { from.isAdjacentTo(it) }.map { neighbour -> Pair(from, neighbour) }
            }

            assertTrue(steps.isNotEmpty(), "the boards of blockade ${blockade.number} do not touch")
            for ((from, to) in steps) {
                assertEquals(blockade, rootService.gameService.blockadeBetween(from, to))
            }
        }
    }

    /**
     * Returns the labels that show a blockade, in the order in which they were added.
     *
     * @return The blockade views of the scene.
     */
    private fun blockadeViews(): List<Label> = scene.components
        .filterIsInstance<Label>()
        .filter { (it.visual as? ImageVisual)?.path == "blockades.png" }

    /**
     * The track "Die goldenen Huegel" has 4 connections between terrain boards,
     * because there is no blockade between the start board and the first terrain board.
     */
    @Test
    fun testTrackHasFourConnections() {
        assertEquals(4, scene.blockadeCount)
    }

    /**
     * After the start there is exactly one blockade view per connection,
     * and starting again replaces the views instead of adding more.
     */
    @Test
    fun testOneViewPerConnection() {
        startGame()
        assertEquals(4, blockadeViews().size)

        startGame()
        assertEquals(4, blockadeViews().size)
    }

    /**
     * Every blockade lies along a side of a board: the sides of a board are horizontal or turned by 60 degrees,
     * so the turn of a blockade is 30 degrees plus a multiple of 60 degrees. All blockades have the same size,
     * because all connections are whole sides of the boards.
     */
    @Test
    fun testBlockadesLieAlongTheSidesOfTheBoards() {
        startGame()
        val views = blockadeViews()

        for (view in views) {
            val turn = (view.rotation - 30.0).mod(60.0)
            assertTrue(turn < 0.001 || turn > 59.999, "rotation ${view.rotation} is not along a side")
        }
        assertEquals(1, views.map { Math.round(it.width * 1000) }.distinct().size)
        assertEquals(1, views.map { Math.round(it.height * 1000) }.distinct().size)
    }

    /**
     * The blockades are chosen at random, so every one of the 6 blockades can lie on every connection.
     * After many games each blockade has been shown on each connection, with its own picture.
     */
    @Test
    fun testEveryBlockadeCanLieOnEveryConnection() {
        val seen = mutableSetOf<Pair<Int, Int>>()
        repeat(150) {
            startGame()
            val blockades = checkNotNull(rootService.currentGame).currentState.blockades
            for ((place, view) in blockadeViews().withIndex()) {
                val visual = view.visual as ImageVisual
                val shownNumber = visual.offsetX / imageWidth + 1
                assertEquals(blockades[place].number, shownNumber)
                assertTrue(visual.offsetY == 0 || visual.offsetY == imageHeight)
                seen.add(Pair(place, shownNumber))
            }
        }

        assertEquals(4 * 6, seen.size)
    }
}
