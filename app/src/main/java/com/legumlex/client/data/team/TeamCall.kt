package com.legumlex.client.data.team

import com.legumlex.client.feature.board.map
import com.legumlex.client.feature.board.strOrNull
import com.legumlex.client.feature.consultations.apiError
import org.json.JSONObject

/**
 * A refusal of the team's routes: the envelope's `code` and `message` (a sentence ready to show), and `data.state` and `data.step`.
 * `http` is null when the server was not reached. Codes and what to do: reports/req177-api.md section 2.
 */
class TeamError(val http: Int?, val code: String?, val say: String, val state: String? = null, val step: String? = null) : Exception(say)

/** The envelope's `data`, or a [TeamError]. */
suspend fun teamCall(call: suspend () -> Map<String, Any?>): Result<Map<String, Any?>> = try {
    Result.success(call()["data"].map())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(teamError(e))
}

fun teamError(e: Throwable): TeamError {
    if (e is TeamError) return e
    val a = e.apiError()
    val d = runCatching { JSONObject(a.body).optJSONObject("data") }.getOrNull()
    val say = a.message ?: if (a.http == null) "The server could not be reached. Please check your connection and try again."
    else "The request could not be completed. Please try again."
    return TeamError(a.http, a.code, say, d?.optString("state")?.strOrNull(), d?.optString("step")?.strOrNull())
}

/** `board…` refusals that say this workspace is not open now (keep the token, go to Your Workspaces). */
fun isNotOpen(code: String?): Boolean = code == "not_open" || code?.startsWith("rest_") == true
