package service

import entity.Blockade
import entity.Card
import entity.CardColor
import entity.DoradoGame
import entity.FigureId
import entity.GameState
import entity.HexPosition
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.abs

/**
 * Checks movement rules and available hand payments without changing the game.
 *
 * @property rootService Provides the current game for movement queries.
 */
class MovementService(private val rootService: RootService) {

    /**
     * Finds the current player's hand cards that can help pay for a move to an adjacent field.
     * With no figure specified, considers every active figure of that player. Each card can help pay
     * for reachable rubble or a base camp if the hand contains enough distinct card instances.
     *
     * @param figure The active player's figure to check, or null to consider all of their figures.
     * @return The original card instances in hand order. The list is empty if no game is running or
     * no card can pay for a move by the requested figures.
     */
    fun getPlayableCards(figure: FigureId? = null): List<Card> {
        val game = rootService.currentGame ?: return emptyList()
        val state = game.currentState
        val hand = state.currentPlayer.cards
        if (hand.isEmpty()) return emptyList()

        val figures = if (figure == null) state.figurePositions.keys else listOf(figure)
        val reachableCodes = figures.asSequence()
            .filter { figureMoveRejection(state, it) == null }
            .map(state.figurePositions::getValue)
            .flatMap { source ->
                game.boardFields.asSequence()
                    .filter { (target, code) -> targetMoveRejection(game, source, target, code) == null }
                    .map { (_, code) -> code }
            }
            .toSet()
        val instanceCount = Collections.newSetFromMap(IdentityHashMap<Card, Boolean>()).apply { addAll(hand) }.size
        val costs = reachableCodes.mapNotNull { rubbleCost(it) ?: baseCampCost(it) }
        if (costs.any { it <= instanceCount }) return hand.toList()

        return hand.filter { card -> reachableCodes.any { code -> cardFitsField(card, code) } }
    }

    /**
     * Checks whether a figure can reach the target before checking its payment.
     *
     * @param game The running game.
     * @param figure The figure to move.
     * @param target The requested destination.
     * @return The target field code.
     * @throws IllegalArgumentException if the figure cannot reach the target.
     */
    internal fun validateMove(game: DoradoGame, figure: FigureId, target: HexPosition): String {
        val state = game.currentState
        figureMoveRejection(state, figure)?.let { throw IllegalArgumentException(it) }
        val source = state.figurePositions.getValue(figure)
        val targetCode = requireNotNull(game.boardFields[target]) {
            "Das Zielfeld befindet sich nicht auf dem Spielplan."
        }
        targetMoveRejection(game, source, target, targetCode)?.let { throw IllegalArgumentException(it) }
        return targetCode
    }

    /**
     * Checks whether a figure could step from one field to another, without looking at the payment.
     *
     * @param game The running game.
     * @param source The field where the figure stands.
     * @param target The field it wants to enter.
     *
     * @return True if the target is a free neighbouring field that can be entered and no blockade lies between.
     */
    internal fun canReach(game: DoradoGame, source: HexPosition, target: HexPosition): Boolean {
        val targetCode = game.boardFields[target] ?: return false
        return targetMoveRejection(game, source, target, targetCode) == null
    }

    /**
     * Checks whether a figure belongs to the active player and can still move on the board.
     *
     * @param state The current game state.
     * @param figure The figure to move.
     * @return The first rejection message, or null if the figure can move.
     */
    private fun figureMoveRejection(state: GameState, figure: FigureId): String? = when {
        figure.color != state.currentPlayer.color -> "Nur die Figuren des aktuellen Spielers dürfen bewegt werden."
        figure in state.arrivedFigures -> "Die Figur $figure hat El Dorado bereits erreicht."
        figure !in state.figurePositions -> "Die Figur $figure existiert nicht."
        else -> null
    }

    /**
     * Checks whether a destination can be reached from the source before considering any payment.
     *
     * @param game The running game.
     * @param source The field where the figure stands.
     * @param target The requested destination on the board.
     * @param targetCode The destination's field code.
     * @return The first rejection message, or null if the destination can be reached.
     */
    private fun targetMoveRejection(
        game: DoradoGame,
        source: HexPosition,
        target: HexPosition,
        targetCode: String
    ): String? = when {
        !source.isAdjacentTo(target) -> "Das Zielfeld liegt nicht direkt neben der Figur."
        targetCode == MOUNTAIN_CODE -> "Gebirgsfelder dürfen nicht betreten werden."
        targetCode == EL_DORADO_CODE -> "El Dorado erreicht man nur über eines der drei Zielfelder."
        target in game.currentState.figurePositions.values -> "Das Zielfeld ist bereits besetzt."
        blockadeBetween(game, source, target) != null -> "Zuerst muss die Barrikade geräumt werden."
        else -> null
    }

    /**
     * Finds a blockade at the common edge of adjacent fields on consecutive boards.
     *
     * @param game The running game.
     * @param from The source field.
     * @param to The target field.
     * @return The blockade on the edge, or null if the fields do not cross a blockade.
     */
    internal fun blockadeBetween(game: DoradoGame, from: HexPosition, to: HexPosition): Blockade? {
        val fromBoard = game.boardTiles[from]
        val toBoard = game.boardTiles[to]
        // only a step between two neighbouring fields on two following boards can cross a blockade
        val crossesConnection = fromBoard != null && toBoard != null && abs(fromBoard - toBoard) == 1
        if (!crossesConnection || !from.isAdjacentTo(to)) return null

        // the blockade of a connection belongs to the board with the lower number
        val boardBefore = minOf(checkNotNull(fromBoard), checkNotNull(toBoard))
        return game.currentState.blockades.firstOrNull { it.boardBefore == boardBefore }
    }

    /**
     * Checks if [card] alone is enough to enter a field with the code [fieldCode].
     *
     * @param card The card that is played.
     * @param fieldCode The code of the field, for example J2 for a jungle field with strength 2.
     *
     * @return True if the card fits the field.
     */
    internal fun cardFitsField(card: Card, fieldCode: String): Boolean {
        // fields without a number have strength 1
        val fieldStrength = fieldStrength(fieldCode)
        val neededColor = when (fieldCode.firstOrNull()) {
            'J', GOAL_LETTER -> CardColor.GREEN
            'W' -> CardColor.BLUE
            'V' -> CardColor.YELLOW
            else -> return false
        }
        val colorFits = card.color == neededColor || card.color == CardColor.WHITE
        return colorFits && card.strength >= fieldStrength
    }

    /**
     * Returns the exact number of hand cards required by a rubble field.
     *
     * @param fieldCode The destination code.
     * @return The card count, or null for a code other than R1 and R2.
     */
    internal fun rubbleCost(fieldCode: String): Int? = when (fieldCode) {
        "R1" -> 1
        "R2" -> 2
        else -> null
    }

    /**
     * Returns the exact number of hand cards required by a base camp.
     *
     * @param fieldCode The destination code.
     * @return The card count, or null for a code outside C1 to C4.
     */
    internal fun baseCampCost(fieldCode: String): Int? =
        if (fieldCode.startsWith(BASE_CAMP_LETTER) && fieldCode.length == 2 && fieldCode[1] in '1'..'4') {
            fieldCode[1].digitToInt()
        } else {
            null
        }

    /** Field codes shared by movement validation and the actions that use it. */
    internal companion object {
        /** The board field code for an impassable mountain. */
        const val MOUNTAIN_CODE = "M"

        /** The letter of a goal field before El Dorado, optionally followed by its strength, as in Z1. */
        const val GOAL_LETTER = 'Z'

        /** The code of the city of El Dorado, which can only be reached through a goal field. */
        const val EL_DORADO_CODE = "E"

        /** The letter of rubble in a field or blockade code, for example R2. */
        const val RUBBLE_LETTER = 'R'

        /** The letter of a base camp field, for example C1. */
        const val BASE_CAMP_LETTER = 'C'

        /**
         * Returns the strength a field needs, written behind its letter, for example 2 for J2.
         * Fields without a number, like the goal field, have strength 1.
         *
         * @param fieldCode The code of the field.
         * @return The strength of the field.
         */
        fun fieldStrength(fieldCode: String): Int = fieldCode.drop(1).toIntOrNull() ?: 1
    }
}
