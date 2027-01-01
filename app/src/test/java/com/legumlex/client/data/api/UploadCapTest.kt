package com.legumlex.client.data.api

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UploadCapTest {
    @Test fun aFileOverTheLimitIsNotHeld() {
        val file = ByteArray(200_000) { it.toByte() }
        assertArrayEquals(file, readCapped(file.inputStream(), file.size))
        assertNull(readCapped(file.inputStream(), file.size - 1))
    }
}
