package entity

/**
 * One line of the leaderboard: a player name and how many games this player has won.
 *
 * @property name The name of the player.
 * @property wins How many games the player has won, over all games that were played.
 */
data class LeaderboardEntry(val name: String, val wins: Int)
