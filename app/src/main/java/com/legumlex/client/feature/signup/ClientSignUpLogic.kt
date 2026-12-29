package com.legumlex.client.feature.signup

import com.legumlex.client.feature.lead.OnbDoc
import com.legumlex.client.feature.lead.OnbStanding
import com.legumlex.client.feature.lead.s

// REQ-158: client sign up inside the entry window, the decisions with no screen in them. The wording is the web window's.

/** The screens of client sign up; [step] is where each sits on the step line (6 = done). */
enum class ClientScreen(val step: Int) {
    Intro(0), Who(1), Docs(2), Details(3), Address(3), Mobile(4), Code(4), Confirm(5), Sent(6), Waiting(6), Existing(6),
}

internal val CLIENT_STEPS = listOf("Google account", "Account type", "Documents", "Your details", "Mobile", "Confirm and send")

/** A registration sent back keeps its kind: step 2 cannot be gone back to. */
internal fun clientNode(i: Int, reopened: Boolean): ClientScreen? =
    listOf(null, ClientScreen.Who.takeIf { !reopened }, ClientScreen.Docs, ClientScreen.Details, ClientScreen.Mobile, ClientScreen.Confirm).getOrNull(i)

/** One step back; null: Back leaves the sign up (the draft is kept on the server). */
internal fun clientBack(s: ClientScreen, reopened: Boolean, keepMobile: Boolean): ClientScreen? = when (s) {
    ClientScreen.Docs -> ClientScreen.Who.takeIf { !reopened }
    ClientScreen.Details -> ClientScreen.Docs
    ClientScreen.Address -> ClientScreen.Details
    ClientScreen.Mobile -> ClientScreen.Address
    ClientScreen.Code -> ClientScreen.Mobile
    ClientScreen.Confirm -> if (keepMobile) ClientScreen.Address else ClientScreen.Mobile
    else -> null
}

/** The mobile's code as the server holds one still waiting. */
data class PendingCode(val number: String, val resendIn: Int, val smsIn: Int)

/** What the documents say (lead/onboarding/review). */
data class ClientReview(
    val entityType: String, val email: String, val values: Map<String, String>, val sources: Map<String, String>,
    val countries: List<Pair<Int, String>>, val locked: Set<String>, val recordVerified: Boolean, val verified: String?,
    val pending: PendingCode?, val codes: Boolean, val consent: String,
)

@Suppress("UNCHECKED_CAST")
internal fun reviewOfClient(d: Map<String, Any?>): ClientReview {
    fun map(v: Any?) = (v as? Map<String, Any?>).orEmpty().mapValues { (_, x) -> x?.toString().orEmpty() }
    val v = map(d["details"])
    val phone = d["phone"] as? Map<String, Any?>
    val p = phone?.get("pending") as? Map<String, Any?>
    val countries = (d["countries"] as? List<Map<String, Any?>>).orEmpty().map { ((it["id"] as? Number)?.toInt() ?: 0) to it["name"].s() }
    fun first(vararg keys: String) = keys.firstNotNullOfOrNull { v[it]?.takeIf(String::isNotBlank) }.orEmpty()
    val read = first("country_name").lowercase()
    val values = mapOf(
        "company" to first("company_name", "company"),
        "firstname" to first("firstname").ifBlank { d["given_name"].s() },
        "lastname" to first("lastname").ifBlank { d["family_name"].s() },
        "pan" to d["pan_read"].s(), "aadhaar" to first("aadhaar_number"), "passport" to first("passport_number"), "gstin" to first("gstin"),
        "nationality" to first("nationality"), "address" to first("address"), "city" to first("city"), "state" to first("state"),
        "zip" to first("pincode", "zip"),
        "country" to first("country").ifBlank { countries.firstOrNull { it.second.lowercase() == read }?.first?.toString().orEmpty() },
        "mobile" to first("mobile", "phonenumber"),
    )
    return ClientReview(
        d["entity_type"].s(), d["email"].s(), values, map(d["sources"]), countries, (d["locked"] as? List<*>).orEmpty().mapNotNull { it as? String }.toSet(),
        phone?.get("record_verified") == true, (phone?.get("verified") as? Map<String, Any?>)?.get("number") as? String,
        p?.takeIf { it["state"].s().let { s -> s.isEmpty() || s == "sent" } }?.let {
            PendingCode(it["number"].s(), (it["resend_in"] as? Number)?.toInt() ?: 0, (it["sms_in"] as? Number)?.toInt() ?: 30)
        },
        d["codes"] == true, d["consent"].s(),
    )
}

// ── the kinds ──

/** The general "Company" kind is not offered to a client, as on the web. */
internal fun kindsOf(s: OnbStanding?) = s?.types.orEmpty().filter { it.first != "company" }

internal fun isBusiness(t: String) = t != "individual" && t != "nri"

/** A person's own names: an individual, an NRI or a sole proprietor. */
internal fun isPerson(t: String) = !isBusiness(t) || t == "proprietorship"

/** The draft is a counsel's (begun at the desk): the other side's. */
internal fun counselDraft(s: OnbStanding) = s.entityType != null && s.types.none { it.first == s.entityType }

// ── documents ──

/** What each file is, in a line; else the server's own description. */
private val HINT = mapOf("pan" to "Of the person or entity registering", "aadhaar" to "Both sides, in one PDF or image",
    "passport" to "The photo page, Indian or foreign", "overseas_address" to "A recent bill or bank statement", "oci" to "Only with a foreign passport",
    "cin" to "The one showing your CIN or LLPIN", "gst" to "Fills in your address")

internal fun docDone(d: OnbDoc) = d.uploaded && d.problem == null

internal fun docLine(d: OnbDoc): String = when {
    !d.uploaded -> HINT[d.type] ?: d.description
    d.problem != null -> "Replace this one"
    d.kept -> "On file"
    d.read == true -> "Read"
    else -> "Saved"
}

internal fun docsRead(s: OnbStanding?) = s?.documents.orEmpty().count { it.uploaded }

/** Every required file is there and none fails the checks. */
internal fun docsReady(s: OnbStanding?) = s != null && s.documents.isNotEmpty() && s.documents.all { it.problem == null && (!it.required || it.uploaded) }

// ── what is typed ──

/** The fields a person types and the app sends; never a number off a document. */
internal val TYPED = listOf("company", "firstname", "lastname", "nationality", "address", "city", "state", "zip", "country")

internal fun lockKey(k: String) = if (k == "company") "company_name" else k

/** What the documents say goes into the fields; what was typed stays, except over a locked reading. */
internal fun fillFields(f: MutableMap<String, String>, r: ClientReview) {
    TYPED.forEach { k -> if (lockKey(k) in r.locked || f[k].isNullOrEmpty()) f[k] = r.values[k].orEmpty() }
    if (f["phonenumber"].isNullOrEmpty()) {
        val m = r.pending?.number ?: r.values["mobile"].orEmpty()
        f["phonenumber"] = if (r.entityType == "nri") m else m.filter(Char::isDigit).takeLast(10)
    }
}

private val LABEL = mapOf("company" to "Registered name", "firstname" to "First name", "lastname" to "Last name", "nationality" to "Nationality",
    "address" to "Address", "city" to "City", "state" to "State", "zip" to "PIN code", "country" to "Country you live in")

private fun needed(f: Map<String, String>, locked: Set<String>, keys: List<String>): String {
    val k = keys.firstOrNull { lockKey(it) !in locked && f[it].isNullOrBlank() } ?: return ""
    val person = k == "firstname" || k == "lastname"
    return (if (person) LABEL[k]!! else LABEL[k]) + " is needed."
}

internal fun detailsProblem(f: Map<String, String>, t: String, locked: Set<String>): String = needed(f, locked,
    listOfNotNull("company".takeIf { isBusiness(t) }, "firstname", "lastname", "nationality".takeIf { t == "nri" }))

internal fun addressProblem(f: Map<String, String>, t: String, locked: Set<String>): String {
    val nri = t == "nri"
    needed(f, locked, listOfNotNull("address", "city", "zip".takeIf { !nri }, "state".takeIf { !nri }, "country".takeIf { nri })).let { if (it.isNotEmpty()) return it }
    return if (!nri && !f["zip"].orEmpty().trim().matches(Regex("\\d{6}"))) "A pincode has six digits." else ""
}

internal fun complete(f: Map<String, String>, r: ClientReview) =
    detailsProblem(f, r.entityType, r.locked).isEmpty() && addressProblem(f, r.entityType, r.locked).isEmpty()

/** The reopened registration's mobile is already proved. */
internal fun keepsMobile(s: OnbStanding?, r: ClientReview?) = s?.reopened == true && r?.recordVerified == true

/**
 * Where a draft goes on: a fresh sign-in, a return after process death ([saved], the screen left) or the documents
 * being done (the web's clientResume).
 */
internal fun resumeScreen(s: OnbStanding, r: ClientReview?, f: Map<String, String>, saved: ClientScreen?): ClientScreen {
    if (s.entityType == null) return ClientScreen.Who
    if (saved == ClientScreen.Who && !s.reopened) return ClientScreen.Who
    if (!docsReady(s) || r == null) return ClientScreen.Docs
    if (r.pending != null) return ClientScreen.Code
    if (s.reopened && saved == null) return ClientScreen.Docs
    if (saved == ClientScreen.Docs) return ClientScreen.Docs
    val proved = r.verified != null || keepsMobile(s, r)
    if (proved && complete(f, r) && saved != ClientScreen.Details && saved != ClientScreen.Address) return ClientScreen.Confirm
    return when (saved) {
        ClientScreen.Address -> ClientScreen.Address
        ClientScreen.Mobile, ClientScreen.Code, ClientScreen.Confirm -> if (complete(f, r)) ClientScreen.Mobile else ClientScreen.Details
        else -> ClientScreen.Details
    }
}

/** Where a refused send goes back to; null stays on Confirm. */
internal fun clientRefused(field: String): ClientScreen? = when {
    field.startsWith("document") -> ClientScreen.Docs
    field == "phonenumber" || field == "phone_verify" || field == "phone_taken" -> ClientScreen.Mobile
    field == "pan_number" -> ClientScreen.Details
    field == "country" -> ClientScreen.Address
    else -> null
}

/** What is sent: everything typed that the documents do not fix, and the mobile unless the one on record is kept. */
internal fun submitFields(f: Map<String, String>, locked: Set<String>, verified: String?, keep: Boolean): Map<String, String> =
    TYPED.filter { lockKey(it) !in locked }.associateWith { f[it].orEmpty().trim() } + ("terms" to "1") +
        (if (keep || verified == null) emptyMap() else mapOf("phonenumber" to verified))

/** Which document a reading came from, in a short word. */
internal fun readFrom(label: String): String =
    listOf("PAN" to "PAN", "Udyam|GST" to "registration", "Aadhaar" to "Aadhaar", "Passport" to "passport", "Incorporation" to "certificate", "Deed" to "deed")
        .firstOrNull { Regex(it.first).containsMatchIn(label) }?.second ?: label

internal fun lockedNote(r: ClientReview, key: String): String {
    val source = r.sources[mapOf("pan" to "pan_number", "passport" to "passport_number", "company" to "company_name", "firstname" to "name", "lastname" to "name")[key] ?: key]
    return if (source.isNullOrBlank()) "Read from your document" else "Read from your ${readFrom(source)}"
}

// ── words ──

internal const val CLOSED_WORDS = "Opening an account is not available just now. Please write to the firm, and it will help you."
internal const val WAITING_WORDS = "We have your registration and are reviewing it. We will write to you once we have checked it."
internal const val CODES_OFF = "Mobile numbers cannot be confirmed just now, so your registration cannot be completed yet. Everything you have given is saved; please try again a little later."
internal const val KIND_CHANGE = "A different account type asks for different documents, so the documents uploaded so far are removed. Press Continue again to change it."

internal fun sentLine(email: String) = "We check every new account before it opens, and write to $email when yours does. Then sign in with Google, or a code to your mobile."
