package com.legumlex.client.feature.profile

/** The open account-deletion request (REQ-123.6): the server's own dates and status. */
data class DeletionRequest(val id: Int, val status: String, val requestedAt: String?, val slaDeadline: String?, val canCancel: Boolean)

/** Closed when not shown. */
data class DeletionFlow(val open: Boolean = false, val busy: Boolean = false, val error: String? = null)

/** data.request of GET/POST account/deletion and its cancel; null when none is open. */
@Suppress("UNCHECKED_CAST")
internal fun parseDeletion(r: Map<String, Any?>): DeletionRequest? {
    val q = (r["data"] as? Map<String, Any?>)?.get("request") as? Map<String, Any?> ?: return null
    return DeletionRequest(
        id = (q["id"] as? Number)?.toInt() ?: return null,
        status = q["status"] as? String ?: "pending",
        requestedAt = (q["requested_at"] as? String)?.takeIf { it.isNotBlank() },
        slaDeadline = (q["sla_deadline"] as? String)?.takeIf { it.isNotBlank() },
        canCancel = q["can_cancel"] == true,
    )
}

/** data.sla_days, the days a person has to review the request. */
@Suppress("UNCHECKED_CAST")
internal fun parseSlaDays(r: Map<String, Any?>): Int = ((r["data"] as? Map<String, Any?>)?.get("sla_days") as? Number)?.toInt() ?: 30

/** "Deletion Requested On 3 Dec 2026", from the server's timestamp. */
internal fun deletionLine(d: DeletionRequest): String {
    val day = d.requestedAt?.take(10)?.let { runCatching { java.time.LocalDate.parse(it).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)) }.getOrNull() }
    return if (day != null) "Deletion Requested on $day" else "Deletion Requested"
}

/** The typed word must be exactly DELETE, the server's own rule. */
internal fun deleteConfirmed(typed: String) = typed.trim() == "DELETE"

const val DELETION_HELP_URL = "https://www.legumlex.com/account/delete"
