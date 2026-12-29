package com.legumlex.client.feature.auth

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

internal val DeskYellow = Color(0xFFF5C518)
internal val BarBlack = Color(0xFF111110)   // the counsel bar's colour
internal val OffWhite = Color(0xFFF4F3EF)
internal val OrbInk = Color(0xFF151513)

internal fun localTenDigits(number: String): String = number.filter(Char::isDigit).let {
    when {
        it.length == 12 && it.startsWith("91") -> it.drop(2)
        it.length == 11 && it.startsWith("0")  -> it.drop(1)
        else -> it
    }
}.take(10)

/** Whether the number can be sent: ten digits for India, eight or more with a country code abroad. */
internal fun numberReady(abroad: Boolean, number: String): Boolean =
    if (abroad) number.count(Char::isDigit) >= 8 else number.length == 10

/** The debug-build test sign-ins (REQ-013): the test contact, and the two counsel accounts. */
enum class DebugSignIn(val label: String) {
    TestContact("Test Contact"), CounselWithCases("Counsel · With Cases"), CounselEmpty("Counsel · Empty"),
    /** Debug builds: a screen with every element the desk draws, for looking at both themes. */
    DeskSample("Desk Message Samples"),
}

/**
 * Which test sign-ins the Debug chip offers. None in a release build, whatever is configured; in a debug build each needs
 * its address (and the counsel ones their password), all from local.properties, never from source.
 */
internal fun debugSignIns(debug: Boolean, devEmail: String, advPassword: String, advEmail: String, advEmptyEmail: String): List<DebugSignIn> {
    if (!debug) return emptyList()
    return buildList {
        if (devEmail.isNotBlank()) add(DebugSignIn.TestContact)
        if (advPassword.isNotBlank() && advEmail.isNotBlank()) add(DebugSignIn.CounselWithCases)
        if (advPassword.isNotBlank() && advEmptyEmail.isNotBlank()) add(DebugSignIn.CounselEmpty)
    }
}

/** A seeded client persona for the Debug chip. Its password is never shown or logged: toString leaves it out. */
class DevAccount(val label: String, val email: String, val password: String) {
    override fun toString() = "DevAccount($label, $email)"
    override fun equals(other: Any?) = other is DevAccount && other.label == label && other.email == email && other.password == password
    override fun hashCode() = (label + email).hashCode()
}

/**
 * DEV_ACCOUNTS from local.properties: "label|email|password" entries separated by ";". An entry without all three parts, or whose
 * address has no "@", is skipped; the password is everything after the second "|", so it may itself hold a "|".
 */
internal fun parseDevAccounts(raw: String): List<DevAccount> = raw.split(';').mapNotNull { e ->
    val p = e.split('|', limit = 3).map { it.trim() }
    if (p.size == 3 && p[0].isNotEmpty() && '@' in p[1] && p[2].isNotEmpty()) DevAccount(p[0], p[1], p[2]) else null
}

/**
 * The personas in two groups, clients then counsel (a label with "(Counsel" is counsel). With only one kind there is no header;
 * with both, each group carries its header ("Clients", "Counsel"). Order within a group is as configured.
 */
internal fun devAccountGroups(accounts: List<DevAccount>): List<Pair<String?, List<DevAccount>>> {
    val (counsel, clients) = accounts.partition { it.label.contains("(Counsel", ignoreCase = true) }
    if (counsel.isEmpty() || clients.isEmpty()) return if (accounts.isEmpty()) emptyList() else listOf(null to accounts)
    return listOf("Clients" to clients, "Counsel" to counsel)
}

// --- Credential Manager / Google ID token retrieval ---

internal suspend fun requestGoogleIdToken(
    context:        Context,
    activity:       ComponentActivity,
    serverClientId: String,
    onToken:        (String) -> Unit,
    onError:        (String) -> Unit,
    onCancel:       () -> Unit,
) {
    val credentialManager = CredentialManager.create(context)

    val googleIdOption = GetGoogleIdOption.Builder()
        .setServerClientId(serverClientId)
        .setFilterByAuthorizedAccounts(false)
        .setAutoSelectEnabled(false)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(activity, request)
        val cred = result.credential
        if (cred is CustomCredential &&
            cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            try {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                onToken(googleCred.idToken)
            } catch (e: GoogleIdTokenParsingException) {
                onError("Google sign-in could not be completed. Please try again.")
            }
        } else {
            onError("Unexpected credential type. Please try again.")
        }
    } catch (_: GetCredentialCancellationException) {
        onCancel()
    } catch (_: NoCredentialException) {
        onError("Google sign-in is not available on this device. Please sign in with your mobile or email.")
    } catch (e: GetCredentialException) {
        onError(e.message ?: "Google sign-in failed.")
    }
}

/** The activity behind a context, for the Google request elsewhere (the desk). */
internal object LoginHost { fun Context.host(): ComponentActivity = requireActivity() }

internal fun Context.requireActivity(): ComponentActivity {
    var ctx: Context = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is ComponentActivity) return ctx
        ctx = ctx.baseContext
    }
    error("Sign In must be hosted in a ComponentActivity")
}


/** A page of the Legum Lex site, beside the API, in the browser. */
internal fun openSite(context: android.content.Context, path: String) {
    val site = com.legumlex.client.BuildConfig.API_BASE_URL.substringBefore("customers_api/")
    try {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(site + path)))
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No browser is installed.", android.widget.Toast.LENGTH_SHORT).show()
    }
}
