package com.legumlex.client.feature.counsel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.feature.lead.OnbStanding
import com.legumlex.client.feature.lead.s
import com.legumlex.client.feature.lead.said
import com.legumlex.client.feature.lead.standingOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okio.buffer
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.HttpException

/*
 * Counsel registration (REQ-010): a lead who signed in with Google registers as counsel over customers_api lead/counsel*.
 * The server decides everything that matters (who may register, the staff rule, the flags, the review); the app only
 * carries the steps, inside the entry window (REQ-158): Enrolment, Practice, Mobile, Confirm, then the optional Certificate (REQ-116). The workspace opens at once on submit and the answer
 * carries the client token the app switches to.
 */

/** Who this is to the firm, and where the draft stands: outcome new | client | counsel | pending | rejected | staff. */
data class CounselTriage(val outcome: String, val message: String, val note: String, val standing: CounselStanding, val next: String = "")

/** The draft: the two documents, whether codes can be sent, and the mobile already confirmed (if any). */
data class CounselStanding(
    val onb: OnbStanding, val started: Boolean, val codes: Boolean, val verified: String?,
    /** The web's words over the last look (when the server sends them). */
    val opens: String = "",
)

/** What was read from the documents (fixed) and what the advocate types. */
data class CounselReview(
    val fullName: String, val nameLocked: Boolean, val enrolment: String, val numberLocked: Boolean,
    val stateBar: String, val enrolledOn: String,
    val state: String, val states: List<String>, val unread: List<String>,
    /** REQ-112 A9 (optional): Where You Practise: the saved district and, per state, the districts to choose from (empty until the server sends them). */
    val district: String = "", val districts: Map<String, List<String>> = emptyMap(),
    /** REQ-116 A4: the PAN read or saved (pan_locked: read from the card), and pan_asked (Add Counsel: none on file, so it is asked, optional). */
    val pan: String = "", val panLocked: Boolean = false, val panAsked: Boolean = false,
)

/** The account that opened: the client token to switch to. */
data class CounselOpened(val token: String, val clientId: Int, val contactId: Int)

/**
 * A refusal: the server's code, the field it is about and its words (409 begin carries the outcome as code outcome_<x>).
 * `accountExists` (REQ-085): the person already has an account; the way on is to sign in with it.
 */
class CounselRefused(
    val code: String, val field: String, message: String, val next: String = "", val accountExists: Boolean = false,
    /** The HTTP status, and whether the mobile's code is spent (ask for a new one). */
    val http: Int = 0, val restart: Boolean = false,
) : Exception(message)

internal fun Throwable.counselRefusal(fallback: String): CounselRefused {
    if (this is CounselRefused) return this
    if (this is HttpException) {
        val j = runCatching { JSONObject(response()?.errorBody()?.string().orEmpty()) }.getOrNull()
        val msg = j?.optString("message").orEmpty().ifBlank { fallback }
        return CounselRefused(j?.optString("code").orEmpty(), j?.optString("field").orEmpty(), msg, j?.optString("next").orEmpty(), j?.optBoolean("account_exists") == true,
            code(), j?.optJSONObject("data")?.optBoolean("restart") == true)
    }
    return CounselRefused("", "", if (this is java.io.IOException) offlineMessage() else fallback)
}

/** What the person sees when there is no connection. */
internal fun offlineMessage() = "There is no connection just now. Your details are kept; please try again when you are back online."

@Suppress("UNCHECKED_CAST")
internal fun standingOfCounsel(d: Map<String, Any?>): CounselStanding {
    val phone = d["phone"] as? Map<String, Any?>
    val verified = (phone?.get("verified") as? Map<String, Any?>)?.get("number") as? String
    return CounselStanding(standingOf(d), d["started"] == true, d["codes"] == true, verified, d["opens"].s())
}

@Suppress("UNCHECKED_CAST")
internal fun triageOf(d: Map<String, Any?>) = CounselTriage(d["outcome"].s(), d["message"].s(), d["note"].s(), standingOfCounsel(d), d["next"].s())

internal fun reviewOf(d: Map<String, Any?>) = CounselReview(
    d["full_name"].s(), d["name_locked"] == true, d["enrollment_number"].s(), d["number_locked"] == true,
    d["state_bar_council"].s(), d["enrollment_date"].s(),
    d["state"].s(), (d["states"] as? List<*>).orEmpty().mapNotNull { it as? String }, (d["unread"] as? List<*>).orEmpty().mapNotNull { it as? String },
    d["district"].s(), (d["districts"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (k as? String)?.let { it to (v as? List<*>).orEmpty().mapNotNull { x -> x as? String } } }.toMap(),
    d["pan_number"].s(), d["pan_locked"] == true, d["pan_asked"] == true || d["pan_needed"] == true,
)

/** REQ-116 A4: pan_number for the review POST when one was typed (optional; Verified needs it later). */
internal fun panField(f: Map<String, String>): Map<String, String> =
    f["pan_number"].orEmpty().trim().uppercase().takeIf { it.isNotEmpty() }?.let { mapOf("pan_number" to it) }.orEmpty()

/** The district to send: only one the chosen state offers (a state change drops a district that no longer fits). */
internal fun districtFor(r: CounselReview?, state: String, picked: String): String =
    picked.takeIf { it.isNotBlank() && r?.districts?.get(state).orEmpty().contains(it) }.orEmpty()

/** The outcome a 409 begin names (code outcome_<x>, REQ-085 adds company and client_first), or null for any other refusal. */
internal fun outcomeOf(e: Throwable): String? = (e as? CounselRefused)?.code?.takeIf { it.startsWith("outcome_") }?.removePrefix("outcome_")?.takeIf { it.isNotBlank() }

/** What a refusal offers beyond its words (REQ-085): sign in to the account that exists, or open the client account first. */
enum class RefusalWay { None, SignIn, ClientFirst }

internal fun refusalWay(e: Throwable?): RefusalWay = when {
    e !is CounselRefused -> RefusalWay.None
    e.code == "client_first" -> RefusalWay.ClientFirst
    e.accountExists -> RefusalWay.SignIn
    else -> RefusalWay.None
}

/** A body that says how much of itself has gone out (0 to 1), so a slow upload shows it is moving. */
internal class ProgressBody(private val inner: okhttp3.RequestBody, private val onProgress: (Float) -> Unit) : okhttp3.RequestBody() {
    override fun contentType() = inner.contentType()
    override fun contentLength() = inner.contentLength()
    override fun writeTo(sink: okio.BufferedSink) {
        val total = contentLength().coerceAtLeast(1L)
        var sent = 0L
        val counting = object : okio.ForwardingSink(sink) {
            override fun write(source: okio.Buffer, byteCount: Long) { super.write(source, byteCount); sent += byteCount; onProgress((sent.toFloat() / total).coerceAtMost(1f)) }
        }
        val buffered = counting.buffer()
        inner.writeTo(buffered)
        buffered.flush()
    }
}

/** The multipart body of one picked document: its type, its name and its bytes (read off the main thread). */
internal suspend fun documentParts(context: Context, type: String, uri: Uri, onProgress: (Float) -> Unit = {}): List<MultipartBody.Part> {
    val (name, bytes, mime) = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val n = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "$type.pdf"
        Triple(n, cr.openInputStream(uri)!!.use { it.readBytes() }, cr.getType(uri) ?: "application/pdf")
    }
    return listOf(
        MultipartBody.Part.createFormData("document_type", type),
        MultipartBody.Part.createFormData("document", name, ProgressBody(bytes.toRequestBody(mime.toMediaTypeOrNull()), onProgress)),
    )
}

/** What the sign up asks of the server; a fake stands in for it in the debug states screen. */
interface CounselApi {
    suspend fun triage(): Result<CounselTriage>
    suspend fun begin(): Result<CounselStanding>
    suspend fun review(): Result<CounselReview>
    suspend fun saveReview(fields: Map<String, String>): Result<CounselStanding>
    suspend fun roll(fields: Map<String, String>): Result<RollAnswer>
    suspend fun phone(step: String, fields: Map<String, String> = emptyMap()): Result<Map<String, Any?>>
    suspend fun submit(phonenumber: String): Result<CounselOpened>
}

class CounselRepository(private val context: Context) : CounselApi {
    private val api = ApiClient.get(context)

    @Suppress("UNCHECKED_CAST")
    override suspend fun triage(): Result<CounselTriage> = runCatching {
        triageOf(api.counselMe()["data"] as Map<String, Any?>)
    }.recoverCatching { throw it.counselRefusal("Registration could not be checked just now. Please try again.") }

    /** Start a new draft, or reopen a rejected registration for correction. */
    @Suppress("UNCHECKED_CAST")
    override suspend fun begin(): Result<CounselStanding> = runCatching { standingOfCounsel(api.counselBegin()["data"] as Map<String, Any?>) }
        .recoverCatching { throw it.counselRefusal("Registration could not be started. Please try again.") }

    /** Upload one document: the standing, a notice or warning to show, and whether the PAN read is already on an account (REQ-085 account_exists). */
    @Suppress("UNCHECKED_CAST")
    suspend fun upload(type: String, uri: Uri, onProgress: (Float) -> Unit = {}): Result<Triple<CounselStanding, String, Boolean>> = runCatching {
        val parts = documentParts(context, type, uri, onProgress)
        val d = api.counselDocument(parts)["data"] as Map<String, Any?>
        Triple(standingOfCounsel(d["standing"] as Map<String, Any?>), listOf(d["notice"].s(), d["warning"].s()).filter { it.isNotBlank() }.distinct().joinToString(" "),
            d["account_exists"].s().isNotBlank())
    }.recoverCatching { throw it.counselRefusal("The file could not be uploaded. Please try again.") }

    @Suppress("UNCHECKED_CAST")
    suspend fun remove(type: String): Result<CounselStanding> = runCatching { standingOfCounsel(api.counselRemove(type)["data"] as Map<String, Any?>) }
        .recoverCatching { throw it.counselRefusal("The document could not be removed. Please try again.") }

    @Suppress("UNCHECKED_CAST")
    override suspend fun review(): Result<CounselReview> = runCatching {
        reviewOf(api.counselReview()["data"] as Map<String, Any?>)
    }.recoverCatching { throw it.counselRefusal("Your details could not be loaded. Please try again.") }

    /** Review's answers: full_name, enrollment_number, state_bar_council, pan_number, state. A refusal names its field. */
    @Suppress("UNCHECKED_CAST")
    override suspend fun saveReview(fields: Map<String, String>): Result<CounselStanding> = runCatching { standingOfCounsel(api.counselReviewSave(fields)["data"] as Map<String, Any?>) }
        .recoverCatching { throw it.counselRefusal("Your details could not be saved. Please try again.") }

    /** REQ-117: what the Bar Council roll holds for the number typed (a convenience: a refusal here only means "type the details"). */
    override suspend fun roll(fields: Map<String, String>): Result<RollAnswer> = runCatching { rollBody(api.counselRoll(fields)) }
        .recoverCatching { throw it.counselRefusal("The number could not be looked up just now.") }

    /** The mobile's code: request (number) | status | sms | verify (code). The server's data, or its words. */
    @Suppress("UNCHECKED_CAST")
    override suspend fun phone(step: String, fields: Map<String, String>): Result<Map<String, Any?>> = runCatching {
        api.counselPhone(step, fields)["data"] as? Map<String, Any?> ?: emptyMap()
    }.recoverCatching { throw it.counselRefusal("That did not go through. Please try again.") }

    /** Submit: the workspace opens at once; the answer carries the client token. */
    @Suppress("UNCHECKED_CAST")
    override suspend fun submit(phonenumber: String): Result<CounselOpened> = runCatching {
        val d = api.counselSubmit(mapOf("terms" to "1", "phonenumber" to phonenumber))["data"] as Map<String, Any?>
        val token = d["token"] as? String
        val client = (d["client_id"] as? Number)?.toInt() ?: d["client_id"]?.toString()?.toIntOrNull()
        val contact = (d["contact_id"] as? Number)?.toInt() ?: d["contact_id"]?.toString()?.toIntOrNull()
        if (token.isNullOrBlank() || client == null || contact == null) throw CounselRefused("pending", "", "Your registration is with the firm. We will write to you when your account opens.")
        CounselOpened(token, client, contact)
    }.recoverCatching { throw it.counselRefusal("Your registration could not be sent. Please try again.") }

    suspend fun discard(): Result<Unit> = runCatching { api.counselDiscard(); Unit }
        .recoverCatching { throw it.counselRefusal("That could not be set aside. Please try again.") }
}
