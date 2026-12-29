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
import com.legumlex.client.feature.lead.OnbDoc
import com.legumlex.client.feature.counsel.offlineMessage
import com.legumlex.client.feature.counsel.reviewOf
import com.legumlex.client.feature.counsel.standingOfCounsel
import com.legumlex.client.ui.theme.LegumLexTheme
import kotlinx.coroutines.flow.first

/**
 * `adb shell am start -n com.legumlex.client/.debug.CounselStatesActivity --es state rejected`
 * States: rejected, pending, counsel, client, client_first, staff, company, closed, expired, too_many, offline, offline_step, verify, verify_reading, verify_read.
 */
class CounselStatesActivity : ComponentActivity() {
    private val vm: CounselSignUp by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val state = intent.getStringExtra("state").orEmpty()
        vm.repo = FakeCounsel(state)
        vm.certs = FakeCerts(state)
        setContent {
            LegumLexTheme(dark = false) {
                LaunchedEffect(Unit) { if (vm.triage == null && state != "closed") drive(state) }
                Box(Modifier.fillMaxSize().background(Entry.Paper)) {
                    EntryShell(
                        side = Side.Counsel, onSide = {},
                        header = { EntryHeaderButton("Close", Lines.close(Entry.Paper), filled = false) { finish() } },
                        strip = { StripLink("Registered?", "Sign in") {} },
                    ) { metrics ->
                        if (vm.screen == CounselScreen.Intro) CounselIntroPage(vm, metrics, true, closed = state == "closed", lead = false, waiting = false,
                            extra = null, onGoogle = {}, onSignIn = {}, onClientAccount = {})
                        else CounselRoom(vm, onBack = { vm.back() }, onSignIn = {}, onClientAccount = {})
                    }
                }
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
        step == "verify" -> no("That code has expired. Send A New Code.", restart = true)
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
