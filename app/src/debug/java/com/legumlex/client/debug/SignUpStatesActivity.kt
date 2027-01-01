package com.legumlex.client.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.legumlex.client.feature.auth.Entry
import com.legumlex.client.feature.auth.EntryHeaderButton
import com.legumlex.client.feature.auth.EntryShell
import com.legumlex.client.feature.auth.Lines
import com.legumlex.client.feature.auth.Side
import com.legumlex.client.feature.auth.StripLink
import com.legumlex.client.feature.counsel.CounselApi
import com.legumlex.client.feature.counsel.CounselIntroPage
import com.legumlex.client.feature.counsel.CounselOpened
import com.legumlex.client.feature.counsel.CounselRefused
import com.legumlex.client.feature.counsel.CounselRoom
import com.legumlex.client.feature.counsel.CounselScreen
import com.legumlex.client.feature.counsel.CounselSignUp
import com.legumlex.client.feature.counsel.CounselStanding
import com.legumlex.client.feature.counsel.CounselTriage
import com.legumlex.client.feature.counsel.RollAnswer
import com.legumlex.client.feature.counsel.Verification
import com.legumlex.client.feature.counsel.VerifyApi
import com.legumlex.client.data.auth.SessionRole
import com.legumlex.client.feature.lead.OnbDoc
import com.legumlex.client.feature.lead.OnbStanding
import com.legumlex.client.feature.signup.ClientApi
import com.legumlex.client.feature.signup.ClientIntroPage
import com.legumlex.client.feature.signup.ClientReview
import com.legumlex.client.feature.signup.ClientRoom
import com.legumlex.client.feature.signup.ClientScreen
import com.legumlex.client.feature.signup.ClientSignUp
import com.legumlex.client.feature.signup.reviewOfClient
import com.legumlex.client.feature.counsel.offlineMessage
import com.legumlex.client.feature.counsel.reviewOf
import com.legumlex.client.feature.counsel.standingOfCounsel
import com.legumlex.client.ui.theme.LegumLexTheme
import kotlinx.coroutines.flow.first

/**
 * `adb shell am start -n com.legumlex.client/.debug.SignUpStatesActivity --es state rejected`
 * Counsel: rejected, pending, counsel, client, client_first, staff, company, closed, expired, too_many, offline, offline_step, verify, verify_reading, verify_read.
 * Counsel screens: at_Enrol ... at_Sent.
 * Client: c_intro, c_closed, c_who, c_biz, c_docs, c_reading, c_read, c_problem, c_back (sent back), c_details, c_details_biz, c_details_nri, c_address,
 * c_address_nri, c_mobile, c_mobile_nri, c_codes_off, c_code, c_expired, c_too_many, c_offline, c_confirm, c_sent, c_again, c_waiting.
 */
class SignUpStatesActivity : ComponentActivity() {
    private val vm: CounselSignUp by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val state = intent.getStringExtra("state").orEmpty()
        if (state.startsWith("c_")) return client(state.removePrefix("c_"))
        vm.repo = FakeCounsel(state)
        vm.certs = FakeCerts(state)
        setContent {
            LegumLexTheme(dark = false) {
                LaunchedEffect(Unit) { if (vm.triage == null && state != "closed") drive(state) }
                Box(Modifier.fillMaxSize().background(Entry.Paper)) {
                    EntryShell(
                        side = Side.Counsel, onSide = {},
                        header = { EntryHeaderButton("Close", Lines.close(Entry.Paper), filled = false) { finish() } },
                        strip = { if (vm.screen == CounselScreen.Verify) StripLink("Not now? ", "Later") {} else StripLink("Registered? ", "Sign in") {} },
                    ) { metrics ->
                        if (vm.screen == CounselScreen.Intro) CounselIntroPage(vm, metrics, true, closed = state == "closed", lead = false, waiting = false,
                            extra = null, onGoogle = {}, onSignIn = {}, onClientAccount = {}, onJoin = null)
                        else CounselRoom(vm, onBack = { vm.back() }, onSignIn = {}, onClientAccount = {})
                    }
                }
            }
        }
    }

    private val cvm: ClientSignUp by viewModels()

    private fun client(state: String) {
        cvm.repo = FakeClient(state)
        cvm.closed = state == "closed"
        setContent {
            LegumLexTheme(dark = false) {
                LaunchedEffect(Unit) { if (cvm.screen == ClientScreen.Intro && state != "intro" && state != "closed") driveClient(state) }
                Box(Modifier.fillMaxSize().background(Entry.Paper)) {
                    EntryShell(
                        side = Side.Client, onSide = {},
                        header = { EntryHeaderButton("Close", Lines.close(Entry.Paper), filled = false) { finish() } },
                        strip = { if (!cvm.over) StripLink("Registered? ", "Sign in") {} },
                    ) { metrics ->
                        if (cvm.screen == ClientScreen.Intro) ClientIntroPage(cvm, metrics, true, lead = false, waiting = false, extra = null, onGoogle = {})
                        else ClientRoom(cvm, onBack = { cvm.back() })
                    }
                }
            }
        }
    }

    private suspend fun idle() = snapshotFlow { cvm.busy }.first { !it }

    private suspend fun driveClient(state: String) {
        SessionRole.set("lead", if (state == "back" || state == "again") "rejected" else "lead")
        cvm.carryOn(); idle()
        when (state) {
            "biz" -> cvm.pick("pvt_ltd")
            "read" -> cvm.go(ClientScreen.Docs)
            "reading" -> cvm.upload("aadhaar", android.net.Uri.EMPTY)
            "mobile", "mobile_nri", "codes_off" -> cvm.go(ClientScreen.Mobile)
            "address", "address_nri" -> cvm.go(ClientScreen.Address)
            "details", "details_biz", "details_nri" -> cvm.go(ClientScreen.Details)
            "code", "expired", "too_many", "offline" -> {
                cvm.go(ClientScreen.Mobile)
                cvm.sendCode(); idle()
                if (state == "expired") { cvm.code = "000000"; cvm.confirmCode() }
            }
            "confirm", "sent", "again" -> {
                if (state != "again") { cvm.go(ClientScreen.Mobile); cvm.sendCode(); idle(); cvm.code = "123456"; cvm.confirmCode(); idle() }
                else cvm.go(ClientScreen.Confirm)
                if (state != "confirm") { cvm.terms = true; cvm.submit() }
            }
        }
    }

    private suspend fun settled() = snapshotFlow { vm.busy }.first { !it }

    private suspend fun drive(state: String) {
        if (state.startsWith("verify")) {
            vm.verifyNow(); settled()
            if (state != "verify") vm.upload(android.net.Uri.EMPTY)
            return
        }
        vm.carryOn(); settled()
        // at_Enrol, at_Practice, at_Mobile, at_Code, at_Confirm, at_Welcome, at_Sent: that screen with a made-up person filled in.
        if (state.startsWith("at_")) {
            val to = CounselScreen.valueOf(state.removePrefix("at_"))
            if (to == CounselScreen.Code) { vm.go(CounselScreen.Mobile); vm.f["phonenumber"] = "9000000000"; vm.sendCode(); settled(); return }
            if (to == CounselScreen.Confirm) {
                mapOf("enrol_code" to "PH", "enrol_number" to "1234", "enrol_year" to "2019", "state" to "Punjab").forEach { (k, v) -> vm.f[k] = v }
                vm.go(CounselScreen.Mobile); vm.f["phonenumber"] = "9000000000"; vm.sendCode(); settled(); vm.code = "123456"; vm.confirmCode(); settled()
            }
            vm.go(to); return
        }
        if (state !in setOf("expired", "too_many", "offline_step")) return
        vm.go(CounselScreen.Mobile)
        vm.f["phonenumber"] = "9000000000"
        if (state == "offline_step") return run { vm.sendCode() }
        vm.sendCode(); settled()
        if (state == "expired") { vm.code = "000000"; vm.confirmCode() }
    }
}

/** The server's answers for one state, in the server's own words. */
private class FakeCounsel(private val state: String) : CounselApi {
    private val none: CounselStanding get() = standingOfCounsel(mapOf("started" to true, "codes" to true))
    private fun no(message: String, code: String = "", restart: Boolean = false) = Result.failure<Nothing>(CounselRefused(code, "", message, restart = restart))

    override suspend fun triage(): Result<CounselTriage> {
        if (state == "offline") return no(offlineMessage())
        val (message, note) = when (state) {
            "rejected" -> "Your Counsel registration needs a correction. Replace what we asked for, check your details and send it again." to
                "The certificate you sent is cut off at the foot, so the enrolment date and the Bar Council's seal cannot be read. " +
                "Please send a clear copy of the whole page, both sides if the back carries an endorsement, and check that the name matches your PAN."
            "pending" -> "Your Counsel registration is with our reviewers. You can sign in and use your workspace while they check it." to ""
            "counsel" -> "You already have a Counsel account. Sign in." to ""
            "client" -> "This address already has an account with us. Sign in, then choose Add Counsel Workspace on your profile." to ""
            "client_first" -> "You already have matters with the firm. Open your client account first, then add the Counsel workspace to it." to ""
            "staff" -> "This address belongs to a member of the firm's staff. Staff use the staff app." to ""
            "company" -> "This address is on a company or firm account. The Counsel workspace is your own: register with your own email address." to ""
            else -> "" to ""
        }
        return Result.success(CounselTriage(if (message.isEmpty()) "new" else state, message, note, none))
    }

    override suspend fun begin() = Result.success(none)
    override suspend fun review() = Result.success(reviewOf(mapOf("full_name" to "Arjun Mehta", "states" to listOf("Punjab"))))
    override suspend fun saveReview(fields: Map<String, String>) = Result.success(none)
    override suspend fun roll(fields: Map<String, String>): Result<RollAnswer> = no(offlineMessage())
    override suspend fun phone(step: String, fields: Map<String, String>): Result<Map<String, Any?>> = when {
        state == "offline_step" -> no(offlineMessage())
        state == "too_many" -> no("Too many codes have been asked for in the last hour. Please try again later.")
        step == "verify" && state == "expired" -> no("That code has expired. Send A New Code.", restart = true)
        else -> Result.success(mapOf("ok" to true, "to" to "+91 90000 00000", "resend_in" to 60, "sms_in" to 30))
    }
    override suspend fun submit(phonenumber: String): Result<CounselOpened> = no("")
}

/** A certificate that reads well; "verify_reading" stays half way. */
private class FakeCerts(private val state: String) : VerifyApi {
    private val unverified = Verification("unverified", "Verify Your Account",
        "Add your Bar Council certificate and your PAN to verify your account and unlock paid actions.", certificate = false)

    override suspend fun state(): Result<Verification?> = Result.success(unverified)
    override suspend fun upload(uri: android.net.Uri, onProgress: (Float) -> Unit): Result<Pair<OnbDoc?, String>> {
        onProgress(.55f)
        if (state == "verify_reading") kotlinx.coroutines.awaitCancellation()
        return Result.success(OnbDoc("bar_council_id", "", "", true, true, false, "certificate.pdf", true, emptyList(), null) to "")
    }
    override suspend fun send(pan: String?): Result<Verification?> = Result.success(unverified.copy(state = "in_review"))
    override suspend fun remove(): Result<Verification?> = Result.success(unverified)
}

/** A made-up person's registration, as the server would answer each state. */
private class FakeClient(private val state: String) : ClientApi {
    private val kind = when (state) { "details_biz" -> "pvt_ltd"; "details_nri", "address_nri", "mobile_nri" -> "nri"; else -> "individual" }
    private val fresh = state in setOf("intro", "closed", "who", "biz")
    private val back = state == "back" || state == "again"
    private fun doc(type: String, label: String, required: Boolean = true, up: Boolean, problem: String? = null) =
        OnbDoc(type, label, "A clear copy.", required, up, back && up, null, true, emptyList(), problem)
    private fun documents(): List<OnbDoc> {
        val up = state !in setOf("docs", "reading", "problem")
        return when (kind) {
            "pvt_ltd" -> listOf(doc("pan", "Company PAN Card", up = up), doc("cin", "Certificate of Incorporation", up = up), doc("gst", "GST Certificate", false, up))
            "nri" -> listOf(doc("passport", "Passport", up = up), doc("pan", "PAN Card", up = up), doc("overseas_address", "Overseas Address Proof", up = up), doc("oci", "OCI or PIO Card", false, false))
            else -> listOf(doc("pan", "PAN Card", up = up || state != "docs"), doc("aadhaar", "Aadhaar Card", up = up, problem = null).let {
                if (state == "problem") doc("aadhaar", "Aadhaar Card", up = true, problem = "This does not look like an Aadhaar card. Please upload a clear copy of it.") else it })
        }
    }
    private fun now() = OnbStanding("meera@example.org", "",
        listOf("individual" to "Individual", "nri" to "NRI", "proprietorship" to "Sole Proprietorship", "partnership" to "Partnership Firm", "llp" to "LLP",
            "pvt_ltd" to "Private Limited", "pub_ltd" to "Public Limited", "trust" to "Trust or NGO", "company" to "Company"),
        if (fresh) null else kind, if (fresh) emptyList() else documents(), true, back,
        if (back) "The PAN copy is cut off at the edge. Please upload it again." else "",
        mapOf("individual" to listOf("PAN Card", "Aadhaar Card"), "pvt_ltd" to listOf("Company PAN Card", "Certificate of Incorporation")))

    override suspend fun leadStanding() = if (state == "waiting") "awaiting_approval" else "lead"
    override suspend fun standing(): Result<OnbStanding> = Result.success(now())
    override suspend fun begin(type: String) = Result.success(now())
    override suspend fun reopen() = Result.success(now())
    override suspend fun upload(type: String, uri: android.net.Uri, onProgress: (Float) -> Unit): Result<Pair<OnbStanding, String>> {
        onProgress(.55f); kotlinx.coroutines.awaitCancellation()
    }
    override suspend fun remove(type: String) = Result.success(now())
    override suspend fun review(): Result<ClientReview> = Result.success(reviewOfClient(mapOf(
        "entity_type" to kind, "given_name" to "Meera", "family_name" to "Kapoor", "pan_read" to "ABCDE1234F", "codes" to (state != "codes_off"),
        "details" to mapOf("company_name" to "Kapoor Industries", "name" to "Meera Kapoor", "firstname" to "Meera", "lastname" to "Kapoor",
            "aadhaar_number" to "XXXX XXXX 4821", "passport_number" to "••••07", "nationality" to "Indian", "gstin" to "03ABCDE1234F1Z5",
            "address" to if (kind == "nri") "14 Hill Road" else "Plot 12, Sector 70", "city" to if (kind == "nri") "Leeds" else "SAS Nagar", "state" to "Punjab",
            "pincode" to if (kind == "nri") "LS1 1AA" else "160071", "mobile" to if (kind == "nri") "+447700900123" else "+919000000000", "country_name" to "United Kingdom"),
        "sources" to mapOf("pan_number" to "PAN Card", "name" to "PAN Card", "company_name" to "Certificate of Incorporation", "passport_number" to "Passport", "gstin" to "GST Certificate"),
        "locked" to if (kind == "nri") listOf("pan_number", "name", "firstname", "lastname") else listOf("pan_number", "name", "firstname", "lastname", "company_name", "company", "gstin"),
        "countries" to listOf(mapOf("id" to 232.0, "name" to "United Kingdom"), mapOf("id" to 38.0, "name" to "Canada")),
        "phone" to mapOf("record_verified" to (state == "again")),
        "consent" to "I confirm these details are correct, that the documents are genuine and mine, and I agree to the firm and its service providers using them to verify my identity.",
    )))
    override suspend fun phone(step: String, fields: Map<String, String>): Result<Map<String, Any?>> {
        fun no(m: String, restart: Boolean = false) = Result.failure<Nothing>(CounselRefused("", "", m, restart = restart))
        return when {
            state == "offline" -> no(offlineMessage())
            state == "too_many" -> no("Too many codes have been asked for in the last hour. Please try again later.")
            step == "verify" && state == "expired" -> no("That code has expired. Send A New Code.", true)
            step == "verify" -> Result.success(mapOf("number" to "+919000000000"))
            else -> Result.success(mapOf("ok" to true, "to" to "+91 90000 00000", "resend_in" to 60, "sms_in" to 30))
        }
    }
    override suspend fun submit(fields: Map<String, String>) = Result.success(Unit)
}
