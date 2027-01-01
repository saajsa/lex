@file:Suppress("DEPRECATION")

package com.legumlex.client

import android.test.AndroidTestCase
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.data.team.AssociateStore
import java.io.File
import kotlinx.coroutines.runBlocking

/**
 * review-098: signing in as another person leaves nothing of the junior or clerk before.
 * It writes the app's own stores, so run it on an emulator only, never a phone in use:
 * adb -s emulator-5554 shell am instrument -w -e class com.legumlex.client.TokenStoreTest com.legumlex.client.test/android.test.InstrumentationTestRunner
 * (with the class named: unnamed, the runner scans the whole app and the process misses its start time).
 */
class TokenStoreTest : AndroidTestCase() {
    fun testAContactSignInEndsTheAssociates() = runBlocking {
        val app = context.applicationContext
        val board = File(app.cacheDir, "board/w1").apply { mkdirs() }
        val kept = File(board, "case_1.json").apply { writeText("{}") }
        AssociateStore(app).save("associate-jwt")

        TokenStore(app).save("contact-jwt", "1", "1")

        assertNull(AssociateStore(app).read())
        assertFalse(kept.exists())
        assertEquals("contact-jwt", TokenStore(app).read())
        TokenStore(app).clear()
    }
}
