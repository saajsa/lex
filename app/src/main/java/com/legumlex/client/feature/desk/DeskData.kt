package com.legumlex.client.feature.desk

import com.legumlex.client.data.api.jsonObject
import com.legumlex.client.feature.consultations.apiError
import android.content.Context
import android.net.Uri
import com.legumlex.client.BuildConfig
import com.legumlex.client.data.api.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.HttpException

/* ============================================================================
 *  The Legum Lex desk (Consult), as a client signed in to the portal meets it
 *  (cases/views/public/partials/reception.php). Everything here is a call to
 *  the website's own server code through customers_api v1/desk, or the
 *  site's public notice tracker; nothing is decided on the phone that the
 *  page does not decide.
 * ========================================================================== */

data class DeskCountry(val code: String, val name: String, val dial: String)

/** Details already on file (GET desk, data.context.known_details): a step whose flag is true is skipped. */
data class KnownDetails(val name: Boolean = false, val email: Boolean = false, val phone: Boolean = false, val entity: Boolean = false)

/** {name, email, phone, entity} booleans; a missing object means nothing is known (today's behaviour). */
fun parseKnownDetails(context: Map<String, Any?>?): KnownDetails {
    val k = context?.get("known_details") as? Map<*, *> ?: return KnownDetails()
    return KnownDetails(k["name"] == true, k["email"] == true, k["phone"] == true, k["entity"] == true)
}

/** What the desk knows of a client (cases_desk_context). */
data class DeskContext(
    val firstName: String,
    val company: String,
    val entity: String,            // business | individual | ""
    val counsel: List<String>,
    val phone: String,             // ten digits, or ""
    val openCases: Int,
    val nextHearingDate: String?,  // yyyy-mm-dd
    val nextHearingTitle: String?,
)

/** The enquiry funnel's terms (lexon Funnel::details), and the client. */
data class DeskTerms(
    val isActive: Boolean = true,
    val basePrice: Int = 0,        // paise
    val documentTypes: List<String> = emptyList(),
    val maxFileSize: Long = 0,
    val maxFiles: Int = 0,
    val maxTotalSize: Long = 0,
    val minChars: Int = 20,
    val maxChars: Int = 5000,
    val phoneRequired: Boolean = false,
    val countries: List<DeskCountry> = emptyList(),
    val firm: String = "",
    val context: DeskContext? = null,
    /** The desk opens accounts for this viewer (a lead, with the switch on), and the words that ask for one. */
    val accountDesk: Boolean = false,
    val wish: List<String> = emptyList(),
    val offer: String = "",
    val accountFoot: String = "",
    /** Counsel registration in the desk (REQ-014): the switch, the phrase lists, and the server's fixed turns. */
    val counselDesk: Boolean = false,
    val clientSignUp: Boolean = true,
    val wishCounsel: List<String> = emptyList(),
    val wishClient: List<String> = emptyList(),
    val counselOffer: AcctTurn? = null,
    val clarify: List<AcctTurn> = emptyList(),
    val forms: AcctTurn? = null,
    val counselForm: AcctTurn? = null,
    val counselFoot: String = "",
    /** Which details the server already has on file (desk context.known_details); all false from an older server (today's behaviour). */
    val known: KnownDetails = KnownDetails(),
    /** REQ-018: whether the enquiry needs a verified mobile number, and whether one is on record (a masked number only). Absent = not required. */
    val phoneVerify: PhoneVerify = PhoneVerify(),
) {
    val takesFiles get() = maxFiles > 0 && documentTypes.isNotEmpty()
    val priced get() = basePrice > 0
    val displayPrice get() = com.legumlex.client.feature.finance.formatMoney(basePrice / 100.0, "₹").removeSuffix(".00")
}

/** The desk's reading of a question (cases_desk_read). */
data class DeskReading(
    val verdict: String,           // clear | vague | not_legal | gibberish
    val followUp: String,
    val area: String,
    val urgency: String,
    val reason: String,
    val place: String,
    val intent: String,
    val related: String,
    val documents: List<String>,
    val token: String,             // signed; "" when nothing was learned
    /** read | failed | skipped; null from an older server (the reading is then used as before). */
    val readingState: String? = null,
    /** REQ-045 (D7): how follow_up may be answered with a tap, the same shape as desk/gather's; only with a follow_up. */
    val input: GatherInput? = null,
    /** REQ-046: a bounced cheque and the visitor is the payee: the optional key dates step follows. */
    val chequeDates: Boolean = false,
    /** missing_facts | time_limit_unknown | forum_unknown | none; with follow_up, even on a clear verdict. Null from an older server. */
    val askReason: String? = null,
    /** The language of the reading, and whether its follow-up was a fixed, translated line (REQ-017 017.26). */
    val tongue: DeskTongue = DeskTongue(),
    /** The visitor asked to talk to a person (desk/check wants_person): said once, and the request goes into the enquiry. */
    val wantsPerson: Boolean = false,
    /** Only with wants_person: the server really notified an advocate (desk/check advocate_informed). */
    val advocateInformed: Boolean = false,
    /** An advocate to speak with directly, for a fee (REQ-020): offered when the visitor insists. */
    val directOffer: DirectOfferInfo? = null,
    /** The person already has an open direct consultation: resume it instead of offering a new one. */
    val directOpen: DirectOpen? = null,
    /** The server did not read the message (REQ-023 F-017, R20a): `busy` with `unread_line`, kept words, and a silent retry when `retry_once`. */
    val busy: Boolean = false,
    val unreadLine: String = "",
    val retryOnce: Boolean = false,
    /** desk_v=2 (REQ-029): what the message is (legal_inquiry, person_request, service_question, account_support, greeting_other), whether it is a legal inquiry (null: not classified), and the code's answers. */
    val messageKind: String = "",
    val legalInquiry: Boolean? = null,
    val nonmatter: Boolean = false,
    val needMatter: Boolean = false,
    val reply: String = "",
    /** The consultation-first choice (an advocate was asked for): the lead and the cards. */
    val insist: ChoiceBlock? = null,
    val route: RouteInfo? = null,
)

/** A file the client has chosen, read into memory as the page holds a File. */
class DeskFile(val name: String, val size: Long, val mime: String, val bytes: ByteArray)

sealed interface PayStart {
    /** No fee is due any more, or it has been paid: the enquiry is with the advocates. */
    data class Sent(val consultationId: Int?) : PayStart
    /** The fee's invoice, to be paid on its public page on the website. */
    data class Invoice(val url: String) : PayStart
}

sealed interface Sent {
    data class Delivered(val consultationId: Int?, val email: String, val enquiryNumber: String? = null, val intakeState: String? = null, val direct: DirectBooking? = null) : Sent
    data class Saved(val displayPrice: String, val email: String, val sessionHash: String, val direct: DirectBooking? = null) : Sent
    data class Refused(val message: String, val errors: Map<String, String>, val sessionHash: String?, val reason: String? = null, val retryAfterMinutes: Int = 0, val tongue: DeskTongue = DeskTongue()) : Sent
    data class Failed(val message: String, val timedOut: Boolean) : Sent
}

/** The notice tracker's answer (Landing::ajax_track). */
data class Tracked(
    val isDemo: Boolean,
    val reference: String,
    val tracker: String?,
    val method: String?,
    val dispatched: String?,
    val delivered: String?,
    val deliveryStatus: String?,
    val isDispatched: Boolean,
    val isDelivered: Boolean,
    val waitingEnd: String?,
    val daysRemaining: Int?,
    val converted: Boolean,
)

/** The guest desk's answer: the line, whether to sign in now, and what the visitor wished (REQ-014). */
data class GuestReply(
    val reply: String, val signIn: Boolean, val account: Boolean,
    /** A clear counsel wish: after signing in the conversation starts as counsel's. */
    val counsel: Boolean = false,
    /** The clarifying question was asked: the text box stays. */
    val clarify: Boolean = false,
    /** Still unclear after two asks: the two forms (label, href). */
    val forms: List<Pair<String, String>> = emptyList(),
    /** The language, and the footer when this reply is a fixed, translated line (REQ-017 017.26). */
    val tongue: DeskTongue = DeskTongue(),
    /** The "advocates are busy, I will pass on your request" reply: the guest asked for a person. */
    val person: Boolean = false,
    /** The most characters a guest's message may hold (`guest_chars`); null when the server did not say. */
    val guestChars: Int? = null,
)

internal fun parseGuestReply(d: Map<String, Any?>): GuestReply? {
    val reply = (d["reply"] as? String).orEmpty()
    if (reply.isBlank()) return null
    val forms = (d["forms"] as? List<*>).orEmpty().mapNotNull { f ->
        (f as? Map<*, *>)?.let { (it["label"] as? String).orEmpty() to (it["href"] as? String).orEmpty() }?.takeIf { it.first.isNotBlank() }
    }
    val clarify = d["clarify"] == true
    return GuestReply(
        reply = reply,
        // A clarifying question never sends the visitor to sign in: the text box stays for the answer.
        signIn = !clarify && forms.isEmpty() && (d["sign_in"] == true || (d["left"] as? Number)?.toInt() == 0),
        account = d["account"] == true, counsel = d["counsel"] == true, clarify = clarify, forms = forms,
        tongue = parseTongue(d), person = d["person"] == true,
        guestChars = (d["guest_chars"] as? Number)?.toInt()?.takeIf { it > 0 },
    )
}

/** The opened Counsel workspace: the client token the desk's counsel submit returns (role client), as lead/counsel/submit does. */
data class CounselSession(val token: String, val clientId: Int, val contactId: Int)

/** The submit's answer: the turn to draw, and the client session when the counsel workspace opened (counsel_open). */
data class AcctSubmit(val turn: AcctTurn?, val opened: CounselSession?)

@Suppress("UNCHECKED_CAST")
internal fun parseSubmit(d: Map<String, Any?>): AcctSubmit {
    val turn = (d["turn"] as? Map<String, Any?>)?.let(::parseTurn)
    val token = d["token"] as? String
    val client = (d["client_id"] as? Number)?.toInt() ?: d["client_id"]?.toString()?.toIntOrNull()
    val contact = (d["contact_id"] as? Number)?.toInt() ?: d["contact_id"]?.toString()?.toIntOrNull()
    val opened = if (d["status"] == "counsel_open" && d["role"] == "client" && !token.isNullOrBlank() && client != null && contact != null) CounselSession(token, client, contact) else null
    return AcctSubmit(turn, opened)
}

/** The reading in a desk/check answer (data); null when it is not a success. Plain Kotlin, so the answers can be tested off-device. */
internal fun parseReading(d: Map<String, Any?>): DeskReading? {
    if (d["success"] != true) return null
    return DeskReading(
        verdict  = (d["verdict"] as? String) ?: "clear",
        followUp = (d["follow_up"] as? String).orEmpty(),
        area     = (d["area"] as? String).orEmpty(),
        urgency  = (d["urgency"] as? String) ?: "none",
        reason   = (d["urgency_reason"] as? String).orEmpty(),
        place    = (d["place"] as? String) ?: "unknown",
        intent   = (d["intent"] as? String) ?: "new_matter",
        related  = (d["related"] as? String).orEmpty(),
        documents = (d["documents"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
        token    = (d["reading"] as? String).orEmpty(),
        readingState = (d["reading_state"] as? String)?.takeIf { it.isNotBlank() },
        input = if ((d["follow_up"] as? String).isNullOrBlank()) null else parseGatherInput(d["input"]),
        askReason = (d["ask_reason"] as? String)?.takeIf { it.isNotBlank() },
        chequeDates = d["cheque_dates"] == true,
        tongue = parseTongue(d),
        wantsPerson = d["wants_person"] == true,
        advocateInformed = d["advocate_informed"] == true,
        directOffer = parseDirectOffer(d["direct_offer"]),
        directOpen = parseDirectOpen(d["direct_open"]),
        busy = d["busy"] == true,
        unreadLine = (d["unread_line"] as? String).orEmpty().trim(),
        retryOnce = d["retry_once"] == true,
        messageKind = (d["message_kind"] as? String).orEmpty(),
        legalInquiry = d["legal_inquiry"] as? Boolean,
        nonmatter = d["nonmatter"] == true,
        needMatter = d["need_matter"] == true,
        reply = htmlToMarkup((d["reply"] as? String).orEmpty().trim()),
        insist = parseChoiceBlock(d["insist"]),
        route = parseRoute(d),
)
}

class DeskRepository(private val context: Context) {
    private val api = ApiClient.get(context)
    private val resolver = context.applicationContext.contentResolver
    /** A lead's desk (lead/desk): the same calls, under the lead's token. */
    private val lead get() = com.legumlex.client.data.auth.SessionRole.isLead

    /** A stable id for this desk conversation, made once per desk session and sent on every check (so the server tells one conversation's requests apart). */
    /** The conversation's language for the account flow's calls (hi|pa|hx; "" for English): the server translates its chips and buttons. */
    @Volatile var lang: String = ""

    val conversation: String = java.util.UUID.randomUUID().toString().replace("-", "")

    /** Book a Direct Consultation on an enquiry already in, or take its fee invoice again (desk/direct): the booking, or null (409 direct_unavailable, or not reached). */
    @Suppress("UNCHECKED_CAST")
    suspend fun direct(consultationId: Int): DirectBooking? = runCatching {
        parseDirectBooking((if (lead) api.leadDeskDirect(consultationId, conversation) else api.deskDirect(consultationId, conversation))["data"] as? Map<String, Any?>)
    }.getOrNull()

    /** The guest conversation read once after sign-in (desk/resume; a lead's twin), 20 seconds. Null when it could not be read: the app's own plain rule then decides. */
    @Suppress("UNCHECKED_CAST")
    suspend fun resume(turns: List<Pair<String, String>>, lang: String?): ResumeAnswer? = withTimeoutOrNull(DESK_READ_WAIT_MS) {
        runCatching {
            val json = turnsJson(turns)
            parseResume((if (lead) api.leadDeskResume(json, lang, conversation) else api.deskResume(json, lang, conversation))["data"] as? Map<String, Any?>)
        }.getOrNull()
    }

    /** Lex's closing turn (desk/close; a lead's desk asks lead/desk/close), 20 seconds. Null on an error, a rate limit or no answer: the turn is then skipped. */
    @Suppress("UNCHECKED_CAST")
    suspend fun close(text: String, lang: String?, chose: String? = null, person: Boolean = false, note: String? = null): CloseTurn? = withTimeoutOrNull(DESK_READ_WAIT_MS) {
        val p = if (person) 1 else null
        runCatching { parseCloseTurn((if (lead) api.leadDeskClose(text, lang, chose, p, note) else api.deskClose(text, lang, chose, p, note))["data"] as? Map<String, Any?>) }.getOrNull()
    }

    /** The enquiry's number step (REQ-018): ask for a WhatsApp code. */
    @Suppress("UNCHECKED_CAST")
    suspend fun phoneCode(number: String, entityType: String, sessionHash: String?): PhoneResult =
        phoneCall { (if (lead) api.leadDeskPhoneCode(number, entityType.ifBlank { null }, sessionHash, langField(lang)) else api.deskPhoneCode(number, entityType.ifBlank { null }, sessionHash, langField(lang))) }

    suspend fun phoneSms(sessionHash: String): PhoneResult =
        phoneCall { if (lead) api.leadDeskPhoneSms(sessionHash, langField(lang)) else api.deskPhoneSms(sessionHash, langField(lang)) }

    suspend fun phoneVerify(code: String, sessionHash: String): PhoneResult =
        phoneCall { if (lead) api.leadDeskPhoneVerify(code, sessionHash, langField(lang)) else api.deskPhoneVerify(code, sessionHash, langField(lang)) }

    private suspend fun phoneCall(call: suspend () -> Map<String, Any?>): PhoneResult = try {
        parsePhoneOk(call()["data"].jsonObject())
    } catch (e: HttpException) {
        val body = runCatching { JSONObject(e.response()?.errorBody()?.string().orEmpty()) }.getOrNull()
        if (e.code() == 422 && body != null) parsePhoneRefusal(refusalMap(body)) else PhoneResult.Failed
    } catch (e: Exception) {
        PhoneResult.Failed
    }

    /** The consultation row as the booked-consultation wait reads it (direct_state, who accepted, due, intake_state, assigned_to); null when not read. */
    @Suppress("UNCHECKED_CAST")
    suspend fun directRow(consultationId: Int): DirectRow? = runCatching {
        parseDirectRow(api.consultations(id = consultationId.toString())["data"] as? Map<String, Any?>)
    }.getOrNull()

    /** The status of the enquiry's consultation, for the direct-talk waiting state: null when it could not be read. */
    @Suppress("UNCHECKED_CAST")
    suspend fun directStatus(consultationId: Int): DirectStatus? = runCatching {
        parseDirectStatus((api.consultations(id = consultationId.toString())["data"]) as? Map<String, Any?>)
    }.getOrNull()

    /** The submission key for the enquiry as composed, kept on this phone until it is sent (so a retry after a restart is still one enquiry). */
    val submissionKeys = SubmissionKeys(object : KeyValueStore {
        private val p = context.applicationContext.getSharedPreferences("desk_submission", Context.MODE_PRIVATE)
        override fun get(key: String) = p.getString(key, null)
        override fun put(key: String, value: String) { p.edit().putString(key, value).apply() }
        override fun remove(key: String) { p.edit().remove(key).apply() }
    })

    /** This install's own id, for the guest allowance (a day's two messages). */
    private val device: String by lazy {
        val p = context.applicationContext.getSharedPreferences("desk", Context.MODE_PRIVATE)
        p.getString("device", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("device", it).apply() }
    }

    /**
     * The desk's answer to a guest (guest/desk): (reply, sign in now, they
     * asked to open an account). Null when it could not be asked; the desk
     * then asks them to sign in.
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun guest(turns: List<Pair<String, String>>): GuestReply? = withTimeoutOrNull(DESK_READ_WAIT_MS) {
        runCatching {
            val json = org.json.JSONArray(turns.map { (role, text) -> org.json.JSONObject().put("role", role).put("text", text) }).toString()
            val d = api.guestDesk(json, device, 2)["data"] as? Map<String, Any?> ?: return@runCatching null
            parseGuestReply(d)
        }.getOrNull()
    }

    // ---- Opening an account (lead/onboarding/turn, answer, document, submit) ----

    /** The server's turn, or null (no connection). */
    @Suppress("UNCHECKED_CAST")
    suspend fun acctTurn(open: Boolean, counsel: Boolean = false): AcctTurn? = runCatching {
        ((api.leadOnboardingTurn(if (open) 1 else 0, if (counsel) "counsel" else null, langField(lang))["data"] as? Map<String, Any?>)?.get("turn") as? Map<String, Any?>)?.let(::parseTurn)
    }.getOrNull()

    /** An answer: (accepted, the next turn), or null (no connection). */
    @Suppress("UNCHECKED_CAST")
    suspend fun acctAnswer(step: String, id: String, fields: Map<String, String> = emptyMap(), code: String = ""): Pair<Boolean, AcctTurn>? = runCatching {
        val body = buildMap {
            put("step", step); put("id", id)
            if (code.isNotEmpty()) put("code", code)
            langField(lang)?.let { put("lang", it) }
            if (fields.isNotEmpty()) put("fields", org.json.JSONObject(fields).toString())
        }
        val d = api.leadOnboardingAnswer(body)["data"] as? Map<String, Any?> ?: return@runCatching null
        val t = (d["turn"] as? Map<String, Any?>)?.let(::parseTurn) ?: return@runCatching null
        (d["ok"] != false) to t
    }.getOrNull()

    /** A document for the conversation: read on the server (up to minutes); its next turn. */
    @Suppress("UNCHECKED_CAST")
    suspend fun acctUpload(type: String, uri: Uri): AcctTurn? = runCatching {
        val (name, bytes, mime) = withContext(Dispatchers.IO) {
            var n = "$type.pdf"
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) n = c.getString(0) ?: n }
            Triple(n, resolver.openInputStream(uri)!!.use { it.readBytes() }, resolver.getType(uri) ?: "application/pdf")
        }
        val parts = listOf(
            MultipartBody.Part.createFormData("document_type", type),
            MultipartBody.Part.createFormData("desk", "1"),
            *listOfNotNull(langField(lang)?.let { MultipartBody.Part.createFormData("lang", it) }).toTypedArray(),
            MultipartBody.Part.createFormData("document", name, bytes.toRequestBody(mime.toMediaTypeOrNull())),
        )
        val d = try { api.leadOnboardingDocument(parts)["data"] as? Map<String, Any?> } catch (e: HttpException) {
            // A refusal (422) still carries the conversation's turn.
            runCatching { JSONObject(e.response()?.errorBody()?.string().orEmpty()).optJSONObject("data")?.let(::jsonMap) }.getOrNull()
        }
        (d?.get("turn") as? Map<String, Any?>)?.let(::parseTurn)
    }.getOrNull()

    /** The final tick: the sent turn, or the turn that fixes a refusal. */
    @Suppress("UNCHECKED_CAST")
    suspend fun acctSubmit(step: String): AcctSubmit? = runCatching {
        val d = try { api.leadOnboardingSubmit(mapOf("form" to "chat", "step" to step, "terms" to "1") + (langField(lang)?.let { mapOf("lang" to it) } ?: emptyMap()))["data"] as? Map<String, Any?> } catch (e: HttpException) {
            runCatching { JSONObject(e.response()?.errorBody()?.string().orEmpty()).optJSONObject("data")?.let(::jsonMap) }.getOrNull()
        }
        d?.let(::parseSubmit)
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    suspend fun terms(): DeskTerms? = runCatching {
        val d = (if (lead) api.leadDesk() else api.desk())["data"] as? Map<String, Any?> ?: return null
        val c = d["context"] as? Map<String, Any?>
        val hearing = c?.get("next_hearing") as? Map<String, Any?>
        DeskTerms(
            isActive      = d["is_active"] as? Boolean ?: true,
            basePrice     = d["base_price"].int(),
            documentTypes = (d["document_types"] as? List<*>)?.map { it.toString().lowercase() } ?: emptyList(),
            maxFileSize   = d["max_file_size"].long(),
            maxFiles      = d["max_files"].int(),
            maxTotalSize  = d["max_total_size"].long(),
            minChars      = d["min_chars"].int().takeIf { it > 0 } ?: 20,
            maxChars      = d["max_chars"].int().takeIf { it > 0 } ?: 5000,
            phoneRequired = d["phone_required"] as? Boolean ?: false,
            phoneVerify   = parsePhoneVerify(d["phone_verify"]),
            countries     = (d["countries"] as? List<Map<String, Any?>>)?.map {
                DeskCountry(it["code"].toString(), it["name"].toString(), it["dial"].toString())
            } ?: emptyList(),
            firm          = (d["firm"] as? String).orEmpty(),
            accountDesk   = d["account_desk"] == true,
            wish          = (d["wish"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            offer         = (d["account_offer"] as? String).orEmpty(),
            accountFoot   = (d["account_footer"] as? String).orEmpty(),
            counselDesk   = d["counsel_desk"] == true,
            clientSignUp  = d["client_signup"] != false,
            wishCounsel   = (d["wish_counsel"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            wishClient    = (d["wish_client"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            counselOffer  = fixedTurn(d["counsel_offer"] as? Map<String, Any?>),
            clarify       = (d["clarify"] as? List<*>)?.mapNotNull { fixedTurn(it as? Map<String, Any?>) } ?: emptyList(),
            forms         = fixedTurn(d["forms"] as? Map<String, Any?>),
            counselForm   = fixedTurn(d["counsel_form"] as? Map<String, Any?>),
            counselFoot   = (d["counsel_footer"] as? String).orEmpty(),
            known         = parseKnownDetails(c),
            context       = c?.takeIf { it["known"] == true }?.let {
                DeskContext(
                    firstName = (it["first_name"] as? String).orEmpty(),
                    company   = (it["company"] as? String).orEmpty(),
                    entity    = (it["entity"] as? String).orEmpty(),
                    counsel   = (it["counsel"] as? List<*>)?.mapNotNull { n -> (n as? String)?.takeIf { s -> s.isNotBlank() } } ?: emptyList(),
                    phone     = (it["phone"] as? String).orEmpty(),
                    openCases = it["open_cases"].int(),
                    nextHearingDate  = hearing?.get("date") as? String,
                    nextHearingTitle = hearing?.get("title") as? String,
                )
            },
        )
    }.getOrNull()

    /** The reading, or null: the desk fails open, as the page does (9 seconds). */
    @Suppress("UNCHECKED_CAST")
    suspend fun check(text: String, lang: String? = null, insist: Boolean = false, consultWish: Boolean = false, routeCtx: String? = null, routeLast: String? = null): DeskReading? = withTimeoutOrNull(DESK_READ_WAIT_MS) {
        runCatching {
            // desk_v=2: the web's decisions (a bare request for a person, a service question or a greeting is answered by code before any allowance; the consultation-first choice).
            val ins = if (insist) 1 else null; val cw = if (consultWish) 1 else null
            val d = (if (lead) api.leadDeskCheck(text, conversation, lang, 2, ins, cw, routeCtx, routeLast) else api.deskCheck(text, conversation = conversation, lang = lang, deskV = 2, insist = ins, consultWish = cw, routeCtx = routeCtx, routeLast = routeLast))["data"] as? Map<String, Any?> ?: return@runCatching null
            parseReading(d)
        }.getOrNull()
    }

    /** Lex's next question for the enquiry so far (desk/gather; a lead's desk asks lead/desk/gather), 20 seconds. Null when it could not be asked. */
    @Suppress("UNCHECKED_CAST")
    suspend fun gather(text: String, asked: Int, lang: String? = null, docs: String? = null, topics: String? = null, chequeDates: Boolean = false): GatherResult? = withTimeoutOrNull(DESK_READ_WAIT_MS) {
        runCatching {
            // mode=focus: the web's questions (reflect, one question, options while the goal is unclear, the emergency pause, reread).
            parseGather((if (lead) api.leadDeskGather(text, asked, lang, docs, conversation, "focus", topics, chequeField(chequeDates)) else api.deskGather(text, asked, lang, docs, conversation, "focus", topics, chequeField(chequeDates)))["data"] as? Map<String, Any?>)
        }.getOrNull()
    }

    /** The fixed lines in [lang] (desk/lines; a lead's desk asks lead/desk/lines), 10 seconds. Null when they could not be had: the English is then kept. */
    @Suppress("UNCHECKED_CAST")
    suspend fun lines(lang: String, guest: Boolean = false): LineBook? = withTimeoutOrNull(10_000L) {
        // A signed-out box has no token: its lines come from guest/desk/lines (REQ-029).
        runCatching { parseLineBook((if (guest) api.guestDeskLines(lang) else if (lead) api.leadDeskLines(lang) else api.deskLines(lang))["data"] as? Map<String, Any?>) }.getOrNull()
    }

    /** A chosen file, read as the page reads one: its name, size and bytes. */
    suspend fun read(uri: Uri): DeskFile? = withContext(Dispatchers.IO) {
        runCatching {
            var name = "attachment"
            var size = -1L
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            DeskFile(name, if (size >= 0) size else bytes.size.toLong(), resolver.getType(uri) ?: "application/octet-stream", bytes)
        }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun send(
        text: String, entity: String, phone: String, country: String?, countryOther: String,
        reading: String, sessionHash: String?, files: List<DeskFile>, terms: DeskTerms,
        submissionKey: String = "", deadlineFlag: String = "", deadlineDate: String = "", lang: String = "", direct: Boolean = false,
    ): Sent {
        val parts = buildList {
            enquiryFields(text, entity, phone, country, countryOther, reading, sessionHash, submissionKey, deadlineFlag, deadlineDate, lang, direct, conversation)
                .forEach { (k, v) -> add(MultipartBody.Part.createFormData(k, v)) }
            files.forEach { f ->
                add(MultipartBody.Part.createFormData("attachments[]", f.name, f.bytes.toRequestBody(f.mime.toMediaTypeOrNull())))
            }
        }
        // The page's own allowance: 45 seconds, and three more for each megabyte, up to three minutes.
        val ms = minOf(180_000L, 45_000L + ((files.sumOf { it.size } + 1_048_575) / 1_048_576) * 3_000)
        return try {
            val d = withTimeoutOrNull(ms) { (if (lead) api.leadDeskEnquiry(parts) else api.deskEnquiry(parts))["data"] as? Map<String, Any?> }
                ?: return Sent.Failed("", timedOut = true)
            val email = (d["email"] as? String).orEmpty()
            if (d["require_payment"] == true) Sent.Saved(terms.displayPrice, email, d["session_hash"]?.toString().orEmpty(), parseDirectBooking(d["direct"]))
            // A retry of an enquiry already sent answers with the same consultation_id: that is success, as the first answer was.
            else deliveredFrom(d, email)
        } catch (e: HttpException) {
            val body = runCatching { JSONObject(e.response()?.errorBody()?.string().orEmpty()) }.getOrNull()
            val errors = buildMap {
                body?.optJSONObject("errors")?.let { o -> o.keys().forEach { k -> put(k, o.optString(k)) } }
            }
            if (e.code() == 422) {
                val f = parseRefusal(body?.let(::refusalMap))
                Sent.Refused(f.message, errors, body?.optString("session_hash")?.takeIf { it.isNotBlank() }, f.reason, f.retryAfterMinutes, f.tongue)
            }
            else Sent.Failed(body?.optString("message").orEmpty(), timedOut = false)
        } catch (e: java.io.InterruptedIOException) {
            Sent.Failed("", timedOut = true)
        } catch (e: Exception) {
            Sent.Failed("", timedOut = false)
        }
    }

    /**
     * The enquiry's fee (desk/pay): an invoice, paid on the website (the app
     * takes no payments itself); or, the fee paid or removed meanwhile, the
     * enquiry already sent. Asked again on return from the browser.
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun pay(sessionHash: String): Result<PayStart> = runCatching {
        val d = (if (lead) api.leadDeskPay(sessionHash) else api.deskPay(sessionHash))["data"] as? Map<String, Any?> ?: error("No answer")
        val url = (d["pay_url"] as? String).orEmpty()
        if (url.isNotBlank()) PayStart.Invoice(url) else PayStart.Sent(d["consultation_id"].int().takeIf { it > 0 })
    }.recoverCatching { e -> throw IllegalStateException(serverMessage(e) ?: "The invoice could not be opened. Please try again.") }

    suspend fun discard(sessionHash: String): Result<Unit> = runCatching { if (lead) api.leadDeskDiscard(sessionHash) else api.deskDiscard(sessionHash); Unit }
        .recoverCatching { e -> throw IllegalStateException(serverMessage(e) ?: "The enquiry could not be set aside. Please try again.") }

    // The shared reader caches the body (it can be read once only).
    private fun serverMessage(e: Throwable): String? = e.apiError().message

    /** The Legum Lex site's tracker, at its own address beside the API's. */
    @Suppress("UNCHECKED_CAST")
    suspend fun track(reference: String): Result<Tracked> = runCatching {
        val site = BuildConfig.API_BASE_URL.substringBefore("customers_api/")
        val r = api.trackNotice(site + "cases/landing/ajax_track", reference)
        if (r["success"] != true) throw TrackMiss((r["message"] as? String) ?: "That reference was not found.")
        val d = r["data"] as? Map<String, Any?> ?: throw TrackMiss("That reference was not found.")
        Tracked(
            isDemo = r["is_demo"] == true,
            reference = (d["reference"] as? String) ?: reference,
            tracker = d["tracker"] as? String,
            method = d["method"] as? String,
            dispatched = d["dispatched"] as? String,
            delivered = d["delivered"] as? String,
            deliveryStatus = d["delivery_status"] as? String,
            isDispatched = d["is_dispatched"] == true,
            isDelivered = d["is_delivered"] == true,
            waitingEnd = d["waiting_end"] as? String,
            daysRemaining = (d["days_remaining"] as? Number)?.toInt(),
            converted = d["converted"] == true,
        )
    }
}

class TrackMiss(message: String) : Exception(message)

private fun Any?.int(): Int = when (this) { is Number -> toInt(); is String -> toIntOrNull() ?: 0; else -> 0 }
private fun Any?.long(): Long = when (this) { is Number -> toLong(); is String -> toLongOrNull() ?: 0L; else -> 0L }

/** org.json, as the untyped maps the API calls return. */
internal fun jsonMap(o: JSONObject): Map<String, Any?> = o.keys().asSequence().associateWith { k -> jsonValue(o.opt(k)) }

private fun jsonValue(v: Any?): Any? = when (v) {
    is JSONObject -> jsonMap(v)
    is org.json.JSONArray -> (0 until v.length()).map { jsonValue(v.opt(it)) }
    JSONObject.NULL -> null
    else -> v
}

/** The server's answer to a sent enquiry: the consultation, its number and where it is. A retry answers with the same consultation_id, and that is success. */
internal fun deliveredFrom(d: Map<String, Any?>, email: String): Sent.Delivered = Sent.Delivered(
    (d["consultation_id"] as? Number)?.toInt()?.takeIf { it > 0 },
    email,
    (d["enquiry_number"] as? String)?.takeIf { it.isNotBlank() },
    (d["intake_state"] as? String)?.takeIf { it.isNotBlank() },
    parseDirectBooking(d["direct"]),
)

/** A JSON object as a plain map (nested objects too), for the pure parsers. */
internal fun refusalMap(o: JSONObject): Map<String, Any?> = o.keys().asSequence().associateWith { k ->
    when (val v = o.opt(k)) { is JSONObject -> refusalMap(v); JSONObject.NULL -> null; else -> v }
}
