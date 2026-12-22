package service

import entity.LeaderboardEntry
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Tests for the function [LeaderboardService.recordWin].
 */
class RecordWinTest {

    /** A folder of its own for every test, so the real leaderboard of the game is never touched. */
    private val folder: File = createTempDirectory("leaderboard").toFile()

    /** The file the tests save the leaderboard in. */
    private val file = File(folder, "leaderboard.txt")

    /** Removes the folder of the test again. */
    @AfterTest
    fun removeFolder() {
        folder.deleteRecursively()
    }

    /**
     * If the file can not be written, the win still counts in memory and no error stops the end of the game.
     */
    @Test
    fun testRecordWinKeepsWinWhenSavingFails() {
        val service = LeaderboardService()
        // a folder can not be written like a file, so saving fails
        service.storageFile = folder

        service.recordWin("Taha")

        assertEquals(listOf(LeaderboardEntry("Taha", 1)), service.entries())
    }

    /**
     * Every win counts once, and a new name gets its own line.
     */
    @Test
    fun testRecordWinCountsWins() {
        val service = LeaderboardService()

        service.recordWin("Taha")
        service.recordWin("Yazan")
        service.recordWin("Taha")

        assertEquals(listOf(LeaderboardEntry("Taha", 2), LeaderboardEntry("Yazan", 1)), service.entries())
    }

    /**
     * The wins are saved in the file and a new service with the same file reads them again.
     */
    @Test
    fun testRecordWinSurvivesRestart() {
        val service = LeaderboardService()
        service.storageFile = file
        service.recordWin("Taha")
        service.recordWin("Taha")
        service.recordWin("Lea")

        val restarted = LeaderboardService()
        restarted.storageFile = file

        assertEquals(listOf(LeaderboardEntry("Taha", 2), LeaderboardEntry("Lea", 1)), restarted.entries())
    }

    /**
     * Without a file nothing is written, so the tests of a game never change the real leaderboard.
     */
    @Test
    fun testRecordWinWithoutFileSavesNothing() {
        LeaderboardService().recordWin("Taha")

        assertTrue(folder.listFiles().orEmpty().isEmpty())
    }

    /**
     * A blank name can not win.
     */
    @Test
    fun testRecordWinRejectsBlankName() {
        assertFailsWith<IllegalArgumentException> { LeaderboardService().recordWin("  ") }
    }
}
