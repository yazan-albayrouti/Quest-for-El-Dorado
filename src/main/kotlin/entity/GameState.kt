package entity

/**
 * Entity class that represents a game state of the Dorado game.
 *
 * @property players The [Player]s currently in the game.
 * @property figurePositions The current field of each figure still on the board, by figure identity.
 * @property arrivedFigures The identities of figures that have reached El Dorado and left the board.
 * @property shopSlots The cards currently available in the shop.
 * @property shopSupply The cards currently not available in the shop.
 * @property blockades The blockades that are still on the board. Each blockade knows the connection it lies on.
 * @property pendingRemovals How many hand cards the current player may still remove after an action card.
 *   While it is not 0, the player has to decide first.
 */
data class GameState(
    val players: List<Player>,
    val figurePositions: MutableMap<FigureId, HexPosition> = mutableMapOf(),
    val arrivedFigures: MutableSet<FigureId> = mutableSetOf(),
    val shopSlots: MutableList<MutableList<Card>>,
    val shopSupply: MutableList<MutableList<Card>>,
    val blockades: MutableList<Blockade> = mutableListOf(),
    var pendingRemovals: Int = 0
) {

    /** The index of the [Player] whose turn it currently is. */
    var currentPlayerIndex = 0

    /** The [Player] whose turn it currently is. */
    val currentPlayer get() = players[currentPlayerIndex]

    /** The card that was played last for a move, or null. It is kept here because a one-time card leaves the game. */
    var activeCard: ActiveCard? = null


    /**
     * Sets the [currentPlayerIndex] to the next player.
     */
    fun nextPlayer() {
        currentPlayerIndex = (currentPlayerIndex + 1) % players.size
    }

    /**
     * Creates a deep copy of this [GameState] and returns it.
     *
     * Changes to the returned [GameState] will never impact this instance.
     *
     * @return A deep-cloned copy of this object.
     */
    fun clone() : GameState {
        val playersCopy = players.map { it.clone() }

        val shopSlotsCopy = shopSlots
            .map { slot -> slot.map { card -> card.copy() }.toMutableList() }
            .toMutableList()

        val shopSupplyCopy = shopSupply
            .map { slot -> slot.map { card -> card.copy() }.toMutableList() }
            .toMutableList()

        val clone = GameState(
                players = playersCopy,
                figurePositions = figurePositions.toMutableMap(),
                arrivedFigures = arrivedFigures.toMutableSet(),
                shopSlots = shopSlotsCopy,
                shopSupply = shopSupplyCopy,
                blockades = blockades.toMutableList(),
                pendingRemovals = pendingRemovals
                )
        clone.currentPlayerIndex = currentPlayerIndex
        clone.activeCard = activeCard

        return clone
    }
}