package com.legumlex.client.feature.profile

/** The contact's profile (customers_api `profile`), as the Mylex profile shows it. */
data class Profile(
    val name: String,
    val avatarUrl: String?,       // their own photo; null shows initials
    val email: String?,
    val emailVerified: Boolean,
    val phone: String?,
    val position: String?,
    val role: String,
    val company: String?,
    val clientSince: String?,
    val joined: String?,
    val lastLogin: String?,
    val passwordChanged: String?,
    val permissions: List<String>,
    val mobile: Mobile,
    /** The billing State on record (Indian state or UT); null when none. */
    val state: String? = null,
    /** REQ-177: null when the server cannot change photos (no Change Photo). */
    val photo: OwnPhoto? = null,
) {
    /** "SA" for "Saaj Awal"; one letter for one name. */
    val initials: String get() = name.split(' ').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "?" }
}

/** [forTeam]: this photo is what those who apply on the join link see. */
data class OwnPhoto(val version: String?, val forTeam: Boolean = false)

/** The one mobile number on record, and whether it is verified for codes and case updates. */
data class Mobile(
    val available: Boolean,   // a code can be sent at all
    val number: String?,
    val verified: Boolean,
    val updates: Boolean,     // case updates on WhatsApp/SMS
    /** The firm marked this contact as the same person as another: that account's name; its number is used. */
    val sharedWith: String? = null,
    /** REQ-055 (demo only): why codes cannot be sent, in the server's words; shown in place of the app's own line. */
    val unavailableNote: String? = null,
)

/** The line shown when no code can be sent: the server's unavailable_note, else the app's own. */
internal fun mobileUnavailableLine(m: Mobile): String = m.unavailableNote ?: "Verification codes cannot be sent at present. Please try again later."

@Suppress("UNCHECKED_CAST")
internal fun parseProfile(d: Map<String, Any?>): Profile {
    val m = d["mobile"] as? Map<String, Any?> ?: emptyMap()
    fun s(k: String) = (d[k] as? String)?.takeIf { it.isNotBlank() }
    return Profile(
        name            = s("name").orEmpty(),
        avatarUrl       = s("avatar_url"),
        email           = s("email"),
        emailVerified   = d["email_verified"] == true,
        phone           = s("phone"),
        position        = s("position"),
        role            = s("role") ?: "Contact",
        company         = s("company"),
        clientSince     = s("client_since"),
        joined          = s("joined"),
        lastLogin       = s("last_login"),
        passwordChanged = s("password_changed"),
        permissions     = (d["permissions"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
        // A server before the one-number change sent only a verified number;
        // the record number (phone) stands in for it there.
        state           = s("state"),
        photo           = (d["photo"] as? Map<*, *>)?.let { OwnPhoto((it["version"] as? String)?.takeIf(String::isNotBlank), it["for_team"] == true) },
        mobile          = parseMobile(m).let { if (it.number == null) it.copy(number = s("phone")) else it },
    )
}

internal fun parseMobile(m: Map<String, Any?>) = Mobile(
    available = m["available"] == true,
    number    = (m["number"] as? String)?.takeIf { it.isNotBlank() },
    verified  = m["verified"] == true,
    updates   = m["updates"] == true,
    sharedWith = ((m["shared_with"] as? Map<*, *>)?.get("label") as? String)?.takeIf { it.isNotBlank() },
    unavailableNote = (m["unavailable_note"] as? String)?.trim()?.takeIf { it.isNotBlank() },
)
