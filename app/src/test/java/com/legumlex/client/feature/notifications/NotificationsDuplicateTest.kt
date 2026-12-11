package com.legumlex.client.feature.notifications

import com.legumlex.client.data.api.ApiService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

/** REQ-097: the server repeats announcement 26 (dismissed twice); the feed shows it once. */
class NotificationsDuplicateTest {
    @Test fun repeatedAnnouncementIdIsShownOnce() {
        val row = mapOf("id" to 26, "title" to "Notice", "type" to "general", "created_at" to "2026-12-01 10:00:00", "is_read" to false)
        val body = mapOf("status" to true, "data" to listOf(row, row, row + ("id" to 27)))
        val api = Proxy.newProxyInstance(ApiService::class.java.classLoader, arrayOf(ApiService::class.java)) { _, _, _ -> body } as ApiService
        val r = runBlocking { NotificationsRepository(api).load() }.getOrThrow()
        assertEquals(2, r.total)
    }
}
