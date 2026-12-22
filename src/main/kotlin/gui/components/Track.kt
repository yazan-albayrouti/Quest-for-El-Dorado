package gui.components

/**
 * Where the next board lies, seen from the board before it. Two boards can share a side in two ways,
 * shifted by one field: CW is the one further clockwise, CCW the one further counterclockwise.
 *
 * @property dq The step from one board center to the next in q direction.
 * @property dr The step from one board center to the next in r direction.
 */
enum class Direction(val dq: Int, val dr: Int) {
    NORTH_CCW(3, -7),
    NORTH_CW(4, -7),
    NORTHEAST_CCW(7, -4),
    NORTHEAST_CW(7, -3),
    SOUTHEAST_CCW(4, 3),
    SOUTHEAST_CW(3, 4),
    //SOUTH_CCW(-3, 7),
    SOUTH_CW(-4, 7),
    SOUTHWEST_CCW(-7, 4),
    //SOUTHWEST_CW(-7, 3),
    //NORTHWEST_CCW(-4, -3),
    NORTHWEST_CW(-3, -4)
}

/**
 * One board of a track after the start board.
 *
 * @property board Which board is used.
 * @property dq The step from one board center to the next in q direction.
 * @property dr The step from one board center to the next in r direction.
 * @property turns How often the board is turned by 60 degrees clockwise.
 */
class NextBoard(val board: TrackBoard, val dq: Int, val dr: Int, val turns: Int = 0) {
    /** Places a big board next to a big board. */
    constructor(board: TrackBoard, direction: Direction, turns: Int = 0) :
            this(board, direction.dq, direction.dr, turns)
}
/**
 * All tracks of the game.
 *
 * @property displayName The name of the track.
 * @property start The start board.
 * @property startTurns How often the start board is turned by 60 degrees.
 * @property next All other boards in the order from the start to the goal.
 * @property goalTurns Where the goal lies at the last board: 0 is east, every step is 60 degrees clockwise.
 * @property rotationDegrees The amount of degrees the track is flipped clockwise.
 */
enum class Track(
    val displayName: String,
    val start: TrackBoard,
    val startTurns: Int,
    val next: List<NextBoard>,
    val goalTurns: Int,
    val rotationDegrees: Double = 0.0
) {
    GOLDEN_HILLS(
        displayName = "Die goldenen Hügel",
        start = TrackBoard.B,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.C, Direction.NORTH_CCW),
            NextBoard(TrackBoard.G, Direction.NORTH_CW, turns = 4),
            NextBoard(TrackBoard.K, Direction.SOUTHEAST_CCW, turns = 1),
            NextBoard(TrackBoard.J, Direction.SOUTHEAST_CW, turns = 1),
            NextBoard(TrackBoard.N, Direction.NORTHEAST_CW, turns = 4)
        ),
        goalTurns = 0,
    ),

    HOME_STRETCH(
        displayName = "Auf der Zielgeraden",
        start = TrackBoard.B,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.J, Direction.NORTH_CW),
            NextBoard(TrackBoard.Q, dq= 5, dr= -2, turns = 1),
            NextBoard(TrackBoard.K, dq= 5, dr= -2),
            NextBoard(TrackBoard.M, Direction.NORTHEAST_CCW, turns = 1),
            NextBoard(TrackBoard.C, Direction.NORTHEAST_CW)
        ),
        goalTurns = 5,
        rotationDegrees = 30.0
    ),

    WINDING_PATHS(
        displayName = "Verschlungene Wege",
        start = TrackBoard.B,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.I, Direction.NORTH_CW, turns = 2),
            NextBoard(TrackBoard.F, Direction.NORTHEAST_CW, turns = 1),
            NextBoard(TrackBoard.G, Direction.SOUTHEAST_CCW, turns = 1),
            NextBoard(TrackBoard.C, Direction.NORTH_CW),
            NextBoard(TrackBoard.N, Direction.NORTHEAST_CCW, turns = 4)
        ),
        goalTurns = 5,
        rotationDegrees = 30.0
    ),

    SERPENT_TRAILS(
        displayName = "Schlangenpfade",
        start = TrackBoard.A,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.C, Direction.SOUTHEAST_CCW, turns = 4),
            NextBoard(TrackBoard.E, Direction.NORTHEAST_CCW, turns = 1),
            NextBoard(TrackBoard.G, Direction.NORTHWEST_CW, turns = 3),
            NextBoard(TrackBoard.J, Direction.NORTHEAST_CCW, turns = 3),
            NextBoard(TrackBoard.M, Direction.SOUTHEAST_CCW, turns = 2)
        ),
        goalTurns = 1
    ),

    SWAMPLANDS(
        displayName = "Sumpfgebiete",
        start = TrackBoard.A,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.R, dq= 5, dr= -3, turns = 1),
            NextBoard(TrackBoard.D, dq= 5, dr= -2),
            NextBoard(TrackBoard.H, Direction.SOUTHEAST_CCW, turns = 2),
            NextBoard(TrackBoard.E, Direction.SOUTHEAST_CW, turns = 1),
            NextBoard(TrackBoard.O, dq= -5, dr= 4, turns = 4),
            NextBoard(TrackBoard.K, dq= -5, dr= 2)
        ),
        goalTurns = 2,
        rotationDegrees = 30.0
    ),

    WITCHES_CAULDRON(
        displayName = "Der Hexenkessel",
        start = TrackBoard.A,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.L, Direction.NORTHEAST_CCW, turns = 1),
            NextBoard(TrackBoard.G, Direction.NORTHEAST_CW, turns = 4),
            NextBoard(TrackBoard.D, Direction.SOUTHEAST_CCW, turns = 2),
            NextBoard(TrackBoard.M, Direction.SOUTH_CW, turns = 3),
            NextBoard(TrackBoard.I, Direction.SOUTHWEST_CCW, turns = 4)
        ),
        goalTurns = 3,
        rotationDegrees = 30.0
    ),

    DEMO_TRACK(
        displayName = "Demo Track",
        start = TrackBoard.B,
        startTurns = 1,
        next = listOf(
            NextBoard(TrackBoard.D, Direction.NORTHEAST_CW, turns = 1),
            NextBoard(TrackBoard.M, Direction.SOUTHEAST_CCW, turns = 2),
        ),
        goalTurns = 0,
    )
}
