package service

import entity.LeaderboardEntry
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests for the function [LeaderboardService.entries].
 */
class LeaderboardEntriesTest {

    /** A folder of its own for every test, so the real leaderboard of the game is never touched. */
    private val folder: File = createTempDirectory("leaderboard").toFile()

    /** Removes the folder of the test again. */
    @AfterTest
    fun removeFolder() {
        folder.deleteRecursively()
    }

    /**
     * Before the first win the leaderboard is empty.
     */
    @Test
    fun testEntriesStartEmpty() {
        assertTrue(LeaderboardService().entries().isEmpty())
    }

    /**
     * The most wins come first, players with the same number of wins in alphabetical order.
     */
    @Test
    fun testEntriesAreSortedByWins() {
        val service = LeaderboardService()
        listOf("Lea", "Yazan", "Taha", "Yazan", "anna", "Taha", "Taha").forEach { service.recordWin(it) }

        assertEquals(
            listOf(
                LeaderboardEntry("Taha", 3), LeaderboardEntry("Yazan", 2),
                LeaderboardEntry("anna", 1), LeaderboardEntry("Lea", 1)
            ),
            service.entries()
        )
    }

    /**
     * Lines of the file that can not be read are skipped, the others are still shown.
     */
    @Test
    fun testEntriesSkipBrokenLines() {
        val file = File(folder, "leaderboard.txt")
        file.writeText("3;Taha\nkaputt\n-1;Lea\n2;Yazan;Jr\n;\n")
        val service = LeaderboardService()

        service.storageFile = file

        assertEquals(listOf(LeaderboardEntry("Taha", 3), LeaderboardEntry("Yazan;Jr", 2)), service.entries())
    }
}
