package com.legumlex.client.feature.workspace

import okhttp3.ResponseBody.Companion.toResponseBody
import com.legumlex.client.feature.home.parseWorkspaces
import com.legumlex.client.feature.notifications.NotifType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-100: workspaces the platform switched off disappear from the app; an older server (no `available`) switches nothing off. */
class WorkspaceSwitchesTest {
    private val offered = listOf("litigation", "projects", "registry")

    @Test fun available_drops_the_switched_off() {
        val w = parseWorkspaces(mapOf("offered" to offered, "available" to listOf("litigation")))
        assertEquals(setOf("litigation"), w.offered)
        assertEquals(setOf("litigation"), w.available)
    }
    @Test fun absent_field_behaves_as_before() {
        val w = parseWorkspaces(mapOf("offered" to offered))
        assertEquals(offered.toSet(), w.offered)
        assertNull(w.available)
    }
    @Test fun gate_and_notices_follow_the_list() {
        val av = setOf("litigation")
        assertFalse(WorkspaceSwitches.on("projects", av)); assertTrue(WorkspaceSwitches.on("litigation", av))
        assertTrue(WorkspaceSwitches.on("registry", null))
        assertFalse(WorkspaceSwitches.shows(NotifType.PROJECT, av)); assertFalse(WorkspaceSwitches.shows(NotifType.TASK, av))
        assertTrue(WorkspaceSwitches.shows(NotifType.HEARING, av)); assertTrue(WorkspaceSwitches.shows(NotifType.PROJECT, null))
    }

    @Test fun a_403_is_a_refusal_not_a_crash() {
        val e = retrofit2.HttpException(retrofit2.Response.error<Any>(403, "".toResponseBody(null)))
        assertTrue(com.legumlex.client.feature.projects.isForbidden(e))
        assertFalse(com.legumlex.client.feature.projects.isForbidden(IllegalStateException()))
    }

    @Test fun tile_keys_match_the_servers_list() {
        val av = setOf("litigation")
        val shown = com.legumlex.client.ui.components.Workspace.entries.filter { it != com.legumlex.client.ui.components.Workspace.Consult }
            .filter { WorkspaceSwitches.on(it.name.lowercase(), av) }
        assertEquals(listOf(com.legumlex.client.ui.components.Workspace.Litigation), shown)
        assertTrue(WorkspaceSwitches.on("registry", null))
    }
}
