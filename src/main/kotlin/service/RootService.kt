package service

import entity.DoradoGame

/**
 * The root service class is responsible for managing services and the entity layer reference.
 * This class acts as a central hub for every other service within the application.
 */
class RootService {

    /** The service that starts and manages the game. */
    val gameService = GameService(this)

    /** The service that checks movement rules and finds playable hand cards. */
    val movementService = MovementService(this)

    /** The service that explains the purple action cards to the player. */
    val cardInfoService = CardInfoService(this)

    /** The service that plays the purple action cards. */
    val actionCardService = ActionCardService(this)

    /** The service that knows the rules of the shop. */
    val shopService = ShopService(this)

    /** The service that counts the wins of all players over all games. */
    val leaderboardService = LeaderboardService()

    /** The game that is running right now, or null if no game was started yet. */
    var currentGame: DoradoGame? = null
}
