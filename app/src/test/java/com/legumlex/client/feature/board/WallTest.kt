package com.legumlex.client.feature.board

import com.legumlex.client.feature.home.EntranceState
import com.legumlex.client.feature.home.WorkspaceWall
import com.legumlex.client.feature.home.entranceState
import com.legumlex.client.feature.home.parseWalls
import com.legumlex.client.feature.home.subscribeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-103: the counsel wall and offer from credit_view, the wall's release line, and the client walls. */
class WallTest {
    private val moshi = com.squareup.moshi.Moshi.Builder().build().adapter(Map::class.java)
    private fun view(j: String) = parseCreditView(moshi.fromJson(j))

    @Test fun wallAndOfferParse() {
        val v = view("""{"state":"exhausted","trial":null,"paywall":null,"import_gate":null,"wall":true,"wall_below":50,
            "offer":{"key":"welcome","label":"Welcome Offer","credits":50,"bonus":50,"total":100,"price":59}}""")
        assertTrue(v.wall); assertEquals(50, v.wallBelow)
        val o = v.offer!!
        assertEquals("welcome", o.key); assertEquals(50, o.credits); assertEquals(50, o.bonus); assertEquals(100, o.total); assertEquals(59.0, o.price, 0.001)
        assertEquals("Load 50, Get 50 More", wallAction(o))
    }

    @Test fun olderServerHasNoWallNoOffer() {
        val v = view("""{"state":"low","trial":null,"paywall":null,"import_gate":null}""")
        assertFalse(v.wall); assertNull(v.offer); assertEquals(50, v.wallBelow)
        assertEquals("Load Credits", wallAction(null))
        assertTrue(parseCreditView(null) === CreditView.UNKNOWN)
    }

    @Test fun wallReleasesAtTheLine() {
        assertFalse(wallReleased(49, 50)); assertTrue(wallReleased(50, 50)); assertTrue(wallReleased(100, 50))
    }

    @Test fun primaryBuysTheOfferElseTheChosenPackElseTheFirst() {
        val a = PaywallPack("a", "A", 500, 590.0, ""); val b = PaywallPack("b", "B", 2100, 2360.0, "")
        val o = OnboardingOffer("welcome", "Welcome", 50, 50, 100, 59.0)
        assertEquals("welcome", wallPick(o, listOf(a, b), "b")!!.key)
        assertEquals("b", wallPick(null, listOf(a, b), "b")!!.key)
        assertEquals("a", wallPick(null, listOf(a, b), null)!!.key)
        assertNull(wallPick(null, emptyList(), null))
    }

    private val walls = parseWalls(moshi.fromJson("""{"projects":{"title":"Projects","lines":["Lead line","Row one","Row two"],"info":"Longer.","cta":"Subscribe","state":"none"},
        "registry":{"title":"Registry","lines":["Lead"],"info":"","cta":"Subscribe","state":"requested"},"bogus":{"lines":["x"]}}"""))

    @Test fun clientWallsParse() {
        assertEquals(setOf("projects", "registry"), walls.keys)
        val p = walls["projects"]!!
        assertEquals(listOf("Lead line", "Row one", "Row two"), p.lines); assertEquals("Subscribe", p.cta); assertFalse(p.requested)
        assertTrue(walls["registry"]!!.requested)
        assertTrue(parseWalls(null).isEmpty()); assertTrue(parseWalls(emptyMap<String, Any?>()).isEmpty())
    }

    @Test fun cardStateMatrix() {
        val on = setOf("litigation", "projects", "registry")
        assertEquals(EntranceState.Active, entranceState("projects", listOf("projects"), on, walls))
        assertEquals(EntranceState.Wall, entranceState("projects", listOf("projects"), setOf("litigation"), walls))
        assertEquals(EntranceState.Wall, entranceState("registry", emptyList(), on, walls))
        // an old server sends no walls: inactive, as before
        assertEquals(EntranceState.Inactive, entranceState("projects", emptyList(), on, emptyMap<String, WorkspaceWall>()))
        assertEquals(EntranceState.Inactive, entranceState("litigation", emptyList(), on, walls))
    }

    @Test fun subscribeReplyState() {
        assertEquals("requested", subscribeState(mapOf("status" to true, "data" to mapOf("state" to "requested"))))
        assertNull(subscribeState(mapOf("status" to true)))
    }
}
