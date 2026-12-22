package service

import entity.ActiveCard
import entity.Blockade
import entity.Card
import entity.CardColor
import entity.CardType
import entity.DoradoGame
import entity.FigureId
import entity.GameState
import entity.HexPosition
import entity.Player
import entity.PlayerColor
import entity.PlayerType
import service.MovementService.Companion.BASE_CAMP_LETTER
import service.MovementService.Companion.EL_DORADO_CODE
import service.MovementService.Companion.GOAL_LETTER
import service.MovementService.Companion.MOUNTAIN_CODE
import service.MovementService.Companion.RUBBLE_LETTER
import service.MovementService.Companion.fieldStrength

/**
 * Service that starts a Dorado game, moves player figures and ends turns.
 *
 * @property rootService The [RootService] that holds the current game.
 */
class GameService(private val rootService: RootService) : AbstractRefreshingService() {

    /**
     * Starts a new game with 2 to 4 players.
     *
     * Every player gets the same start deck with 1 sailor, 3 researchers and 4 travelers.
     * The deck is shuffled and becomes the draw stack, then every player draws 4 hand cards.
     * The first player in the list starts. On a board, players are assigned numbered start fields in turn order.
     * With two players this yields two figures each, on S1 and S3 for the first player and S2 and S4 for the second.
     * With three or four players each player gets one figure.
     *
     * @param playerColors The color of each player, in the order in which they play.
     * @param playerTypes The type of each player, in the same order as [playerColors]. Defaults to local players.
     * @param boardFields The field codes by position, or an empty map for a game started without a board.
     * @param startPositions The numbered start fields in order, beginning with S1.
     * @param blockadeCount How many blockades are placed, one for each connection between two terrain boards.
     *   The 6 blockades are shuffled and the first [blockadeCount] of them are used, the others stay in the box.
     *   The start board is no terrain board, so the first blockade lies between the boards 1 and 2,
     *   the second one between the boards 2 and 3, and so on.
     * @param boardTiles The board of each field, counted along the track with the start board as 0.
     *   The service needs it to know which move crosses a blockade. Fields without a board, like the goals,
     *   are missing. It can be empty for a game without a board.
     * @param stripTiles A set of the used strip tiles.
     * @param playerNames The name of each player, in the same order as [playerColors]. Without a list every player
     *   gets the name of its color, for example "Rot". The names count in the leaderboard.
     *
     * @throws IllegalArgumentException if there are not 2 to 4 players.
     * @throws IllegalArgumentException if [playerNames] is not empty and has a different size than [playerColors].
     * @throws IllegalArgumentException if a name in [playerNames] is empty or only has spaces.
     * @throws IllegalArgumentException if two players have the same name.
     * @throws IllegalArgumentException if both lists have a different size.
     * @throws IllegalArgumentException if two players have the same color.
     * @throws IllegalArgumentException if the board setup cannot place all figures on distinct fields
     *   outside mountains and goals.
     * @throws IllegalArgumentException if [blockadeCount] is not between 0 and 6.
     * @throws IllegalArgumentException if [boardTiles] names a field that is not on the board.
     */
    // the setup of a game needs all these values, a parameter object would only move them somewhere else
    @Suppress("LongParameterList")
    fun startGame(
        playerColors: List<PlayerColor>,
        playerTypes: List<PlayerType> = List(playerColors.size) { PlayerType.LOCAL },
        boardFields: Map<HexPosition, String> = emptyMap(),
        startPositions: List<HexPosition> = emptyList(),
        blockadeCount: Int = 0,
        boardTiles: Map<HexPosition, Int> = emptyMap(),
        stripTiles: Set<Int> = emptySet(),
        playerNames: List<String> = emptyList()
    ) {
        require(playerColors.size in 2..4) { "Es müssen 2 bis 4 Spieler sein." }
        require(playerColors.size == playerTypes.size) { "Jeder Spieler braucht eine Farbe und einen Typ." }
        require(playerColors.distinct().size == playerColors.size) { "Jede Farbe darf nur einmal vorkommen." }
        require(blockadeCount in 0..BLOCKADE_TOTAL) { "Es gibt nur $BLOCKADE_TOTAL Blockaden." }
        require(boardTiles.keys.all { it in boardFields }) { "Jedes Feld einer Tafel muss auf dem Spielplan liegen." }
        require(playerNames.isEmpty() || playerNames.size == playerColors.size) {
            "Jeder Spieler braucht einen Namen."
        }
        require(playerNames.none { it.isBlank() }) { "Jeder Spieler braucht einen Namen." }
        val names = playerColors.mapIndexed { index, color ->
            playerNames.getOrNull(index)?.trim() ?: defaultName(color)
        }
        require(names.map { it.lowercase() }.distinct().size == names.size) { "Jeder Name darf nur einmal vorkommen." }

        val playerCount = playerColors.size
        val figureCount = if (playerCount == 2) 4 else playerCount
        val starts = startPositions.take(figureCount)
        if (boardFields.isNotEmpty() || startPositions.isNotEmpty()) {
            require(
                starts.size == figureCount &&
                    starts.toSet().size == starts.size &&
                    starts.all { position ->
                        val code = boardFields[position]
                        code != null && code != MOUNTAIN_CODE && code != EL_DORADO_CODE &&
                            !code.startsWith(GOAL_LETTER)
                    }
            ) { "Jede Figur benötigt ein eigenes Startfeld außerhalb von Gebirgs- und Zielfeldern." }
        }

        val players = mutableListOf<Player>()
        for (i in playerColors.indices) {
            val deck = createStartDeck().shuffled()

            // the first 4 cards go to the hand, the rest is the draw stack
            val player = Player(playerColors[i], playerTypes[i], deck.take(HAND_SIZE), names[i])
            player.drawStack.addAll(deck.drop(HAND_SIZE))
            players.add(player)
        }

        val figurePositions = starts.mapIndexed { index, position ->
            FigureId(playerColors[index % playerCount], index / playerCount + 1) to position
        }.toMap(mutableMapOf())
        // the remaining blockades go back into the box
        val blockades = createBlockades().shuffled().take(blockadeCount)
            .mapIndexed { connection, blockade -> blockade.copy(boardBefore = connection + 1) }
            .filterNot { it.boardBefore in stripTiles }
            .toMutableList()
        val state = GameState(
            players,
            figurePositions,
            shopSlots = createInitialShopSlots(),
            shopSupply = createInitialShopSupply(),
            blockades = blockades
        )
        rootService.currentGame = DoradoGame(state, boardFields.toMap(), boardTiles.toMap())

        onAllRefreshables { refreshAfterStartGame() }
    }

    /**
     * Returns the blockade that lies between two neighbouring fields, if there is one.
     * A blockade lies between the board [entity.Blockade.boardBefore] and the next board,
     * so a step from a field of one of these boards to a field of the other one crosses it, in both directions.
     *
     * @param from The field a figure steps from.
     * @param to The neighbouring field the figure steps to.
     *
     * @return The blockade on the way, or null if the step does not cross a blockade that is still on the board.
     *
     * @throws IllegalStateException if no game is running.
     */
    fun blockadeBetween(from: HexPosition, to: HexPosition): Blockade? {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        return rootService.movementService.blockadeBetween(game, from, to)
    }

    /**
     * Moves one figure controlled by the active player to an unoccupied adjacent field other than a mountain.
     * Entering a goal records the figure's arrival and removes it from the board.
     * Rubble and base camps require payment through [moveFigureOntoRubble] or [moveFigureOntoBaseCamp].
     *
     * @param figure The identity of the individual figure to move.
     * @param target The destination on the board.
     * @throws IllegalStateException if there is no running game.
     * @throws IllegalArgumentException if the figure belongs to an inactive player, has arrived, is missing,
     *   or the target is rubble, a base camp or not an unoccupied, passable neighboring field.
     * @throws IllegalArgumentException if a blockade still lies between the figure and the target,
     *   see [clearBlockade].
     */
    fun moveFigure(figure: FigureId, target: HexPosition) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        val targetCode = rootService.movementService.validateMove(game, figure, target)
        require(!targetCode.startsWith(RUBBLE_LETTER)) { "Für Geröll müssen Handkarten ausgespielt werden." }
        require(!targetCode.startsWith(BASE_CAMP_LETTER)) { "Für ein Basislager müssen Handkarten entsorgt werden." }
        applyMove(game, figure, target, targetCode)
    }

    /**
     * Records and applies a validated move and its payment before notifying the view.
     *
     * @param game The running game.
     * @param figure The figure to move.
     * @param target The validated destination.
     * @param targetCode The validated field code.
     * @param payment The exact hand card instances to remove. Base camp payments leave the game.
     *   Other payments go to the played cards. An empty list denotes an unpaid move.
     * @param activeCard The remaining strength after the move. By default, the current one stays, which is the case
     *   for an unpaid move. Cards that pay for rubble or a base camp pass null, because they replace the card before.
     *   It is dropped as well when the figure it belongs to arrives in El Dorado.
     * @throws IllegalArgumentException if a payment card is missing or selected repeatedly.
     */
    internal fun applyMove(
        game: DoradoGame,
        figure: FigureId,
        target: HexPosition,
        targetCode: String,
        payment: List<Card> = emptyList(),
        activeCard: ActiveCard? = game.currentState.activeCard
    ) {
        rootService.actionCardService.checkNoPendingRemoval()
        val state = game.currentState
        val player = state.currentPlayer
        val remainingHand = remainingHandAfterPayment(player, payment)
        val previousActiveCard = state.activeCard
        game.undoStack.add(state.clone())
        game.redoStack.clear()
        if (payment.isNotEmpty()) {
            player.cards = remainingHand
            if (!targetCode.startsWith(BASE_CAMP_LETTER)) {
                player.playedCards.addAll(payment)
            }
        }
        // a figure that enters a goal field goes straight to El Dorado, so the goal field is free again
        val arrived = targetCode.startsWith(GOAL_LETTER)
        if (arrived) {
            state.figurePositions.remove(figure)
            state.arrivedFigures.add(figure)
        } else {
            state.figurePositions[figure] = target
        }
        // a figure that has arrived can not move anymore and its strength may not go to another figure, so it is lost
        state.activeCard = activeCard?.takeUnless { arrived && it.figure == figure }
        onAllRefreshables { refreshAfterFigureMoved(figure) }
        if (payment.isNotEmpty()) onAllRefreshables { refreshAfterCardPlayed() }
        if (state.activeCard != previousActiveCard) onAllRefreshables { refreshAfterRemainingStrengthChanged() }
    }

    /**
     * Resolves the selected card instances against a copy of the hand, consuming each selection once.
     *
     * @param player The player who pays.
     * @param payment The requested hand card instances.
     * @return The unpaid cards in their original hand order.
     * @throws IllegalArgumentException if a selected instance is unavailable or repeated.
     */
    private fun remainingHandAfterPayment(player: Player, payment: List<Card>): List<Card> {
        val hand = player.cards.toMutableList()
        for (card in payment) {
            require(payment.count { it === card } == 1) { "Wähle jede Handkarte nur einmal aus." }
            val index = hand.indexOfFirst { it === card }
            require(index >= 0) { "Eine ausgewählte Karte ist nicht mehr auf der Hand." }
            hand.removeAt(index)
        }
        return hand
    }

    /**
     * Moves a figure of the current player onto a neighboring field by playing one hand card.
     *
     * The card has to fit the field:
     * a jungle or goal field needs a green card, a river field a blue card and a village field a yellow card.
     * A white card fits all three. The strength of the card has to be at least the strength of the field.
     * Other fields have no matching card, so they can not be entered this way.
     * The card leaves the hand immediately and goes onto the discard stack at the end of the turn.
     * A player can play several cards in one turn, but every card only once, because it leaves the hand.
     *
     * @param card The exact hand card instance that is played.
     * @param figure The figure that moves.
     * @param target The field the figure moves to.
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if the card is not in the hand of the current player.
     * @throws IllegalArgumentException if the card does not fit the target field.
     * @throws IllegalArgumentException if the figure can not move onto the target, see [moveFigure].
     */
    fun moveFigureWithCard(card: Card, figure: FigureId, target: HexPosition) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        val targetCode = rootService.movementService.validateMove(game, figure, target)
        require(rootService.movementService.cardFitsField(card, targetCode)) { "Die Karte passt nicht zu diesem Feld." }
        val leftover = ActiveCard(
            card = card,
            figure = figure,
            terrain = terrainType(targetCode),
            remainingStrength = (card.strength - fieldStrength(targetCode)).coerceAtLeast(0)
        )
        applyMove(game, figure, target, targetCode, listOf(card), leftover)
    }

    /**
     * Moves the active player's figure onto adjacent rubble by playing the exact number of hand cards.
     * R1 costs one card and R2 costs two. Color, strength and card effects do not affect payment.
     * One-time cards paid this way stay in the deck and are discarded at the end of the turn.
     * The cards that pay replace the card played before, so the strength that was left of it is lost.
     *
     * @param figure The figure to move.
     * @param target The rubble destination.
     * @param cards The distinct card instances selected from the current player's hand.
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if the move is invalid, the field is not R1 or R2,
     *   or the payment has the wrong count or contains an unavailable or repeated card instance.
     */
    fun moveFigureOntoRubble(figure: FigureId, target: HexPosition, cards: List<Card>) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        val targetCode = rootService.movementService.validateMove(game, figure, target)
        val cost = requireNotNull(rootService.movementService.rubbleCost(targetCode)) {
            "Dieses Feld ist kein gültiges Geröllfeld (R1 oder R2)."
        }
        require(cards.size == cost) { "Wähle für $targetCode genau $cost Handkarte(n) aus." }
        applyMove(game, figure, target, targetCode, cards, activeCard = null)
    }

    /**
     * Moves a figure onto an adjacent base camp by permanently removing one hand card per printed symbol.
     * The board graphics support one to four symbols. Any hand card can pay without activating its effect.
     * The cards that pay replace the card played before, so the strength that was left of it is lost.
     *
     * @param figure The active player's figure to move.
     * @param target The base camp to enter.
     * @param cards The distinct card instances selected from the current player's hand.
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if the figure cannot reach the target, the target code is outside C1 to C4,
     *   or the selection has the wrong size or contains a missing or repeated card instance.
     */
    fun moveFigureOntoBaseCamp(figure: FigureId, target: HexPosition, cards: List<Card>) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        val targetCode = rootService.movementService.validateMove(game, figure, target)
        val cost = requireNotNull(rootService.movementService.baseCampCost(targetCode)) {
            "Dieses Feld ist kein gültiges Basislager (C1 bis C4)."
        }
        require(cards.size == cost) {
            "Für dieses Basislager musst du genau $cost ${if (cost == 1) "Handkarte" else "Handkarten"} entsorgen."
        }
        applyMove(game, figure, target, targetCode, cards, activeCard = null)
    }

    /**
     * Routes a hand selection to the rubble, base camp or landscape payment rules for the destination.
     *
     * @param figure The figure to move.
     * @param target The requested destination.
     * @param cards The selected instances from the current player's hand.
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if the destination, figure or payment is invalid.
     */
    fun moveFigureWithCards(figure: FigureId, target: HexPosition, cards: List<Card>) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        when (game.boardFields[target]?.firstOrNull()) {
            RUBBLE_LETTER -> moveFigureOntoRubble(figure, target, cards)
            BASE_CAMP_LETTER -> moveFigureOntoBaseCamp(figure, target, cards)
            else -> {
                if (cards.isEmpty() && game.currentState.activeCard != null) {
                    moveFigureWithRemainingStrength(figure, target)
                } else {
                    require(cards.size == 1) { "Wähle für ein Landschaftsfeld genau eine Handkarte aus." }
                    moveFigureWithCard(cards.single(), figure, target)
                }
            }
        }
    }

    /**
     * Moves the figure that played the card last onto a neighboring field with the strength that is left of it.
     * The field has to be of the same terrain type as the first move with that card, even for a white card.
     * The strength that is left has to be at least the strength of the field.
     * A figure that arrives in El Dorado loses the rest of the strength.
     *
     * @param figure The figure that moves. It has to be the figure that played the card.
     * @param target The field the figure moves to.
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if no card is active.
     * @throws IllegalArgumentException if the strength belongs to another figure.
     * @throws IllegalArgumentException if the field has another terrain type, the strength is not enough,
     *   or the figure can not move onto the target, see [moveFigure].
     */
    fun moveFigureWithRemainingStrength(figure: FigureId, target: HexPosition) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        val active = requireNotNull(game.currentState.activeCard) { "Du hast keine aktive Karte." }
        require(active.figure == figure) { "Die übrige Stärke gehört zu einer anderen Figur." }
        val targetCode = rootService.movementService.validateMove(game, figure, target)
        val needed = fieldStrength(targetCode)
        // the leftover keeps the rules of its card and stays on the terrain type of the first move
        require(
            terrainType(targetCode) == active.terrain &&
                    rootService.movementService.cardFitsField(active.card.copy(strength = needed), targetCode)
        ) { "Die übrige Stärke passt nur auf Felder der gleichen Geländeart." }
        require(active.remainingStrength >= needed) {
            "Die übrige Stärke (${active.remainingStrength}) reicht nicht für Stärke $needed."
        }
        applyMove(game, figure, target, targetCode, activeCard = active.spend(needed))
    }

    /** The terrain type of field code. The goal fields are golden jungle fields. */
    private fun terrainType(code: String): Char = if (code.startsWith(GOAL_LETTER)) JUNGLE_LETTER else code.first()

    /**
     * Clears the blockade between a figure of the current player and the neighbouring field [target].
     *
     * The first player who wants to cross a blockade has to fulfil its condition, just like on a field:
     * a jungle, river or village blockade needs one single card that would also be enough for such a field,
     * a rubble blockade needs as many cards of any kind as its strength.
     * The player takes the blockade, it decides ties at the end of the game. The paying cards leave the hand
     * and go onto the discard stack at the end of the turn. Nobody may stand on a blockade, so the figure
     * stays where it is; from now on every figure can step to the next board, for example with [moveFigureWithCard].
     * A card that pays for a jungle, river or village blockade keeps what it has more than the blockade needs,
     * for the figure that cleared it, see [moveFigureWithRemainingStrength]. The cards of a rubble blockade give no
     * strength, and playing them drops the strength that was left of the card before.
     *
     * @param cards The hand cards that pay for the blockade.
     * @param figure The figure of the current player that stands next to the blockade.
     * @param target The field behind the blockade, it tells which blockade is meant.
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if the figure is not a figure of the current player on the board.
     * @throws IllegalArgumentException if there is no blockade between the figure and [target].
     * @throws IllegalArgumentException if a card is not in the hand of the current player.
     * @throws IllegalArgumentException if the cards do not fulfil the condition of the blockade.
     */
    fun clearBlockade(cards: List<Card>, figure: FigureId, target: HexPosition) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        rootService.actionCardService.checkNoPendingRemoval()
        val state = game.currentState
        val player = state.currentPlayer
        require(figure.color == player.color) { "Nur die eigenen Figuren dürfen ziehen." }
        val source = requireNotNull(state.figurePositions[figure]) { "Die Figur steht nicht auf dem Spielplan." }
        val blockade = requireNotNull(blockadeBetween(source, target)) { "Hier liegt keine Barrikade." }

        val remainingHand = remainingHandAfterPayment(player, cards)
        require(cardsFitBlockade(cards, blockade.fieldCode)) { "Diese Karten reichen nicht für die Barrikade." }

        // a card that pays for a landscape blockade keeps what it has more than the blockade needs, for this figure
        // unless it is a rubble blockade.
        val previousActiveCard = state.activeCard
        val activeCard = if (blockade.fieldCode.first() == RUBBLE_LETTER) {
            null
        } else {
            ActiveCard(
                card = cards.single(),
                figure = figure,
                terrain = terrainType(blockade.fieldCode),
                remainingStrength = (cards.single().strength - fieldStrength(blockade.fieldCode)).coerceAtLeast(0)
            )
        }

        game.undoStack.add(state.clone())
        game.redoStack.clear()
        state.blockades.remove(blockade)
        state.activeCard = activeCard
        player.collectedBlockades.add(blockade)
        player.cards = remainingHand
        player.playedCards.addAll(cards)
        onAllRefreshables {
            refreshAfterBlockadeCleared(blockade)
            refreshAfterCardPlayed()
        }
        if (state.activeCard != previousActiveCard) onAllRefreshables { refreshAfterRemainingStrengthChanged() }
    }

    /**
     * Checks if [cards] fulfil the condition of a blockade with the code [fieldCode].
     * Rubble only counts the cards, every other terrain needs one single card that fits like on a field.
     *
     * @param cards The cards that pay for the blockade.
     * @param fieldCode The condition of the blockade, for example R2 for rubble with strength 2.
     *
     * @return True if the cards are enough for the blockade.
     */
    private fun cardsFitBlockade(cards: List<Card>, fieldCode: String): Boolean =
        if (fieldCode.first() == RUBBLE_LETTER) {
            cards.size == (fieldCode.drop(1).toIntOrNull() ?: 1)
        } else {
            cards.size == 1 && rootService.movementService.cardFitsField(cards.single(), fieldCode)
        }

    /**
     * Finds the winner among the players who have arrived in El Dorado, meaning that all their figures did.
     * The winner is the first player of the ranking that [endGame] passes to the GUI.
     *
     * This function only compares the players. It does not check whether the last round is over.
     *
     * @return The winner, or null if no player has arrived with all figures yet.
     *
     * @throws IllegalStateException if no game is running.
     */
    fun findWinner(): Player? = rankArrivedPlayers().firstOrNull()

    /**
     * Ranks the players who have arrived in El Dorado, meaning that all their figures did.
     *
     * The players are compared by these rules one after the other:
     * 1. the player with the most blockades,
     * 2. the player who has the blockade with the highest number,
     * 3. if nobody has a blockade, the player who arrived first.
     *
     * @return The arrived players, the best one first, or an empty list if nobody has arrived yet.
     *
     * @throws IllegalStateException if no game is running.
     */
    private fun rankArrivedPlayers(): List<Player> {
        val state = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }.currentState
        // the set keeps the order of arrival, so the last figure of a player tells when the player arrived
        val arrivals = state.arrivedFigures.map { it.color }
        val arrivedPlayers = state.players.filter { player ->
            player.color in arrivals && state.figurePositions.keys.none { it.color == player.color }
        }

        return arrivedPlayers.sortedWith(
            compareByDescending<Player> { it.collectedBlockades.size }
                .thenByDescending { player -> player.collectedBlockades.maxOfOrNull { it.number } ?: 0 }
                .thenBy { arrivals.lastIndexOf(it.color) }
        )
    }

    /**
     * Discards the outgoing player's played cards and fills their hand up to 4 cards from the draw stack,
     * then advances to the next player, so the drawn cards can only be used in the player's next turn.
     * If the draw stack runs out before the hand is full, or is empty after drawing, the discard stack
     * (including the cards played in this turn) is shuffled into the draw stack, and drawing continues
     * if cards are still missing. If draw stack and discard stack together have too few cards, all of them
     * are drawn, and the turn still ends.
     * Unplayed hand cards stay in the hand.
     * Unspent coins stay with the player, who may buy a card again in their next turn.
     * After the last player the first player is at turn again.
     * Clears the movement history so undo and redo cannot cross the turn boundary.
     *
     * When a player has brought all figures to El Dorado, the last round is played to its end,
     * so that every player had the same number of turns. The round ends when the first player
     * would be at turn again. Then [endGame] is called instead of the end turn refresh.
     *
     * @throws IllegalStateException if no game is running.
     */
    fun endTurn() {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        rootService.actionCardService.checkNoPendingRemoval()

        val player = game.currentState.currentPlayer
        game.currentState.activeCard = null
        player.discardStack.addAll(player.playedCards)
        player.playedCards.clear()
        player.hasBoughtCard = false
        drawUpToHandSize(player)
        game.currentState.nextPlayer()
        game.undoStack.clear()
        game.redoStack.clear()

        // the round is over when the first player is at turn again, and a winner exists once a player has arrived
        if (game.currentState.currentPlayerIndex == 0 && findWinner() != null) {
            endGame()
        } else {
            onAllRefreshables { refreshAfterEndTurn() }
        }
    }

    /**
     * Ends the game after the last round and tells the GUI the ranking of the players who arrived in El Dorado.
     * The first player of the ranking has won, see [findWinner]. Players who did not arrive have no place.
     * The game stays in the [RootService], so the end screen can still show all players.
     * The winner gets one more win in the leaderboard, see [LeaderboardService.recordWin].
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalStateException if no player has brought all figures to El Dorado yet.
     */
    fun endGame() {
        val ranking = rankArrivedPlayers()
        check(ranking.isNotEmpty()) { "Noch kein Spieler hat alle Figuren nach El Dorado gebracht." }
        rootService.leaderboardService.recordWin(ranking.first().name)

        onAllRefreshables { refreshAfterGameEnd(ranking) }
    }

    /**
     * Fills the hand of [player] up to 4 cards from the top of the draw stack.
     * If the draw stack is empty, the discard stack is shuffled
     * and transferred to the draw stack.
     * Drawing continues until the hand contains at least 4 cards
     * or no more cards are available
     *
     * @param player The player whose hand is filled.
     */
    private fun drawUpToHandSize(player: Player) {
        val count = minOf(HAND_SIZE - player.cards.size, player.drawStack.size).coerceAtLeast(0)
        val drawnCards = player.drawStack.take(count)
        repeat(count) { player.drawStack.removeAt(0) }
        player.cards = player.cards + drawnCards
        if (player.drawStack.isEmpty()) {
            fillDrawFromDiscard(player)
            val count2 = minOf(HAND_SIZE - player.cards.size, player.drawStack.size).coerceAtLeast(0)
            val drawnCards2 = player.drawStack.take(count2)
            repeat(count2) { player.drawStack.removeAt(0) }
            player.cards += drawnCards2
        }
    }

    /**
     * Fills the draw stack with the shuffled cards of the discard stack.
     *
     * @param player The player where this is done.
     */
    internal fun fillDrawFromDiscard(player: Player) {
        val discard = player.discardStack
        discard.shuffle()
        player.drawStack.addAll(discard)
        player.discardStack.clear()
    }

    /**
     * Returns the German name of a color, which a player gets when the game starts without names.
     *
     * @param color The color of the player.
     *
     * @return The name of the color, for example "Rot".
     */
    private fun defaultName(color: PlayerColor): String = when (color) {
        PlayerColor.RED -> "Rot"
        PlayerColor.BLUE -> "Blau"
        PlayerColor.WHITE -> "Weiß"
        PlayerColor.YELLOW -> "Gelb"
    }

    /**
     * Creates the 8 cards that every player has at the start of the game.
     *
     * @return A new list with 1 sailor, 3 researchers and 4 travelers.
     */
    private fun createStartDeck(): List<Card> {
        val deck = mutableListOf<Card>()
        deck.add(Card(CardColor.BLUE, CardType.SAILOR, strength = 1))
        repeat(3) { deck.add(Card(CardColor.GREEN, CardType.RESEARCHER, strength = 1)) }
        repeat(4) { deck.add(Card(CardColor.YELLOW, CardType.TRAVELER, strength = 1)) }
        return deck
    }

    /**
     * Creates the 6 blockades of the game in the order of their numbers.
     * They do not lie on the board yet, so their connection is still 0; [startGame] places them.
     *
     * @return A new list with the blockades 1 to 6: jungle 1, village 1, rubble 1, river 1, jungle 2 and rubble 2.
     */
    private fun createBlockades(): List<Blockade> = listOf(
        Blockade(1, "J1", boardBefore = 0),
        Blockade(2, "V1", boardBefore = 0),
        Blockade(3, "R1", boardBefore = 0),
        Blockade(4, "W1", boardBefore = 0),
        Blockade(5, "J2", boardBefore = 0),
        Blockade(6, "R2", boardBefore = 0)
    )

    /** Creates 3 instances of the first 6 cards that are on the shop slots.
     *
     * @return A list of a list that contains 3 instances of each of the 6 cards.
     */
    private fun createInitialShopSlots() : MutableList<MutableList<Card>> {
        val initialCards = listOf(
            Card(
                CardColor.GREEN,
                CardType.SCOUT,
                strength = 2,
                price = 1
            ),
            Card(
                CardColor.YELLOW,
                CardType.PHOTOGRAPHER,
                strength = 2,
                price = 2
            ),
            Card(
                CardColor.WHITE,
                CardType.JACK_OF_ALL_TRADES,
                strength = 1,
                price = 2
            ),
            Card(
                CardColor.GREEN,
                CardType.TRAILBLAZER,
                strength = 3,
                price = 3
            ),
            Card(
                CardColor.YELLOW,
                CardType.TREASURE_CHEST,
                strength = 4,
                price = 3,
                isOneTime = true
            ),
            Card(
                CardColor.PURPLE,
                CardType.TRANSMITTER,
                price = 4,
                isOneTime = true
            )
        )

        return initialCards.map { initial ->
            MutableList(3) { initial.clone() }
        }.toMutableList()
    }

    /** Creates the 12 cards that are in the shop supply.
     *
     * @return A shuffled list of the 12 cards in the shop supply.
     */
    private fun createInitialShopSupply() : MutableList<MutableList<Card>> =
        listOf(
            Card(
                CardColor.PURPLE,
                CardType.SCIENTIST,
                price = 4
            ),
            Card(
                CardColor.PURPLE,
                CardType.CARTOGRAPHER,
                price = 4
            ),
            Card(
                CardColor.WHITE,
                CardType.PROP_PLANE,
                strength = 4,
                price = 4,
                isOneTime = true
            ),
            Card(
                CardColor.WHITE,
                CardType.ADVENTURER,
                strength = 2,
                price = 4
            ),
            Card(
                CardColor.YELLOW,
                CardType.MILLIONAIRE,
                strength = 4,
                price = 5
            ),
            Card(
                CardColor.GREEN,
                CardType.PIONEER,
                strength = 5,
                price = 5,
            ),
            Card(
                CardColor.PURPLE,
                CardType.NATIVE,
                price = 5
            ),
            Card(
                CardColor.PURPLE,
                CardType.COMPASS,
                price = 2,
                isOneTime = true
            ),
            Card(
                CardColor.BLUE,
                CardType.CAPTAIN,
                strength = 3,
                price = 2,
            ),
            Card(
                CardColor.YELLOW,
                CardType.JOURNALIST,
                strength = 3,
                price = 3,
            ),
            Card(
                CardColor.GREEN,
                CardType.GIANT_MACHETE,
                strength = 6,
                price = 3,
                isOneTime = true
            ),
            Card(
                CardColor.PURPLE,
                CardType.TRAVEL_LOG,
                price = 3,
                isOneTime = true
            )
        )
            .shuffled()
            .map { template ->
                MutableList(3) { template.clone() }
            }
            .toMutableList()

    /**
     * Sells the selected cards and adds their value to the coins of the player.
     * The sold cards go onto the discard stack at the end of the turn, so they can not be drawn again before.
     * A one-time card that pays with its coins, like the propeller plane, leaves the game instead.
     *
     * @param cardIndices The indices of the cards.
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if [cardIndices] is empty.
     * @throws IllegalArgumentException if the indices are not indices of the players cards.
     */
    fun sellCards(cardIndices: Set<Int>) {
        require(cardIndices.isNotEmpty()) { "Es muss mindestens eine Karte ausgewählt werden." }
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        rootService.actionCardService.checkNoPendingRemoval()
        val state = game.currentState
        val player = state.currentPlayer
        require(cardIndices.all { it in player.cards.indices }) {"Ungültiger Kartenindex"}

        val soldCards = cardIndices.map { player.cards[it] }
        val handCards = player.cards.toMutableList()

        cardIndices.sortedDescending().forEach { cardIndex ->
            handCards.removeAt(cardIndex)
        }
        player.cards = handCards
        player.playedCards.addAll(soldCards.filterNot { rootService.shopService.leavesGameWhenPaid(it) })

        player.coins += soldCards.sumOf { rootService.shopService.coinValue(it) }

        onAllRefreshables { refreshAfterCardSold() }
    }

    /**
     * Buys the top card of a stack in the shop with the coins of the current player.
     * The price is taken from the coins, and the card goes onto the discard stack of the player.
     * Only one card may be bought per turn.
     *
     * A card of the market can always be bought. A card of the supply above the market can only be bought
     * while a place in the market is empty; the other cards of that stack then move onto the first empty place,
     * see [ShopService.moveSupplyStackToMarket]. The views first hear about the bought card and then about the move,
     * so the shop can show the stack sliding into the market.
     *
     * @param stackIndex The index of the stack in the market or in the supply.
     * @param fromMarket True for a stack of the market, false for a stack of the supply.
     *
     * @throws IllegalStateException if no game is running.
     * @throws IllegalArgumentException if the player has already bought a card in this turn.
     * @throws IllegalArgumentException if there is no stack at [stackIndex] or the stack is empty.
     * @throws IllegalArgumentException if a card of the supply is bought while no place in the market is empty.
     * @throws IllegalArgumentException if the player has not enough coins.
     */
    fun buyCard(stackIndex: Int, fromMarket: Boolean) {
        val game = checkNotNull(rootService.currentGame) { "Es läuft gerade kein Spiel." }
        rootService.actionCardService.checkNoPendingRemoval()
        val state = game.currentState
        val player = state.currentPlayer
        require(!player.hasBoughtCard) { "Du hast in diesem Zug schon eine Karte gekauft." }
        val stacks = if (fromMarket) state.shopSlots else state.shopSupply
        val stack = requireNotNull(stacks.getOrNull(stackIndex)) { "Diesen Stapel gibt es nicht." }
        require(stack.isNotEmpty()) { "Dieser Stapel ist leer." }
        val freePlace = state.shopSlots.indexOfFirst { it.isEmpty() }
        require(fromMarket || freePlace >= 0) { "Erst wenn im Markt ein Platz frei ist, kann man hier kaufen." }
        // the last card of a stack lies on top
        val card = stack.last()
        require(player.coins >= card.price) { "Du hast nicht genug Münzen." }

        stack.removeAt(stack.lastIndex)
        player.coins -= card.price
        player.discardStack.add(card)
        player.hasBoughtCard = true

        onAllRefreshables { refreshAfterCardBought() }
        if (!fromMarket) rootService.shopService.moveSupplyStackToMarket(stackIndex)
    }

    /** Values that are used in the game service. */
    private companion object {
        const val HAND_SIZE = 4

        /** The number of blockades in the game box. */
        const val BLOCKADE_TOTAL = 6

        /** The letter of jungle fields, which the goal fields count as. */
        const val JUNGLE_LETTER = 'J'
    }
}
