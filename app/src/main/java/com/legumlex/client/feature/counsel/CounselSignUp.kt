package com.legumlex.client.feature.counsel

import android.app.Application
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
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.feature.lead.OnbDoc
import com.legumlex.client.feature.lead.s
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where the sign up sends the app once it is over. */
enum class CounselDone { Home, AddCounsel }

/**
 * REQ-158: counsel sign up's state. It survives rotation in the ViewModel and process death through the saved bundle,
 * which holds only what was typed: never the PAN, a code or a document. The draft itself is the server's.
 */
class CounselSignUp(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    internal var repo: CounselApi = CounselRepository(app)
    internal var certs: VerifyApi = VerifyRepository(app)
    private val auth = AuthRepository(ApiClient.get(app), TokenStore(app), app.cacheDir)
    private val back = saved.get<Bundle>("counsel")

    var screen by mutableStateOf(CounselScreen.valueOf(back?.getString("screen") ?: CounselScreen.Intro.name)); private set
    /** What is typed (and what the server prefills): the review's field names. */
    val f = mutableStateMapOf<String, String>().apply { back?.getBundle("f")?.let { b -> b.keySet().forEach { put(it, b.getString(it).orEmpty()) } } }
    var terms by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf("")
    /** A line in gold rather than an error: the server's notice. */
    var note by mutableStateOf(""); private set
    var triage by mutableStateOf<CounselTriage?>(null); private set
    var standing by mutableStateOf<CounselStanding?>(null)
        private set
    val opens get() = standing?.opens?.ifBlank { null } ?: triage?.standing?.opens.orEmpty()
    var review by mutableStateOf<CounselReview?>(null); private set
    var hit by mutableStateOf<RollMatch?>(null); private set
    var choice = back?.getString("choice").orEmpty(); private set
    var said by mutableStateOf(back?.getString("said").orEmpty()); private set
    /** A refusal of the last submit that has its own way on. */
    var way by mutableStateOf(RefusalWay.None); private set
    var done by mutableStateOf<CounselDone?>(null); private set

    // The mobile's code.
    var codes by mutableStateOf(true); private set
    var verified by mutableStateOf<String?>(null); private set
    var sentTo by mutableStateOf(back?.getString("to").orEmpty()); private set
    var resendIn by mutableStateOf(0); private set
    var smsIn by mutableStateOf(0); private set
    var code by mutableStateOf("")

    // Verify Your Account.
    var cert by mutableStateOf<Verification?>(null); private set
    var doc by mutableStateOf<OnbDoc?>(null); private set
    var progress by mutableStateOf<Float?>(null); private set

    /** The workspace is open: the account is the person's own, and the earlier steps are over. */
    val opened get() = screen in setOf(CounselScreen.Welcome, CounselScreen.Verify, CounselScreen.Sent, CounselScreen.Client)
    private var mine = back?.getBoolean("mine") == true
    private var addCounsel = back?.getBoolean("add") == true

    init {
        saved.setSavedStateProvider("counsel") {
            Bundle().apply {
                putString("screen", screen.name); putString("choice", choice); putString("said", said); putString("to", sentTo)
                putBoolean("mine", mine); putBoolean("add", addCounsel)
                putBundle("f", Bundle().apply { f.forEach { (k, v) -> if (k != "pan_number") putString(k, v) } })
            }
        }
        viewModelScope.launch {
            while (true) { delay(1000); if (resendIn > 0) resendIn--; if (smsIn in 1 until Int.MAX_VALUE) smsIn-- }
        }
        // Back from process death: what the server holds is asked for again.
        if (screen in setOf(CounselScreen.Enrol, CounselScreen.Practice, CounselScreen.Mobile, CounselScreen.Code, CounselScreen.Confirm)) load()
        if (screen == CounselScreen.Verify) loadCert()
    }

    /** A fresh start from the window's Sign Up. */
    fun reset() {
        screen = CounselScreen.Intro; f.clear(); terms = false; error = ""; note = ""; triage = null; standing = null; review = null; hit = null
        choice = ""; said = ""; way = RefusalWay.None; done = null; verified = null; sentTo = ""; code = ""; cert = null; doc = null; mine = false; addCounsel = false
    }

    private fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""; note = ""
        viewModelScope.launch { try { work() } finally { busy = false } }
    }

    /** A refusal's words; a sign-in the server ended goes back to Google. */
    private suspend fun said(e: Throwable) {
        if ((e as? CounselRefused)?.http == 401) { auth.forget(); mine = false; triage = null; screen = CounselScreen.Intro }
        error = e.message.orEmpty()
    }

    fun go(to: CounselScreen) {
        if (busy) return
        error = ""; note = ""; way = RefusalWay.None; code = ""
        screen = to
    }

    /** One step back; false: the sign up is left (see [leave]). */
    fun back(): Boolean {
        if (busy) return true
        go(counselBack(screen) ?: return false)
        return true
    }

    /** The sign up is closed or backed out of: a sign-in made here is put away (the draft stays on the server). */
    fun leave(): kotlinx.coroutines.Job? {
        if (opened) { done = if (addCounsel) CounselDone.AddCounsel else CounselDone.Home; return null }
        val put = mine; mine = false
        return if (put) viewModelScope.launch { auth.forget() } else null
    }

    // ── the first screen ──

    /** The sign-in was made by the window for this sign up: leaving puts it away. */
    fun adopt() { mine = true }

    /** A lead already signed in: straight to "who is this?". */
    fun carryOn() = run { check() }

    /** REQ-177 D1: the Google account is a junior's or clerk's: the window takes them on. */
    var elsewhere by mutableStateOf<LoginResult?>(null)

    fun onGoogle(token: String) = run {
        auth.signInWithGoogle(token, "counsel", own = true).onSuccess { r ->
            if (r.door is Door.Associate || r.door is Door.Choose) elsewhere = r
            else if (r.lead) { mine = true; check() }
            else {
                // A client: the Counsel workspace is added to that account where it may be (the list decides).
                val ws = com.legumlex.client.feature.workspace.WorkspaceRepository(getApplication()).state().getOrNull()?.workspaces
                if (com.legumlex.client.feature.workspace.doorClientNext(ws, null) == com.legumlex.client.feature.workspace.DoorNext.AddCounsel) { addCounsel = true; done = CounselDone.AddCounsel }
                else screen = CounselScreen.Client
            }
        }.onFailure { error = it.message.orEmpty() }
    }

    private suspend fun check() {
        repo.triage().onSuccess { t ->
            triage = t
            // A draft already begun is carried on, as the web's door does; begin would start it over.
            if (t.outcome == "new") { if (t.standing.started) loadAll(CounselScreen.Enrol) else begin() } else if (introWay(t.outcome) != IntroWay.Resubmit) refuse(t.outcome)
        }.onFailure { said(it) }
    }

    /** An outcome that cannot start: the words stay, a sign-in made here does not. */
    private suspend fun refuse(outcome: String) {
        if (mine && introWay(outcome) != IntroWay.ClientFirst) { mine = false; auth.forget() }
    }

    /** Fix And Resubmit. */
    fun resubmit() = run { begin() }

    private suspend fun begin() {
        repo.begin().onSuccess { standing = it; loadAll(CounselScreen.Enrol) }.onFailure { e ->
            val o = outcomeOf(e)
            if (o == null) said(e) else { triage = CounselTriage(o, e.message.orEmpty(), "", standingOfCounsel(emptyMap())); refuse(o) }
        }
    }

    // ── the draft ──

    private fun load() = run { loadAll(null) }

    /** The standing and the review; what is already typed stays. */
    private suspend fun loadAll(then: CounselScreen?) {
        repo.triage().onSuccess { t ->
            triage = t; standing = t.standing; codes = t.standing.codes
            verified = t.standing.verified
            repo.review().onSuccess { r ->
                review = r
                fun fill(k: String, v: String) { if (f[k].isNullOrEmpty()) f[k] = v }
                if (f["enrol_code"].isNullOrEmpty() && f["enrol_number"].isNullOrEmpty()) enrolFill(f, r.enrolment, r.stateBar)
                fill("full_name", r.fullName); fill("state_bar_council", r.stateBar); fill("state", r.state); fill("district", r.district); fill("pan_number", r.pan)
                if (then != null) screen = then
            }.onFailure { said(it) }
        }.onFailure { said(it) }
    }

    /** Use another Google account: this one's draft is kept, its sign-in put away. */
    fun otherAccount() = run { auth.forget(); reset() }

    /** A number edited by hand: nothing of the last lookup stays. */
    fun numberChanged() {
        if (hit != null && review?.nameLocked != true) { f["full_name"] = ""; f["state"] = ""; f["district"] = "" }
        hit = null; choice = ""; said = ""; f["station"] = ""; error = ""
    }

    /** Find me / Yes, this is me. */
    fun enrolNext() {
        val r = review ?: return run { loadAll(null) }
        hit?.let { rollFill(f, it, r.nameLocked); choice = "yes"; said = "Filled from the Bar Council list."; go(CounselScreen.Practice); return }
        if (r.numberLocked) return go(CounselScreen.Practice)
        val p = enrolProblem(f)
        if (p.isNotEmpty()) { error = p; return }
        run {
            choice = ""
            repo.roll(enrolFields(f, false, "")).onSuccess { a ->
                val s = rollStep(a); hit = s.hit; choice = s.choice; said = s.said
                if (s.hit == null) screen = CounselScreen.Practice
            }.onFailure { e ->
                // The list is a convenience: only a number it cannot read stops here.
                if ((e as? CounselRefused)?.code == "bad_number" || (e as? CounselRefused)?.http == 401) said(e) else { said = e.message.orEmpty(); screen = CounselScreen.Practice }
            }
        }
    }

    fun notMe() { hit = null; choice = "not_me"; said = ""; go(CounselScreen.Practice) }

    fun savePractice() {
        val r = review ?: return run { loadAll(null) }
        val state = f["state"].orEmpty()
        val p = when {
            f["full_name"].isNullOrBlank() -> "Your full name is needed."
            state.isBlank() -> "Choose the state you practise in."
            else -> panProblem(f["pan_number"].orEmpty())
        }
        if (p.isNotEmpty()) { error = p; return }
        run {
            val district = districtFor(r, state, f["district"].orEmpty())
            repo.saveReview(mapOf("full_name" to f["full_name"].orEmpty(), "state" to state) + enrolFields(f, r.numberLocked, choice) + panField(f) +
                (if (district.isNotBlank()) mapOf("district" to district) else emptyMap())).onSuccess { standing = it.copy(opens = it.opens.ifBlank { opens }); codes = it.codes; screen = CounselScreen.Mobile }
                .onFailure { e -> if ((e as? CounselRefused)?.field == "enrollment_number") screen = CounselScreen.Enrol; said(e) }
        }
    }

    // ── the mobile ──

    private fun digits() = f["phonenumber"].orEmpty().filter { it.isDigit() }.takeLast(10)

    fun sendCode() {
        if (digits().length != 10) { error = "Enter your 10-digit mobile number."; return }
        run { request() }
    }

    private suspend fun request() {
        repo.phone("request", mapOf("number" to digits())).onSuccess { d ->
            if (d["ok"] != true) { error = d["error"].s(); return@onSuccess }
            sentTo = d["to"].s(); code = ""
            resendIn = (d["resend_in"] as? Number)?.toInt() ?: 60; smsIn = (d["sms_in"] as? Number)?.toInt() ?: 30
            screen = CounselScreen.Code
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
                verified = (d["number"] as? String) ?: ("+91" + digits()); code = ""; screen = CounselScreen.Confirm
            }.onFailure { e -> code = ""; if ((e as? CounselRefused)?.restart == true) screen = CounselScreen.Mobile; said(e) }
        }
    }

    fun changeNumber() { verified = null; go(CounselScreen.Mobile) }

    // ── confirm and open ──

    fun submit() {
        if (!terms) return
        val number = verified?.filter { it.isDigit() }?.takeLast(10) ?: return go(CounselScreen.Mobile)
        run {
            way = RefusalWay.None
            repo.submit(number).onSuccess { o ->
                // The workspace is open: the lead's sign-in gives way to the account's.
                auth.switchedTo(o.token, o.clientId, o.contactId); mine = false; screen = CounselScreen.Welcome
            }.onFailure { e ->
                val r = e as? CounselRefused
                refusedScreen(r?.code.orEmpty(), r?.field.orEmpty())?.let { if (r?.field == "phone_verify") verified = null; screen = it }
                way = refusalWay(e)
                said(e)
            }
        }
    }

    /** The way on a refusal named: the lead's own account opening, keeping their sign-in. */
    fun keepSignIn() { mine = false }

    // ── Verify Your Account ──

    fun verifyNow() { go(CounselScreen.Verify); loadCert() }

    private fun loadCert() = run {
        certs.state().onSuccess { v -> if (v == null || v.state == STATE_VERIFIED) done = CounselDone.Home else cert = v }.onFailure { said(it) }
    }

    fun upload(uri: Uri) = run {
        doc = null; progress = 0f
        certs.upload(uri) { progress = it }.onSuccess { (d, n) -> doc = d; note = n }.onFailure { said(it) }
        progress = null
    }

    fun removeCert() = run {
        certs.remove().onSuccess { cert = it ?: cert; doc = null; BoardHub.setNotice(noticeFor(it)) }.onFailure { said(it) }
    }

    fun send() {
        val pan = f["pan_number"].orEmpty().trim().uppercase().takeIf { cert?.pan != true }.orEmpty()
        val p = panProblem(pan)
        if (p.isNotEmpty()) { error = p; return }
        run {
            certs.send(pan.ifBlank { null }).onSuccess { v -> BoardHub.setNotice(noticeFor(v)); doc = null; if (v?.state != STATE_UNVERIFIED) screen = CounselScreen.Sent else cert = v }
                .onFailure { said(it) }
        }
    }

    /** Signed in and on the way out (also: the existing client's Continue). */
    fun home() { done = if (addCounsel) CounselDone.AddCounsel else CounselDone.Home }

    /** The role the sign-in left: a lead's stays when they came from their own app. */
    val lead get() = SessionRole.isLead
}
