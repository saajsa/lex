package com.legumlex.client.feature.associate

import com.legumlex.client.data.api.ApiService
import com.legumlex.client.data.team.TeamSession
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.feature.board.BoardAccess
import com.legumlex.client.feature.board.BoardRepository
import com.legumlex.client.feature.board.parseSummary
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** review-098. */
class ReviewFixTest {
    private val cache = createTempDirectory().toFile()
    @After fun clean() { TeamSession.leave(); BoardHub.clear(); cache.deleteRecursively() }

    private fun file(path: String) = File(cache, path).apply { parentFile!!.mkdirs(); writeText("""{"date":"2027-01-01"}""") }

    @Test fun aLateLeaveDoesNotWipeOnesOwnDiary() {
        BoardHub.set(parseSummary(mapOf("counsel" to true)))
        AssocSession.leaveIfReading()
        assertTrue(BoardHub.access.value is BoardAccess.Yes)
        TeamSession.enter(7)
        AssocSession.leaveIfReading()
        assertTrue(BoardHub.access.value is BoardAccess.Unknown)
    }

    @Test fun aRepositoryKeepsTheFolderItWasMadeFor() {
        val api = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ApiService::class.java)) { _, _, _ -> null } as ApiService
        file("board/w1/day_2027-01-01.json")
        TeamSession.enter(1)
        val repo = BoardRepository(api, cache)
        TeamSession.enter(2)
        assertNotNull(runBlocking { repo.cachedDay("2027-01-01") })
    }

    @Test fun whatWasKeptOfOthersGoes() {
        val own = file("board/day_x.json"); val a = file("board/w1/orders/o.pdf"); val b = file("board/w2/sheets/s.pdf"); val photo = file("docs/join_photo.jpg")
        AssocSession.dropSaved(cache, 1)
        assertFalse(a.exists()); assertTrue(b.exists() && own.exists())
        AssocSession.wipeFiles(cache)
        assertFalse(b.exists() || photo.exists())
    }

    @Test fun aReadingThatEndsKeepsWhatWasTyped() {
        assertEquals("typed", kept("typed", "", "read"))
        assertEquals("read", kept("", "", "read"))
    }

    @Test fun aTeamPushForAnotherAccountWaitsForTheSwitch() {
        assertTrue(teamPushWaits("12", true, "client-5"))
        assertFalse(teamPushWaits("12", true, "client-12"))
        assertFalse(teamPushWaits(null, false, "guest"))
        assertTrue(teamPushWaits(null, true, "client-5"))
    }

    @Test fun aRightTakenAwayIsSeen() {
        val all = com.legumlex.client.data.team.Sees(cases = true, list = true, orders = true)
        assertTrue(lostRight(all, all.copy(orders = false)))
        assertFalse(lostRight(all.copy(orders = false), all))
        assertFalse(lostRight(null, all))
    }

    @Test fun noSignalOnReturnKeepsThePages() {
        assertFalse(leavesOnFailure(null, opening = false))
        assertFalse(leavesOnFailure(500, opening = false))
        assertTrue(leavesOnFailure(403, opening = false))
        assertTrue(leavesOnFailure(null, opening = true))
    }

    /** A junior's token never leaves the phone with a backup. */
    @Test fun theAssociatesStoreIsNotBackedUp() {
        val xml = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "src/main/res/xml") }.first { it.isDirectory }
        assertEquals(1, File(xml, "backup_rules.xml").readText().split("datastore/associate.preferences_pb").size - 1)
        assertEquals(2, File(xml, "data_extraction_rules.xml").readText().split("datastore/associate.preferences_pb").size - 1)
    }
}
