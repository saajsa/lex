package com.legumlex.client.data.auth

import com.legumlex.client.data.api.ApiService
import com.legumlex.client.feature.workspace.side
import com.legumlex.client.push.PushSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import retrofit2.HttpException
import java.io.File

/** cacheDir folders that hold a signed-in contact's documents. */
private val DocCacheDirs = setOf("docs", "ahc", "casedoc", "docreq", "noticedoc", "board")

// The customers_api sign-in endpoints (Google, email + password, a code to
// the verified mobile) + JWT persistence.
//
// The Credential Manager → Google ID token call happens in the LoginScreen
// (it needs an Activity context). This repo only handles the
// "got an ID token, now exchange it for a JWT" half.
class AuthRepository(
    private val api: ApiService,
    private val tokens: TokenStore,
    /** The app's cacheDir: the documents opened while signed in are kept there. */
    private val cacheDir: File? = null,
) {
    // REQ-183: [door] is the side of the sign-in page used (client | counsel).
    suspend fun signInWithGoogle(idToken: String, door: String? = null, own: Boolean = false): Result<LoginResult> =
        runAuth(door = door) { api.loginWithGoogle(idToken, own = "1".takeIf { own }, door = door) }

    /** REQ-116 A2, DEBUG BUILDS ONLY: a new test lead from a dev host, continued exactly as after a Google lead sign-in. */
    suspend fun signInDevLead(email: String, name: String): Result<LoginResult> {
        if (!com.legumlex.client.BuildConfig.DEBUG) return Result.failure(IllegalStateException("Not available."))
        return runAuth { api.devLeadSession(email.trim(), name.trim()) }
    }

    /** DEBUG BUILDS ONLY: a sample associate of the dev host, continued exactly as after a real associate sign-in. */
    suspend fun signInDevAssociate(person: Int): Result<LoginResult> {
        if (!com.legumlex.client.BuildConfig.DEBUG) return Result.failure(IllegalStateException("Not available."))
        return runAuth { api.devAssociateSession(person) }
    }

    suspend fun signInWithEmail(email: String, password: String, door: String? = null): Result<LoginResult> =
        runAuth(typedEmail = email, door = door) {
            api.login(email = email.trim(), password = password, door = door)
        }

    /** Sends a sign-in code to the mobile number; WhatsApp first. */
    suspend fun requestCode(number: String): Result<CodeSent> = runStep {
        val r = api.otpRequest(number.trim())
        CodeSent(
            ref         = r["ref"] as? String ?: error("Server returned no reference"),
            to          = r["to"] as? String ?: "",
            message     = r["message"] as? String ?: "",
            resendAfter = (r["resend_after"] as? Number)?.toInt() ?: 60,
        )
    }

    suspend fun codeStatus(ref: String): Result<CodeStatus> = runStep {
        val r = api.otpStatus(ref)
        CodeStatus(
            state    = r["state"] as? String ?: "expired",
            canSms   = r["can_sms"] == true,
            resendIn = (r["resend_in"] as? Number)?.toInt() ?: 0,
        )
    }

    /** "Send by SMS instead": the same code, by SMS. Returns the server's note. */
    suspend fun codeBySms(ref: String): Result<String> = runStep {
        api.otpSms(ref)["message"] as? String ?: "The code has been sent by SMS."
    }

    suspend fun signInWithCode(ref: String, code: String, door: String? = null): Result<LoginResult> =
        runAuth(door = door) { api.otpVerify(ref, code, door = door) }

    /** REQ-177 D1: the side chosen by somebody who is both; no second code. */
    suspend fun choose(ticket: String, to: String, door: String? = null): Result<LoginResult> = runAuth(door = door) { api.choose(ticket, to, door) }.map { it.copy(chosen = true) }

    /**
     * A lead's standing with the firm, asked at each launch: still a lead, a
     * registration with the firm for approval, or opened, in which case the
     * client token it returns replaces the lead's and the app becomes the
     * client's. Null if it could not be asked (offline): the app stays as it is.
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun leadStanding(): String? = runCatching {
        val d = api.leadMe()["data"] as? Map<String, Any?> ?: return null
        SessionRole.name.value = (d["name"] as? String).orEmpty()
        if (d["role"] == "client") {
            val c = d["client"] as? Map<String, Any?> ?: return null
            val jwt = c["token"] as? String ?: return null
            tokens.save(jwt, c["client_id"]?.toString(), c["contact_id"]?.toString(), role = "client")
            c["contact_id"]?.toString()?.toIntOrNull()?.let { PushSetup.registerContact(it) }
            "client"
        } else {
            val st = (d["status"] as? String).orEmpty().ifBlank { "lead" }
            SessionRole.reviewNote.value = (d["review_note"] as? String).orEmpty()
            SessionRole.canRegister.value = d["can_register"] != false
            tokens.saveLeadStatus(st)
            st
        }
    }.getOrNull()

    /** Signs out here and on the server (which revokes the token). */
    suspend fun signOut() {
        SessionEvents.leaving = tokens.read()
        // Best effort: offline, the token still goes from this device. A
        // lead's token is not a contact's: the server's logout is a client's.
        if (!SessionRole.isLead) withTimeoutOrNull(5_000) { runCatching { api.logout() } }
        forget()
    }

    /** Forgets the sign-in on this device only (the server already refused it). */
    suspend fun forget() {
        // Drop Beams interests before clearing local credentials so an
        // already-queued push doesn't fire after sign-out. Idempotent.
        PushSetup.clear()
        com.legumlex.client.feature.profile.ProfileHub.clear()
        com.legumlex.client.feature.notifications.NotificationHub.clear()
        com.legumlex.client.feature.home.ActionHub.clear()
        com.legumlex.client.feature.board.BoardHub.clear()
        com.legumlex.client.feature.workspace.WorkspaceSession.clear()
        tokens.clear()
        clearDocumentCache()
    }

    /**
     * Moved to another of the person's client accounts (v1/Accounts): the new
     * token replaces this one, the documents of the account left behind go,
     * and the phone stays registered for every account the person has used
     * here, so updates for all of them still arrive.
     */
    suspend fun switchedTo(jwt: String, clientId: Int, contactId: Int) {
        com.legumlex.client.feature.profile.ProfileHub.clear()
        com.legumlex.client.feature.notifications.NotificationHub.clear()
        com.legumlex.client.feature.home.ActionHub.clear()
        com.legumlex.client.feature.board.BoardHub.clear()
        com.legumlex.client.feature.workspace.WorkspaceSession.clear()
        clearDocumentCache()
        tokens.save(jwt, clientId.toString(), contactId.toString(), role = "client")
        // One device is one Beams user (REQ-087 A2): the old account's goes, the new one signs in.
        PushSetup.clear()
        PushSetup.registerContact(contactId)
    }

    // Legal documents opened in the app are cached as plain files; the next
    // person to sign in on this device must not find them.
    private suspend fun clearDocumentCache() {
        val root = cacheDir ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                root.listFiles()?.forEach { f ->
                    when {
                        f.isDirectory && f.name in DocCacheDirs -> f.deleteRecursively()
                        f.isFile && (f.name.startsWith("proj_") || f.name.startsWith("projfile_")) -> f.delete()
                    }
                }
            }
        }
    }

    // The OTP steps' error mapping: the server's message, and its error code
    // (e.g. "unverified" when the number may not sign in).
    private suspend fun <T> runStep(call: suspend () -> T): Result<T> =
        runCatching { call() }.recoverCatching { throw it.toSignInException() }

    // Single happy-path + error-mapping pipeline shared by both sign-in flows.
    // `typedEmail` is a fallback for the email/password endpoint which (unlike
    // /authentication/google) doesn't echo the email back in the response.
    private suspend fun runAuth(
        typedEmail: String? = null,
        door: String? = null,
        call: suspend () -> Map<String, Any?>,
    ): Result<LoginResult> = runCatching {
        val response = call()
        val data = response["data"] as? Map<*, *>
            ?: error("Server returned no data block")
        val kind = parseDoor(data)
        // Nothing is stored before the side is chosen.
        if (kind is Door.Choose) return@runCatching LoginResult("", "", null, kind)
        val jwt = data["token"] as? String
            ?: error("Server returned no token")
        if (kind is Door.Associate) {
            @Suppress("UNCHECKED_CAST")
            replacing(former = { forget() }) { tokens.saveAssociate(data as Map<String, Any?>) }
            return@runCatching LoginResult("", "", null, kind)
        }

        // A lead (no open client account) has no contact: role "lead".
        val role      = if (kind == Door.Lead) "lead" else "client"
        // A fresh sign-in: nothing from an earlier run carries over.
        com.legumlex.client.feature.workspace.WorkspaceSession.clear()
        @Suppress("UNCHECKED_CAST")
        if (role == "client") com.legumlex.client.feature.workspace.WorkspaceSession.signInData = data as? Map<String, Any?>
        val contactId = data["contact_id"]?.toString()
        tokens.save(
            jwt       = jwt,
            clientId  = data["client_id"]?.toString(),
            contactId = contactId,
            role      = role,
            status    = (data["status"] as? String).orEmpty(),
        )
        // REQ-183: the side the door decides is kept on this device until sign-out.
        @Suppress("UNCHECKED_CAST")
        if (role == "client") tokens.keepSide(com.legumlex.client.feature.workspace.sideAtSignIn(
            door, data["open"] as? String, (data["workspaces"] as? Map<String, Any?>)?.let { com.legumlex.client.feature.workspace.parseWorkspaceList(it) },
        ))
        // REQ-055: the demo host marks its sign-ins; the banner, Send Feedback and the error reporter follow it.
        val demo = data["demo"] == true
        tokens.saveDemo(demo, data["demo_note"] as? String)
        com.legumlex.client.feature.demo.ErrorReports.markHost(demo)

        // Subscribe this device to the contact's Beams interest so the
        // server can target pushes at the specific human, not the install.
        // Idempotent — Beams dedupes, safe on every login/me-refresh.
        if (role == "client") contactId?.toIntOrNull()?.let { PushSetup.registerContact(it) }
        else SessionRole.name.value = (data["name"] as? String).orEmpty()

        @Suppress("UNCHECKED_CAST")
        LoginResult(
            email   = (data["email"] as? String).orEmpty().ifBlank { typedEmail.orEmpty() },
            name    = data["name"]    as? String ?: "",
            picture = data["picture"] as? String,
            door    = kind,
            status  = (data["status"] as? String).orEmpty(),
        )
    }.recoverCatching { throw it.toSignInException() }

    // Surface HTTP errors with the server's message when available so the UI
    // can show something useful (e.g. "Invalid username or password") instead
    // of a generic "request failed".
    private fun Throwable.toSignInException(): SignInException = when (this) {
        is SignInException -> this
        is HttpException -> {
            val body = runCatching { JSONObject(response()?.errorBody()?.string().orEmpty()) }.getOrNull()
            val msg  = body?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "Sign-in failed (HTTP ${code()})"
            SignInException(msg, code = code(), error = body?.optString("error")?.takeIf { it.isNotBlank() }, cause = this)
        }
        is java.io.IOException -> SignInException("Network error. Please try again.", cause = this)
        else -> SignInException(message ?: "Network error", cause = this)
    }
}

data class LoginResult(
    val email: String,
    val name: String,
    val picture: String?,
    val door: Door = Door.Client,
    /** A lead's `status`. */
    val status: String = "",
    /** Came from the client-or-workspace choice: they have said where to go. */
    val chosen: Boolean = false,
) {
    /** Signed in as a lead: no client account, or one awaiting approval. */
    val lead: Boolean get() = door == Door.Lead
}

/** Where a sign-in's answer leads (`data.role`, reports/req177-api.md section 4). */
sealed interface Door {
    data object Client : Door
    data object Lead : Door
    /** A junior or clerk; [workspace] the one open workspace to land in, null for Your Workspaces. */
    data class Associate(val workspace: Int?, val confirmMobile: Boolean = false) : Door
    data class Choose(val ticket: String, val choices: List<DoorChoice>) : Door
}

/** [person] and [role] say whose card it is (two people may share a phone); each may be empty. */
data class DoorChoice(
    val to: String, val name: String, val say: String, val person: String = "", val role: String = "",
    /** REQ-184: what the cards show: the counsel's own workspace (`to: client`), or the offices (`to: workspace`). */
    val own: com.legumlex.client.data.team.Own? = null, val offices: List<com.legumlex.client.data.team.Workspace> = emptyList(),
)

fun parseDoor(data: Map<*, *>): Door = when (data["role"]) {
    "lead" -> Door.Lead
    "associate" -> (data["landing"] as? Map<*, *>).let { l -> Door.Associate((l?.get("client_id") as? Number)?.toInt()?.takeIf { l["to"] == "workspace" }, l?.get("to") == "confirm_mobile") }
    "choose" -> Door.Choose(
        data["ticket"] as? String ?: "",
        (data["choices"] as? List<*>).orEmpty().mapNotNull { c -> (c as? Map<*, *>)?.let { DoorChoice(it["to"] as? String ?: return@mapNotNull null, it["name"] as? String ?: "", it["say"] as? String ?: "", it["person"] as? String ?: "", it["role"] as? String ?: "",
            com.legumlex.client.data.team.parseOwn(it["own"]), (it["offices"] as? List<*>).orEmpty().mapNotNull { o -> @Suppress("UNCHECKED_CAST") (o as? Map<String, Any?>)?.let { m -> com.legumlex.client.data.team.parseWorkspace(m) } }) } },
    )
    else -> Door.Client
}

/** One phone is one person: the former one is forgotten first, so a kill between the two leaves nobody signed in. */
suspend fun replacing(former: suspend () -> Unit, store: suspend () -> Unit) { former(); store() }

/**
 * A failed `choose`: the sentence to sign in again with (the ticket is used or old, or the answer carried no token), or null when the
 * server was not reached and the card may be tapped again.
 */
fun signInAgain(e: Throwable): String? = when {
    e.cause is java.io.IOException -> null
    (e as? SignInException)?.code != null -> e.message
    else -> "Please sign in again."
}

data class CodeSent(
    val ref: String,
    val to: String,
    val message: String,
    val resendAfter: Int,
)

data class CodeStatus(
    val state: String,
    val canSms: Boolean,
    val resendIn: Int,
)

class SignInException(
    message: String,
    val code: Int? = null,
    val error: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)
