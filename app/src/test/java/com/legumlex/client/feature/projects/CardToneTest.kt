package com.legumlex.client.feature.projects

import org.junit.Assert.assertEquals
import org.junit.Test

class CardToneTest {
    @Test fun statusDecidesTheColour() {
        // API status 1..5: Not Started, In Progress, On Hold, Finished, Cancelled.
        assertEquals(
            listOf(CardTone.Plain, CardTone.Active, CardTone.Plain, CardTone.Finished, CardTone.Plain),
            (1..5).map { cardTone(ProjectStatus.from(it)) },
        )
    }
}
