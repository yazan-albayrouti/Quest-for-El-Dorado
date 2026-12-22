package entity


/**
 * Entity class that represents the Dorado game.
 *
 * It contains stacks of [GameState]s for undo/redo.
 *
 * @property currentState The current [GameState] of the running game.
 * @property boardFields The field code at each position on the board.
 * @property boardTiles The board that each field belongs to, counted along the track with the start board as 0.
 * Fields that belong to no board, like the goal fields, are missing.
 */
data class DoradoGame(
    var currentState: GameState,
    val boardFields: Map<HexPosition, String> = emptyMap(),
    val boardTiles: Map<HexPosition, Int> = emptyMap()
) {
    /**
     * "Past" [GameState]s for undo. Filled during redo or when the player performs an action.
     *
     * This is a LIFO stack with the top element at the last index.
     */
    val undoStack = mutableListOf<GameState>()

    /**
     * "Future" [GameState]s for redo. Filled during undo.
     *
     * This is a LIFO stack with the top element at the last index.
     */
    val redoStack = mutableListOf<GameState>()
}