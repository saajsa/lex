package com.legumlex.client.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class UniqueKeysTest {
    @Test fun repeatedIdsGetDistinctKeys() {
        val keys = uniqueKeys(listOf("26", "7", "26", "26")) { it }
        assertEquals(4, keys.toSet().size)
        assertEquals(listOf<Any>("26", "7", "26#2", "26#3"), keys)
    }

    @Test fun uniqueIdsKeepTheirOwnKey() {
        assertEquals(listOf<Any>(1, 2, 3), uniqueKeys(listOf(1, 2, 3)) { it })
    }
}
