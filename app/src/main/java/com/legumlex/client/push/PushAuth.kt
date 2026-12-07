package com.legumlex.client.push

import com.pusher.pushnotifications.auth.TokenProvider
import kotlinx.coroutines.runBlocking

/** REQ-087 A2: the Beams token the server issues for this contact (GET v1/push/beams_token); the SDK reads the top-level `token`. */
internal fun beamsTokenFrom(r: Map<String, Any?>): String? =
    ((r["token"] as? String) ?: (r["data"] as? Map<*, *>)?.get("token") as? String)?.takeIf { it.isNotBlank() }

/**
 * Hands the SDK the token. A refusal (403 not_yours, 503 push_held or push_off) or an answer without a token throws, which the SDK reports
 * as a failed sign-in: nothing is shown to the person, and the contact's interest stays until a sign-in succeeds.
 */
class ApiTokenProvider(private val fetch: suspend (String) -> Map<String, Any?>) : TokenProvider {
    override fun fetchToken(userId: String): String =
        beamsTokenFrom(runBlocking { fetch(userId) }) ?: throw IllegalStateException("No push token was issued")
}

/** REQ-087 A4: a push is for another account of this phone when it names a contact other than the signed-in one. */
fun isForOtherAccount(data: Map<String, String>, signedContact: String?): Boolean {
    val to = data["contact_id"]?.takeIf { it.isNotBlank() } ?: return false
    val me = signedContact?.takeIf { it.isNotBlank() } ?: return false
    return to != me
}

/** REQ-087 A2: a safety net against the same alert arriving twice (interest and user both); remembers the last 50 alert ids of this process. */
object SeenAlerts {
    private val seen = LinkedHashSet<String>()
    @Synchronized fun firstTime(alertId: String?): Boolean {
        if (alertId.isNullOrBlank()) return true
        if (!seen.add(alertId)) return false
        if (seen.size > 50) seen.remove(seen.first())
        return true
    }
}

/** Opens the header's account switcher from outside it (a tap on a push for another account). */
object AccountSwitchRequest {
    private val _pending = kotlinx.coroutines.flow.MutableStateFlow(false)
    val pending: kotlinx.coroutines.flow.StateFlow<Boolean> = _pending
    fun ask() { _pending.value = true }
    fun consume() { _pending.value = false }
}

/** The extra a push for another account puts on its tap intent. */
const val EXTRA_OTHER_ACCOUNT = "other_account"
