package gui.components

import entity.HexPosition
import service.RootService
import tools.aqua.bgw.components.gamecomponentviews.HexagonView
import tools.aqua.bgw.core.HexOrientation
import tools.aqua.bgw.event.MouseButtonType
import tools.aqua.bgw.visual.CompoundVisual
import tools.aqua.bgw.visual.ImageVisual
import tools.aqua.bgw.visual.Visual
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** A part of the screen that the track must not cover. */
private class Area(val left: Double, val top: Double, val right: Double, val bottom: Double)

/**
 * Where a blockade lies on the screen: the middle of the gap between two boards,
 * the direction from the first board to the second one in degrees,
 * the length of the shared side, the width of the gap with its zigzag,
 * and whether the zigzag of the side needs the mirrored picture.
 *
 * @property centerX The x coordinate of the middle of the gap.
 * @property centerY The y coordinate of the middle of the gap.
 * @property angle The direction from the first board to the second one in degrees.
 * @property length The length of the shared side.
 * @property width The width of the gap with its zigzag.
 * @property mirrored True when the zigzag of the side needs the mirrored picture.
 */
class BlockadePlace(
    val centerX: Double,
    val centerY: Double,
    val angle: Double,
    val length: Double,
    val width: Double,
    val mirrored: Boolean
)

/**
 * Builds the selected track and knows where everything on it lies on the screen.
 *
 * The track is made of the boards and ends with the three goal fields.
 * The controller makes the hexagon of every field, places the boards with a gap for every blockade
 * and closes the gaps of cleared blockades again. It knows nothing about figures or blockades themselves:
 * they ask it for the middle of a field or the shift of a board.
 *
 * @param rootService Provides access to the current game, which says which blockades are still there.
 */
class BoardController(private val rootService: RootService) {

    /** Called with the field that was clicked with the left mouse button. */
    var onFieldClicked: (HexPosition) -> Unit = {}

    /**
     * One board of the track.
     * The rows are written from top to bottom as the board looks before it is turned.
     * The center is given in axial coordinates.
     */
    private class TrackTile(val center: Pair<Int, Int>, val fields: Map<Pair<Int, Int>, String>)

    /** All boards of the loaded track, from the start to the goal. */
    private var tiles : List<TrackTile> = emptyList()

    /** The fields of the end plate next to the last board, in axial coordinates. */
    private var endFields: Map<Pair<Int, Int>, EndField> = emptyMap()

    /**
     * The hexagons of all fields. They are placed one by one instead of in a grid,
     * so there can be a gap between two terrain boards where the blockade lies.
     */
    private val hexagons = mutableListOf<HexagonView>()

    /** The hexagons of all fields. The scene has to add them to itself after [createBoard]. */
    val fieldViews: List<HexagonView> get() = hexagons

    /** The field that every hexagon of [hexagons] shows, needed to move the hexagons with their board. */
    private val fieldPositions = mutableMapOf<HexagonView, HexPosition>()

    /** The middle of every field on the screen while all blockades lie between the boards. */
    private val fieldCenters = mutableMapOf<HexPosition, Pair<Double, Double>>()

    /**
     * How far each board of [tiles] has moved towards the goal, because the gaps of cleared blockades are closed.
     * The last board and the goal never move, because the goal is painted on the background picture.
     */
    private var boardShifts = mutableListOf<Pair<Double, Double>>()

    /** The size of one field, chosen so that the whole track with its gaps fits into the board area. */
    private var fieldSize = MAX_FIELD_SIZE

    /** The index in [tiles] of the board that each field belongs to. The goal fields belong to no board. */
    private val tileIndexOfField = mutableMapOf<HexPosition, Int>()

    /** The index of the board that each field belongs to, counted along the track with the start board as 0. */
    val tileOfField: Map<HexPosition, Int> get() = tileIndexOfField

    /** The field codes of the track by their offset coordinates. It is empty until [createBoard] has run. */
    var fieldCodes: Map<HexPosition, String> = emptyMap()
        private set

    /** Screen rotation of the currently loaded track. */
    private var trackRotationDegrees = 0.0

    /** The indices of the strip boards. There is no blockade behind them. */
    val stripTiles: Set<Int>
        get() = tiles.indices.filter { tiles[it].fields.size == 16 }.toSet()

    /**
     * The places of the blockades, one for each connection between two terrain boards, from the start to the goal.
     * The start board is no terrain board, so there is no blockade between it and the first terrain board.
     * The list is empty until [createBoard] has run.
     */
    var blockadePlaces: List<BlockadePlace> = emptyList()
        private set

    /**
     * Builds all track fields with their offset coordinates and the board they belong to,
     * places their hexagons on the screen with [layoutFields] and finds the places of the blockades.
     *
     * @return The field codes at the same offset coordinates as the rendered hexagons.
     */
    fun createBoard(track : Track): Map<HexPosition, String> {
        loadTrack(track)
        val fields = mutableMapOf<Pair<Int, Int>, String>()
        val tileIndices = mutableMapOf<Pair<Int, Int>, Int>()

        for ((tileIndex, tile) in tiles.withIndex()) {
            for ((axial, code) in tile.fields) {
                fields[axial] = code
                tileIndices[axial] = tileIndex
            }
        }
        for ((axial, field) in endFields) {
            fields[axial] = field.code
            // the entrance fields count as part of the last board, like before, so the service finds them
            if (field.code != EL_DORADO_CODE) tileIndices[axial] = tiles.lastIndex
        }

        // the grid uses offset coordinates, so every axial position is changed into column and row
        val offsetFields = fields.map { (position, code) ->
            val (q, r) = position
            Triple(q + (r - (r and 1)) / 2, r, code)
        }
        val offsetTileIndices = tileIndices.map { (position, tileIndex) ->
            val (q, r) = position
            Pair(Pair(q + (r - (r and 1)) / 2, r), tileIndex)
        }

        // move everything so that the smallest column and row start at 0
        // the rows only move by an even number, otherwise the shifted rows would not fit anymore
        val minColumn = offsetFields.minOf { it.first }
        val minRow = offsetFields.minOf { it.second }
        val evenMinRow = if ((minRow and 1) == 0) minRow else minRow - 1

        val pictures = endFields.entries.associate { (axial, field) ->
            val (q, r) = axial
            Pair(q + (r - (r and 1)) / 2, r) to field.picture
        }

        val codesByPosition = mutableMapOf<HexPosition, String>()
        val specialPictures = mutableMapOf<HexPosition, Int>()
        for ((column, row, code) in offsetFields) {
            val position = HexPosition(column - minColumn, row - evenMinRow)
            // the golden jungle fields in front of the city are the goal fields, they keep their strength
            codesByPosition[position] = code
            pictures[Pair(column, row)]?.let { specialPictures[position] = it }
        }
        for ((offset, tileIndex) in offsetTileIndices) {
            val (column, row) = offset
            tileIndexOfField[HexPosition(column - minColumn, row - evenMinRow)] = tileIndex
        }
        layoutFields(codesByPosition, specialPictures)
        fieldCodes = codesByPosition
        // the places need the middles of the fields, so they are found after the fields are placed
        blockadePlaces = (1 until tiles.size - 1).map { createBlockadePlace(it, it + 1) }
        return codesByPosition
    }

    /** Removes the old board and places the boards and goal fields of [track]. */
    private fun loadTrack(track: Track) {
        trackRotationDegrees = track.rotationDegrees
        hexagons.clear()
        fieldPositions.clear()
        fieldCenters.clear()
        tileIndexOfField.clear()
        blockadePlaces = emptyList()

        tiles = buildList {
            var center = Pair(0, 0)
            add(TrackTile(center, track.start.placedFields(center, track.startTurns)))
            for (next in track.next) {
                center = Pair(center.first + next.dq, center.second + next.dr)
                add(TrackTile(center, next.board.placedFields(center, next.turns)))
            }
        }
        endFields = EndBoard.JUNGLE_END.placedFields(tiles.last().center, track.goalTurns)
        boardShifts = MutableList(tiles.size) { Pair(0.0, 0.0) }
    }

    /** The middle of the three parts of El Dorado on the screen. It never moves, like the last board. */
    val elDoradoCenter: Pair<Double, Double>
        get() {
            val centers = fieldCodes.filterValues { it == EL_DORADO_CODE }.keys.map { fieldCenter(it) }
            return Pair(centers.map { it.first }.average(), centers.map { it.second }.average())
        }

    /**
     * Darkens the board except some fields, so the player sees what can be chosen.
     *
     * @param bright The fields that stay bright, or null to show all fields as usual.
     */
    fun dimExcept(bright: Set<HexPosition>?) {
        fieldPositions.forEach { (view, position) ->
            view.opacity = if (bright == null || position in bright) 1.0 else DIMMED_OPACITY
        }
    }

    /**
     * Returns the middle of the field at [position] on the screen, where its board lies now.
     *
     * @param position The field in the rendered offset grid.
     *
     * @return The x and y coordinate of the middle of the field.
     */
    fun fieldCenter(position: HexPosition): Pair<Double, Double> {
        val (x, y) = fieldCenters.getValue(position)
        val (shiftX, shiftY) = boardShifts[tileIndexOfField[position] ?: tiles.lastIndex]
        return Pair(x + shiftX, y + shiftY)
    }

    /**
     * Returns how far a board has moved towards the goal, because the gaps of cleared blockades are closed.
     *
     * @param tile The index of the board, counted along the track with the start board as 0.
     *
     * @return The x and y part of the shift.
     */
    fun boardShift(tile: Int): Pair<Double, Double> = boardShifts[tile]

    /**
     * Moves the boards so that there is only a gap where a blockade lies. Two boards without a blockade
     * between them touch each other. The boards in front of a closed gap move towards the goal.
     * The figures and blockades have to be placed again afterwards, because they move with their board.
     */
    fun updateBoardPositions() {
        val blockades = rootService.currentGame?.currentState?.blockades ?: return
        val boardsWithGap = blockades.map { it.boardBefore }.toSet()

        // from the goal to the start: every board moves as far as the next board, plus the gap that is closed;
        // between the start board 0 and the first terrain board there never is a gap
        for (tile in tiles.lastIndex - 1 downTo 0) {
            val (nextX, nextY) = boardShifts[tile + 1]
            val (directionX, directionY) = unitDirection(tile, tile + 1)
            val closedGap = if (tile == 0 || tile in boardsWithGap) 0.0 else BOARD_GAP * fieldSize
            boardShifts[tile] = Pair(nextX + directionX * closedGap, nextY + directionY * closedGap)
        }

        fieldPositions.forEach { (view, position) -> positionField(view, position) }
    }

    /**
     * Places the hexagon of every field on the screen. Each connection between two terrain boards
     * gets a gap, so the blockade can lie between the boards without covering any field.
     * The field size is chosen so that the whole track fits into the board area.
     *
     * @param codes The field codes by their offset coordinates.
     * @param specialPictures The special pictures around the goal by offset coordinates.
     */
    private fun layoutFields(codes: Map<HexPosition, String>, specialPictures: Map<HexPosition, Int>) {
        // every board after a terrain connection moves a little further in the direction of the track;
        // the start board and the first terrain board touch, because there is no blockade between them
        val tileOffsets = MutableList(tiles.size) { Pair(0.0, 0.0) }
        for (tile in 2 until tiles.size) {
            val (directionX, directionY) = unitDirection(tile - 1, tile)
            val (offsetX, offsetY) = tileOffsets[tile - 1]
            tileOffsets[tile] = Pair(offsetX + directionX * BOARD_GAP, offsetY + directionY * BOARD_GAP)
        }

        // El Dorado belongs to no board, it moves together with the last board
        val unitCenters = codes.keys.associateWith { position ->
            val (x, y) = unitCenter(position)
            val (offsetX, offsetY) = tileOffsets[tileIndexOfField[position] ?: tiles.lastIndex]
            Pair(x + offsetX, y + offsetY)
        }

        // the track must also stay free when all gaps are closed and the boards have moved to the goal
        val (lastX, lastY) = tileOffsets.last()
        val closedCenters = codes.keys.map { position ->
            val (x, y) = unitCenter(position)
            Pair(x + lastX, y + lastY)
        }
        val (size, startX, startY) = findPlacement(unitCenters.values + closedCenters)
        fieldSize = size

        for ((position, unit) in unitCenters) {
            val centerX = startX + unit.first * fieldSize
            val centerY = startY + unit.second * fieldSize
            fieldCenters[position] = Pair(centerX, centerY)
            val view = createField(codes.getValue(position), specialPictures[position]).apply {
                onMouseClicked = { event ->
                    if (event.button == MouseButtonType.LEFT_BUTTON) onFieldClicked(position)
                }
            }
            hexagons.add(view)
            fieldPositions[view] = position
            positionField(view, position)
        }
    }

    /**
     * Finds the biggest field size and the most central place where the track covers no blocked area.
     *
     * @return The field size and the screen position of the unit origin.
     */
    private fun findPlacement(points: List<Pair<Double, Double>>): Triple<Double, Double, Double> {
        val minX = points.minOf { it.first } - 1
        val maxX = points.maxOf { it.first } + 1
        val minY = points.minOf { it.second } - 1
        val maxY = points.maxOf { it.second } + 1
        // whole numbers only, because BGW cuts off the decimals of a hexagon size
        for (size in MAX_FIELD_SIZE.toInt() downTo 1) {
            val freeX = BOARD_AREA_RIGHT - BOARD_AREA_LEFT - (maxX - minX) * size
            val freeY = BOARD_AREA_BOTTOM - BOARD_AREA_TOP - (maxY - minY) * size
            if (freeX < 0 || freeY < 0) continue
            val shiftsX = (0..(freeX / 10).toInt()).map { it * 10.0 - freeX / 2 } + 0.0
            val shiftsY = (0..(freeY / 10).toInt()).map { it * 10.0 - freeY / 2 } + 0.0
            val shifts = shiftsX.flatMap { x -> shiftsY.map { y -> Pair(x, y) } }
                .sortedBy { (x, y) -> x * x + y * y }
            for ((shiftX, shiftY) in shifts) {
                val startX = BOARD_AREA_LEFT + freeX / 2 + shiftX - minX * size
                val startY = BOARD_AREA_TOP + freeY / 2 + shiftY - minY * size
                val free = points.none { (x, y) ->
                    val px = startX + x * size
                    val py = startY + y * size
                    BLOCKED_AREAS.any {
                        px > it.left - size && px < it.right + size && py > it.top - size && py < it.bottom + size
                    }
                }
                if (free) return Triple(size.toDouble(), startX, startY)
            }
        }
        error("The track does not fit on the screen.")
    }

    /**
     * Puts the hexagon of a field on its place on the screen.
     *
     * @param view The hexagon of the field.
     * @param position The field in the offset grid.
     */
    private fun positionField(view: HexagonView, position: HexPosition) {
        val (centerX, centerY) = fieldCenter(position)
        if (trackRotationDegrees == 30.0) {
            view.reposition(centerX - fieldSize, centerY - fieldSize * sqrt(3.0) / 2)
        } else {
            view.reposition(centerX - fieldSize * sqrt(3.0) / 2, centerY - fieldSize)
        }
    }

    /**
     * Returns the middle of the field at [position] in units of the field size, as in an offset grid
     * with pointy-top hexagons whose odd rows are shifted right.
     *
     * @param position The field in the offset grid.
     *
     * @return The x and y coordinate of the middle of the field, measured in field sizes.
     */
    private fun unitCenter(position: HexPosition): Pair<Double, Double> {
        val (column, row) = position

        // Position in the unrotated pointy-top hex grid.
        val x = sqrt(3.0) * (column + (row and 1) / 2.0 + 0.5)
        val y = 1.5 * row + 1

        // Positive angles rotate clockwise on screen because y points downwards.
        val angle = Math.toRadians(trackRotationDegrees)
        val rotatedX = x * cos(angle) - y * sin(angle)
        val rotatedY = x * sin(angle) + y * cos(angle)

        return Pair(rotatedX, rotatedY)
    }

    /**
     * Returns the direction from the board [firstTile] to the board [secondTile], with length 1.
     * It is the average direction between all neighbouring fields of the two boards.
     *
     * @param firstTile The index of the first board.
     * @param secondTile The index of the second board.
     *
     * @return The x and y part of the direction.
     */
    private fun unitDirection(firstTile: Int, secondTile: Int): Pair<Double, Double> {
        val firstFields = tileIndexOfField.filterValues { it == firstTile }.keys
        val secondFields = tileIndexOfField.filterValues { it == secondTile }.keys
        var directionX = 0.0
        var directionY = 0.0
        for (first in firstFields) {
            for (second in secondFields.filter { first.isAdjacentTo(it) }) {
                val (firstX, firstY) = unitCenter(first)
                val (secondX, secondY) = unitCenter(second)
                directionX += secondX - firstX
                directionY += secondY - firstY
            }
        }
        check(directionX != 0.0 || directionY != 0.0) { "The boards $firstTile and $secondTile do not touch." }

        // two boards always share one whole side, and the sides of a board are horizontal or turned by 60 degrees,
        // so the direction across a side is 30 degrees plus a multiple of 60 degrees; the average of the neighbours
        // can be a few degrees off, because one side has one neighbour pair more than the other
        val angle = Math.toDegrees(atan2(directionY, directionX))
        val steps = round(
            (angle - SIDE_ANGLE_OFFSET - trackRotationDegrees) / SIDE_ANGLE_STEP
        )
        val sideAngle = Math.toRadians(
            steps * SIDE_ANGLE_STEP + SIDE_ANGLE_OFFSET + trackRotationDegrees
        )
        return Pair(cos(sideAngle), sin(sideAngle))
    }

    /**
     * Makes one hexagon for the field [code].
     * The picture comes from the file board_fields.png. Its first five rows are jungle, river, village,
     * rubble and base camp, with one column for each strength from 1 to 4.
     * The sixth row holds the mountain, the start fields 1 to 4 and the goal.
     * The last row holds the golden jungle field and the three parts of the golden city at the goal.
     * @param code The code of the field.
     * @param specialPicture The column in the last row if the field has a special picture, otherwise null.
     */
    private fun createField(code: String, specialPicture: Int? = null): HexagonView {
        val type = code.first()
        // fields without a number count as strength 1
        val strength = code.drop(1).trim().toIntOrNull() ?: 1

        val row = when {
            specialPicture != null -> 6
            type == 'J' -> 0
            type == 'W' -> 1
            type == 'V' -> 2
            type == 'R' -> 3
            type == 'C' -> 4
            else -> 5
        }
        val column = when {
            specialPicture != null -> specialPicture
            type == 'M' -> 0
            type == 'S' -> strength
            type == 'Z' -> 5
            else -> strength - 1
        }

        val flat = trackRotationDegrees == 30.0
        val width = if (flat) FLAT_FIELD_WIDTH else FIELD_WIDTH
        val height = if (flat) FLAT_FIELD_HEIGHT else FIELD_HEIGHT
        val image = ImageVisual(
            if (flat) FIELDS_ROTATED_FILE else FIELDS_FILE,
            width,
            height,
            column * width,
            row * height
        )
        return HexagonView(
            size = fieldSize,
            visual = framed(image, specialPicture, flat),
            orientation = if (flat) HexOrientation.FLAT_TOP else HexOrientation.POINTY_TOP
        )
    }

    /**
     * Puts the bronze frame on top of the picture of a field.
     * The three parts of the golden city keep their picture without a frame, so they look like one piece.
     *
     * @param image The picture of the field.
     * @param specialPicture The column in the last row if the field has a special picture, otherwise null.
     * @param flat Whether the field lies flat, then the frame is turned the same way.
     *
     * @return The picture with the frame, or the picture alone for the golden city.
     */
    private fun framed(image: ImageVisual, specialPicture: Int?, flat: Boolean): Visual =
        if (specialPicture != null && specialPicture > 0) image
        else CompoundVisual(image, ImageVisual(if (flat) FLAT_FRAME_FILE else FRAME_FILE))

    /**
     * Finds the place of the blockade between the boards [firstTile] and [secondTile].
     *
     * The two boards share one side. In the real game, this side is the zigzag of cell edges between them,
     * and the blockade lies in the gap with the same zigzag on both of its sides, so it fits exactly between
     * the two boards. Here the blockade lies in the middle of the gap, is as long as the shared side and
     * as wide as the gap plus the depth of the zigzag. The zigzag of a side starts either to the one or to the
     * other side, so the picture comes in a normal and in a mirrored version.
     * This works the same way for every connection, so each of the 6 blockades fits on each connection.
     *
     * @param firstTile The index of the board before the connection.
     * @param secondTile The index of the board after the connection.
     *
     * @return The place of the blockade on the screen.
     */
    private fun createBlockadePlace(firstTile: Int, secondTile: Int): BlockadePlace {
        val firstFields = tileIndexOfField.filterValues { it == firstTile }.keys
        val secondFields = tileIndexOfField.filterValues { it == secondTile }.keys
        val pairs = firstFields.flatMap { first ->
            secondFields.filter { first.isAdjacentTo(it) }.map { second -> Pair(first, second) }
        }
        check(pairs.isNotEmpty()) { "The boards $firstTile and $secondTile do not touch." }

        // the middles of all neighbouring pairs lie on the middle line of the gap on the screen
        val centerX = pairs.map { (first, second) -> (fieldCenter(first).first + fieldCenter(second).first) / 2 }
        val centerY = pairs.map { (first, second) -> (fieldCenter(first).second + fieldCenter(second).second) / 2 }

        val (directionX, directionY) = unitDirection(firstTile, secondTile)
        val corners = sharedSideCorners(pairs, directionX, directionY)
        val start = corners.minBy { it.second }
        val end = corners.maxOf { it.second }
        // move the middle along the side to halfway between both ends of the side
        val shift = (start.second + end) / 2 * fieldSize

        return BlockadePlace(
            centerX = centerX.average() - directionY * shift,
            centerY = centerY.average() + directionX * shift,
            angle = Math.toDegrees(atan2(directionY, directionX)),
            length = (end - start.second) * fieldSize,
            width = (BOARD_GAP + 2 * BLOCKADE_BLEED + 2 * ZIGZAG_DEPTH) * fieldSize,
            mirrored = start.first < 0
        )
    }

    /**
     * Returns the corners of the cell edges that the boards share, measured in field sizes from the middle
     * of all neighbouring pairs, as if the boards touched. Two neighbouring cells always share one edge
     * of length 1 that is upright to the line between their middles.
     *
     * @param pairs The neighbouring fields of the two boards, the first field of each pair on the first board.
     * @param directionX The x part of the direction from the first board to the second one.
     * @param directionY The y part of the direction from the first board to the second one.
     *
     * @return The corners as distance across the side (towards the second board) and distance along the side.
     */
    private fun sharedSideCorners(
        pairs: List<Pair<HexPosition, HexPosition>>,
        directionX: Double,
        directionY: Double
    ): List<Pair<Double, Double>> {
        val middles = pairs.map { (first, second) ->
            val (firstX, firstY) = unitCenter(first)
            val (secondX, secondY) = unitCenter(second)
            Pair(Pair((firstX + secondX) / 2, (firstY + secondY) / 2), Pair(secondX - firstX, secondY - firstY))
        }
        val originX = middles.map { it.first.first }.average()
        val originY = middles.map { it.first.second }.average()

        return middles.flatMap { (middle, between) ->
            val length = sqrt(between.first * between.first + between.second * between.second)
            val edgeX = -between.second / length / 2
            val edgeY = between.first / length / 2
            listOf(1.0, -1.0).map { sign ->
                val x = middle.first + sign * edgeX - originX
                val y = middle.second + sign * edgeY - originY
                Pair(x * directionX + y * directionY, -x * directionY + y * directionX)
            }
        }
    }

    private companion object {
        /** The opacity of a field that can not be chosen now. */
        const val DIMMED_OPACITY = 0.3

        const val FIELDS_FILE = "board_fields.png"
        const val FRAME_FILE = "background/hex_frame.png"
        const val FLAT_FRAME_FILE = "background/hex_frame_flat.png"
        const val FIELDS_ROTATED_FILE = "board_fields_rotated.png"
        const val FIELD_WIDTH = 346
        const val FIELD_HEIGHT = 400
        const val FLAT_FIELD_WIDTH = 400
        const val FLAT_FIELD_HEIGHT = 346

        /** The biggest size of one field. It gets smaller when the track does not fit into the board area. */
        const val MAX_FIELD_SIZE = 28.0

        /** Gap between two terrain boards, in field sizes. The blockade fills the whole gap. */
        const val BOARD_GAP = 1.0

        /** How far the zigzag of a shared side reaches to each side of its middle line, in field sizes. */
        const val ZIGZAG_DEPTH = 0.25

        /**
         * The field pictures have a thin transparent margin around the hexagon. The blockade reaches this far
         * further into the gap on both sides, so it touches the visible edge of the fields without a gap.
         */
        const val BLOCKADE_BLEED = 0.07

        /** The directions across the sides of a board are 30 degrees plus a multiple of 60 degrees. */
        const val SIDE_ANGLE_OFFSET = 30.0
        const val SIDE_ANGLE_STEP = 60.0

        /**
         * The area of the screen where the track may be drawn. The start board lies at the bottom left,
         * next to the hand cards, so the track may reach down to the bottom of the screen.
         */
        const val BOARD_AREA_LEFT = 20.0
        const val BOARD_AREA_TOP = 20.0
        const val BOARD_AREA_RIGHT = 1900.0
        const val BOARD_AREA_BOTTOM = 1070.0

        /** The areas in the game scene that are blocked by other components */
        val BLOCKED_AREAS = listOf(
            Area(1110.0, 775.0, 1920.0, 1080.0), // tableau
            Area(960.0, 890.0, 1110.0, 1080.0),  // hand cards
            Area(1375.0, 720.0, 1665.0, 775.0),  // error label
            Area(820.0, 995.0, 1105.0, 1070.0),  // end turn button
            Area(0.0, 860.0, 300.0, 1080.0),      // blockade counts and shop button
            Area(1595.0, 165.0, 1900.0, 640.0),  // temple with sun and parrot
            Area(1195.0, 50.0, 1770.0, 210.0)    // title in the upper right corner
        )

        /** The field code of the parts of the golden city El Dorado, which can only be reached over a goal field. */
        const val EL_DORADO_CODE = "E"
    }
}
