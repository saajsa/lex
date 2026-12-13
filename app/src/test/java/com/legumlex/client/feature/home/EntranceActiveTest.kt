package com.legumlex.client.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** REQ-100 A4: the matrix of available x offered. */
class EntranceActiveTest {
    private val on = setOf("litigation", "projects", "registry")

    @Test fun matrix() {
        // (offered, available) -> active
        assertEquals(true, entranceActive("projects", listOf("projects"), on))
        assertEquals(false, entranceActive("projects", listOf("litigation"), on))          // on, not offered
        assertEquals(false, entranceActive("projects", listOf("projects"), setOf("litigation")))  // offered, switched off
        assertEquals(false, entranceActive("projects", emptyList(), setOf("litigation")))   // neither
    }

    @Test fun olderServerWithoutAvailableLetsOfferedDecide() {
        assertEquals(true, entranceActive("registry", listOf("registry"), null))
        assertEquals(false, entranceActive("registry", emptyList(), null))
    }
}
