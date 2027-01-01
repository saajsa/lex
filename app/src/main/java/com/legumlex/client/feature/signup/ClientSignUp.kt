package com.legumlex.client.feature.signup

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.AuthRepository
import com.legumlex.client.data.auth.Door
import com.legumlex.client.data.auth.LoginResult
import com.legumlex.client.data.auth.SessionRole
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.feature.counsel.CounselRefused
import com.legumlex.client.feature.counsel.counselRefusal
import com.legumlex.client.feature.counsel.documentParts
import com.legumlex.client.feature.lead.OnbStanding
import com.legumlex.client.feature.lead.s
import com.legumlex.client.feature.lead.standingOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the sign up asks of the server (lead/onboarding); a fake stands in for it in the debug states screen. */
interface ClientApi {
    /** The lead's standing with the firm: "client" (the account is open, the token now theirs), a lead status, or null when it could not be asked. */
    suspend fun leadStanding(): String?
    suspend fun standing(): Result<OnbStanding>
    suspend fun begin(type: String): Result<OnbStanding>
    suspend fun reopen(): Result<OnbStanding>
    suspend fun upload(type: String, uri: Uri, onProgress: (Float) -> Unit): Result<Pair<OnbStanding, String>>
    suspend fun remove(type: String): Result<OnbStanding>
    suspend fun review(): Result<ClientReview>
    suspend fun phone(step: String, fields: Map<String, String> = emptyMap()): Result<Map<String, Any?>>
    suspend fun submit(fields: Map<String, String>): Result<Unit>
}

@Suppress("UNCHECKED_CAST")
class ClientRepository(private val context: Context) : ClientApi {
    private val api = ApiClient.get(context)
    private val auth = AuthRepository(api, TokenStore(context), context.cacheDir)

    private suspend fun <T> ask(fallback: String, block: suspend () -> T): Result<T> = runCatching { block() }.recoverCatching { throw it.counselRefusal(fallback) }
    private fun data(r: Map<String, Any?>) = r["data"] as? Map<String, Any?> ?: emptyMap()

    // REQ-112: never cancelled (lead/me hands the client token over once).
    override suspend fun leadStanding() = withContext(NonCancellable) { auth.leadStanding() }
    override suspend fun standing() = ask("Your registration could not be loaded.") { standingOf(data(api.leadOnboarding())) }
    override suspend fun begin(type: String) = ask("That could not be started.") { standingOf(data(api.leadOnboardingBegin(type))) }
    override suspend fun reopen() = ask("Your registration could not be opened. Try again.") { standingOf(data(api.leadOnboardingReopen())) }
    override suspend fun upload(type: String, uri: Uri, onProgress: (Float) -> Unit) = ask("That file could not be uploaded. Please try again.") {
        val d = data(api.leadOnboardingDocument(documentParts(context, type, uri, onProgress)))
        standingOf(d["standing"] as Map<String, Any?>) to listOf(d["warning"].s(), d["notice"].s()).firstOrNull { it.isNotBlank() }.orEmpty()
    }
    override suspend fun remove(type: String) = ask("The document could not be removed. Try again.") { standingOf(data(api.leadOnboardingRemove(type))) }
    override suspend fun review() = ask("Your details could not be loaded.") { reviewOfClient(data(api.leadOnboardingReview())) }
    override suspend fun phone(step: String, fields: Map<String, String>) = ask("That did not go through. Please try again.") { data(api.leadOnboardingPhone(step, fields)) }
    override suspend fun submit(fields: Map<String, String>) = ask("Your registration could not be sent. Please try again.") {
        api.leadOnboardingSubmit(fields)
        TokenStore(context).saveLeadStatus("awaiting_approval")
    }
}

/** How the sign up ends: into the app (the lead's, or the client's), or over to the counsel sign up (the draft is a counsel's). */
enum class ClientDone { Home, Counsel }

/**
 * REQ-158: client sign up's state. It survives rotation in the ViewModel and process death through the saved bundle, which holds
 * only what was typed: never a PAN, Aadhaar, passport number, GSTIN, code, password or document. The draft itself is the server's.
 */
class ClientSignUp(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    internal var repo: ClientApi = ClientRepository(app)
    private val auth = AuthRepository(ApiClient.get(app), TokenStore(app), app.cacheDir)
    private val back = saved.get<Bundle>("client")

    var screen by mutableStateOf(ClientScreen.valueOf(back?.getString("screen") ?: ClientScreen.Intro.name)); private set
    val f = mutableStateMapOf<String, String>().apply { back?.getBundle("f")?.let { b -> b.keySet().forEach { put(it, b.getString(it).orEmpty()) } } }
    var terms by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf("")
    /** A line in gold rather than an error: the server's notice about a file, or the warning before documents are dropped. */
    var note by mutableStateOf(""); private set
    var standing by mutableStateOf<OnbStanding?>(null); private set
    var review by mutableStateOf<ClientReview?>(null); private set
    var kind by mutableStateOf(back?.getString("kind") ?: "individual"); private set
    private var warned = false
    var done by mutableStateOf<ClientDone?>(null); private set
    var again by mutableStateOf(back?.getBoolean("again") == true); private set
    private var email = back?.getString("email").orEmpty()
    val signedEmail get() = email

    var reading by mutableStateOf(""); private set
    var progress by mutableStateOf(0f); private set

    var verified by mutableStateOf<String?>(null); private set
    var sentTo by mutableStateOf(""); private set
    var resendIn by mutableStateOf(0); private set
    var smsIn by mutableStateOf(0); private set
    var code by mutableStateOf("")

    /** Signed in here (not before the window opened): leaving puts the sign-in away. */
    private var mine = back?.getBoolean("mine") == true
    /** The account is the person's own, or the registration is with the firm: the steps are over. */
    val over get() = screen in setOf(ClientScreen.Sent, ClientScreen.Waiting, ClientScreen.Existing)
    val reopened get() = standing?.reopened == true
    val keepMobile get() = keepsMobile(standing, review)

    init {
        saved.setSavedStateProvider("client") {
            Bundle().apply {
                putString("screen", screen.name); putString("kind", kind); putBoolean("mine", mine); putBoolean("again", again); putString("email", email)
                val locked = review?.locked.orEmpty()
                putBundle("f", Bundle().apply { f.forEach { (k, v) -> if (k == "phonenumber" || (k in TYPED && lockKey(k) !in locked)) putString(k, v) } })
            }
        }
        viewModelScope.launch {
            while (true) { delay(1000); if (resendIn > 0) resendIn--; if (smsIn in 1 until Int.MAX_VALUE) smsIn-- }
        }
        // Back from process death: what the server holds is asked for again.
        if (screen != ClientScreen.Intro && !over) run { load(screen) }
    }

    /** A fresh start from the window's Sign Up. */
    fun reset() {
        screen = ClientScreen.Intro; f.clear(); terms = false; error = ""; note = ""; standing = null; review = null; kind = "individual"; warned = false
        done = null; again = false; email = ""; reading = ""; verified = null; sentTo = ""; code = ""; mine = false
    }

    /** The window has taken [done]. */
    fun taken() { done = null }

    private fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""; note = ""
        viewModelScope.launch { try { work() } finally { busy = false } }
    }

    /** A refusal's words; a sign-in the server ended goes back to Google. */
    private suspend fun said(e: Throwable) {
        if ((e as? CounselRefused)?.http == 401) { auth.forget(); mine = false; screen = ClientScreen.Intro }
        error = e.message.orEmpty()
    }

    fun go(to: ClientScreen) {
        if (busy) return
        error = ""; note = ""; code = ""; warned = false
        screen = to
    }

    /** One step back; false: the sign up is left (see [leave]). */
    fun back(): Boolean {
        if (busy) return true
        go(clientBack(screen, reopened, keepMobile) ?: return false)
        return true
    }

    /** Closed or backed out of: a sign-in made here is put away (the draft stays on the server). */
    fun leave(fromLead: Boolean) {
        if (over) { done = ClientDone.Home; return }
        if (mine) { mine = false; viewModelScope.launch { auth.forget() } }
        // A lead who came here from inside the window (counsel's Open Your Client Account) goes on to their own app.
        else if (!fromLead && SessionRole.isLead) done = ClientDone.Home
    }

    // ── the first screen ──

    /** The sign-in was made by the window for this sign up: leaving puts it away. */
    fun adopt() { mine = true }

    /** A lead already signed in: straight to where their registration stands. */
    fun carryOn() = run { check() }

    /** REQ-177 D1: the Google account is a junior's or clerk's: the window takes them on. */
    var elsewhere by mutableStateOf<LoginResult?>(null)

    fun onGoogle(token: String) = run {
        auth.signInWithGoogle(token, "client").onSuccess { r ->
            if (r.door is Door.Associate || r.door is Door.Choose) elsewhere = r
            else if (r.lead) { mine = true; check() } else screen = ClientScreen.Existing
        }.onFailure { error = it.message.orEmpty() }
    }

    private suspend fun check() {
        when (repo.leadStanding()) {
            "client" -> { done = ClientDone.Home; return }
            "awaiting_approval" -> { screen = ClientScreen.Waiting; return }
        }
        val rejected = SessionRole.status.value == "rejected"
        var s = repo.standing().getOrElse { said(it); return }
        if (rejected && !s.reopened) s = repo.reopen().getOrElse { said(it); return }
        if (email.isNotEmpty() && s.email != email) { f.clear(); review = null }
        if (counselDraft(s)) { done = ClientDone.Counsel; return }
        if (s.problem.isNotBlank() && !s.reopened) { error = s.problem; if (mine) { mine = false; auth.forget() }; return }
        take(s)
        // Sign-up closed with nothing begun: the first screen says so.
        if (s.entityType == null && closedNow()) { screen = ClientScreen.Intro; return }
        load(null, s)
    }

    /** Set by the window from the server's config (google_config sign_up). */
    var closed by mutableStateOf(false)
    private fun closedNow() = closed

    private fun take(s: OnbStanding) {
        standing = s; email = s.email
        s.entityType?.let { kind = it }
    }

    /** The draft, and its readings once the documents are in; then the screen it goes on at. */
    private suspend fun load(left: ClientScreen?, had: OnbStanding? = null) {
        val s = had ?: repo.standing().getOrElse { said(it); return }
        take(s)
        var r: ClientReview? = null
        if (docsReady(s)) r = repo.review().getOrElse { said(it); return }
        r?.let(::adopt)
        screen = resumeScreen(s, r, f, left)
        if (screen == ClientScreen.Code) r?.pending?.let { sentTo = it.number; resendIn = it.resendIn; smsIn = it.smsIn }
    }

    private fun adopt(r: ClientReview) { review = r; verified = r.verified; fillFields(f, r) }

    /** Use another Google account: this one's draft is kept, its sign-in put away. */
    fun otherAccount() = run { auth.forget(); reset() }

    fun retry() = run { load(screen) }

    // ── the kind ──

    fun pick(t: String) { kind = t; warned = false; error = ""; note = "" }

    fun continueKind() {
        if (kind == standing?.entityType) return go(ClientScreen.Docs)
        if (docsRead(standing) > 0 && !warned) { warned = true; note = KIND_CHANGE; return }
        run {
            repo.begin(kind).onSuccess { take(it); review = null; f.clear(); screen = ClientScreen.Docs }.onFailure { said(it) }
        }
    }

    // ── the documents ──

    fun upload(type: String, uri: Uri) = run {
        reading = type; progress = 0f
        repo.upload(type, uri) { progress = it }.onSuccess { (s, n) -> take(s); review = null; note = n }.onFailure { said(it) }
        reading = ""
    }

    fun remove(type: String) = run { repo.remove(type).onSuccess { take(it); review = null }.onFailure { said(it) } }

    fun continueDocs() = run {
        val s = repo.standing().getOrElse { said(it); return@run }
        take(s)
        if (!docsReady(s)) return@run
        adopt(repo.review().getOrElse { said(it); return@run })
        screen = ClientScreen.Details
    }

    // ── details and address ──

    fun continueDetails() {
        val r = review ?: return retry()
        val p = detailsProblem(f, r.entityType, r.locked)
        if (p.isNotEmpty()) error = p else go(ClientScreen.Address)
    }

    fun continueAddress() {
        val r = review ?: return retry()
        val p = addressProblem(f, r.entityType, r.locked)
        if (p.isNotEmpty()) error = p else go(if (keepMobile) ClientScreen.Confirm else ClientScreen.Mobile)
    }

    // ── the mobile ──

    /** As the web sends it: an NRI's whole number as typed, else +91 and the ten digits. */
    private fun number() = f["phonenumber"].orEmpty().let { if (kind == "nri") it.trim() else "+91" + it.filter(Char::isDigit).takeLast(10) }

    fun sendCode() {
        val digits = f["phonenumber"].orEmpty().count(Char::isDigit)
        if (kind != "nri" && digits != 10) { error = "Enter your 10-digit mobile number."; return }
        if (kind == "nri" && digits < 7) { error = "Enter your mobile number with its country code."; return }
        run { request() }
    }

    private suspend fun request() {
        repo.phone("request", mapOf("number" to number())).onSuccess { d ->
            if (d["ok"] != true) { error = d["error"].s(); return@onSuccess }
            sentTo = d["to"].s(); code = ""
            resendIn = (d["resend_in"] as? Number)?.toInt() ?: 60; smsIn = (d["sms_in"] as? Number)?.toInt() ?: 30
            screen = ClientScreen.Code
        }.onFailure { said(it) }
    }

    fun newCode() = run { request() }

    fun sms() = run {
        repo.phone("sms").onSuccess { smsIn = Int.MAX_VALUE; note = it["message"].s().ifBlank { "The code is on its way by text message." } }.onFailure { said(it) }
    }

    fun confirmCode() {
        if (code.length != 6) { error = "Enter all 6 digits of the code."; return }
        run {
            repo.phone("verify", mapOf("code" to code)).onSuccess { d ->
                verified = (d["number"] as? String) ?: number(); code = ""; screen = ClientScreen.Confirm
            }.onFailure { e -> code = ""; if ((e as? CounselRefused)?.restart == true) screen = ClientScreen.Mobile; said(e) }
        }
    }

    fun changeNumber() { verified = null; go(ClientScreen.Mobile) }

    // ── confirm and send ──

    fun submit() {
        val r = review ?: return retry()
        if (!terms) return
        if (verified == null && !keepMobile) return go(ClientScreen.Mobile)
        run {
            val sentAgain = reopened
            repo.submit(submitFields(f, r.locked, verified, keepMobile)).onSuccess { again = sentAgain; screen = ClientScreen.Sent }.onFailure { e ->
                val x = e as? CounselRefused
                if (x?.code == "identity" || x?.code == "not_waiting") screen = ClientScreen.Intro
                else clientRefused(x?.field.orEmpty())?.let { if (x?.field == "phone_verify") verified = null; screen = it }
                said(e)
            }
        }
    }

    fun home() { done = ClientDone.Home }
}
