package com.legumlex.client.feature.board

import com.legumlex.client.data.api.ApiService
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.file.Files

/**
 * REQ-096 A5: a trial-only counsel's import refusal reaches the wizard untouched (the wizard reads its message with boardMessage,
 * which needs Android's JSON and so is not run here; importConfirm asks isOffline first, which needs it too, so only the preview is run).
 */
class ImportRefusalTest {
    private val body = """{"status":false,"code":"import_needs_purchase","message":"Import Opens With Your First Credit Pack"}"""

    private fun repo(): BoardRepository {
        val api = Proxy.newProxyInstance(ApiService::class.java.classLoader, arrayOf(ApiService::class.java)) { _, _, _ ->
            throw retrofit2.HttpException(retrofit2.Response.error<Any>(422, body.toResponseBody()))
        } as ApiService
        return BoardRepository(api, Files.createTempDirectory("board").toFile())
    }

    private fun check(e: Throwable?) {
        val h = e as retrofit2.HttpException
        assertEquals(422, h.code())
        assertTrue(h.response()!!.errorBody()!!.string().contains("Import Opens With Your First Credit Pack"))
    }

    @Test fun previewKeepsTheRefusal() = runBlocking {
        check(repo().importPreview(MultipartBody.Part.createFormData("file", "a.csv")).exceptionOrNull())
    }
}
