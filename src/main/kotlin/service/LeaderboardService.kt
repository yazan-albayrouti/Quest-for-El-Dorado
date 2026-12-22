package service

import entity.LeaderboardEntry
import java.io.File
import java.io.IOException

/**
 * Service that counts the wins of all players over all games.
 *
 * The wins are kept in memory. If [storageFile] is set, they are loaded from it and saved to it after every win,
 * so the leaderboard survives a restart of the game. Without a file, for example in the tests, nothing is saved.
 * In the file every line holds the wins and the name of one player, separated by a semicolon.
 * If the file can not be read or written, the wins are only kept in memory, so the game always goes on.
 */
class LeaderboardService {

    /** The wins by player name. */
    private val wins = mutableMapOf<String, Int>()

    /**
     * The file the wins are saved in, or null if they are only kept in memory.
     * Setting a file loads the wins that are already saved in it.
     */
    var storageFile: File? = null
        set(value) {
            field = value
            load()
        }

    /**
     * Returns the leaderboard: the most wins first, players with the same number of wins in alphabetical order.
     *
     * @return All players who have won at least once.
     */
    fun entries(): List<LeaderboardEntry> =
        wins.map { (name, count) -> LeaderboardEntry(name, count) }
            .sortedWith(compareByDescending<LeaderboardEntry> { it.wins }.thenBy { it.name.lowercase() })

    /**
     * Adds one win for the player with this name and saves the leaderboard if a [storageFile] is set.
     *
     * @param name The name of the winner.
     *
     * @throws IllegalArgumentException if the name is blank.
     */
    fun recordWin(name: String) {
        require(name.isNotBlank()) { "Ein Sieg braucht einen Spielernamen." }
        val key = name.trim()
        wins[key] = (wins[key] ?: 0) + 1
        save()
    }

    /**
     * Replaces the wins in memory by the ones in the [storageFile]. Lines that cannot be read are skipped.
     * A file that can not be read at all counts as an empty leaderboard.
     */
    private fun load() {
        wins.clear()
        val file = storageFile ?: return
        if (!file.isFile) return
        val lines = try {
            file.readLines()
        } catch (ignored: IOException) {
            emptyList()
        }
        for (line in lines) {
            val parts = line.split(SEPARATOR, limit = 2)
            val count = parts.firstOrNull()?.trim()?.toIntOrNull()
            val name = parts.getOrNull(1)?.trim()
            if (count != null && count > 0 && !name.isNullOrBlank()) {
                wins[name] = count
            }
        }
    }

    /**
     * Writes all wins into the [storageFile], if one is set.
     * If the file can not be written, for example because it is read-only, the wins stay in memory only.
     * Saving must never stop the end of a game.
     */
    private fun save() {
        val file = storageFile ?: return
        try {
            file.parentFile?.mkdirs()
            file.writeText(wins.entries.joinToString("\n", postfix = "\n") { (name, count) -> "$count$SEPARATOR$name" })
        } catch (ignored: IOException) {
            // the leaderboard of this session is still correct in memory
        }
    }

    /** Values that are used in the leaderboard service. */
    private companion object {
        /** Separates the wins from the name in a line of the file. */
        const val SEPARATOR = ";"
    }
}
