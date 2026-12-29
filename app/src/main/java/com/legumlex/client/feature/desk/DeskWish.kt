package com.legumlex.client.feature.desk

// What a typed line asks for, and the server's fixed offers. Opening an account is the entry window's (REQ-158): the desk only takes the person there.

/** A button of a fixed turn: the server's id, its words and where it leads. */
data class FixedChip(val id: String, val label: String, val href: String = "")

/** A fixed turn the server sends in the desk config (the counsel offer, a clarifying question, the forms): its lines and buttons. */
data class DeskFixed(val say: List<String>, val chips: List<FixedChip>)

fun fixedTurn(m: Map<String, Any?>?): DeskFixed? = m?.takeIf { it.isNotEmpty() }?.let { t ->
    DeskFixed((t["say"] as? List<*>).orEmpty().mapNotNull { it as? String },
        (t["chips"] as? List<*>).orEmpty().mapNotNull { c -> (c as? Map<*, *>)?.let { FixedChip(it["id"] as? String ?: "", it["label"] as? String ?: "", it["href"] as? String ?: "") } })
}

/** Where a fixed chip leads: "to_client", "to_counsel", "no_account" or "url:…". */
internal fun fixedAction(c: FixedChip): String {
    val target = c.href.takeIf { it.isNotBlank() }?.let(::chipTarget)
    return when {
        target == ChipTarget.CounselForm || c.id == "open_counsel" || c.id == "clarify:counsel" -> "to_counsel"
        target == ChipTarget.ClientForm || c.id == "open_account" || c.id == "clarify:client" -> "to_client"
        target is ChipTarget.Url -> "url:" + target.url
        else -> "no_account"
    }
}


/** A kind of answer to the question "what do you want": what the desk takes a short text for (Enrolment::wish_for). */
enum class WishKind { None, Client, Counsel, Unsure, CounselForm }

private const val COUNSEL_WORD = "\\b(counsel|advocate|lawyer|attorney)s?\\b"

private fun any(patterns: List<String>, t: String) = patterns.any { runCatching { Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(t) }.getOrDefault(false) }

/**
 * What a short text asks for, by the server's own lists (lead/desk wish, wish_counsel, wish_client), no AI: the same order as the
 * website's Enrolment::wish_kind then wish_for. Explicit client words win, then a clear counsel wish, then a wish to open an account;
 * that last one names a counsel only as someone to hire (unsure) or not at all (client). The switches decide what is offered: with
 * counsel off a clear counsel wish is the pointer to the counsel form, and an unsure one is a client's; with client sign-up shut a clear
 * client wish is not taken up and an unsure one is still asked.
 */
fun deskWish(text: String, account: List<String>, counsel: List<String>, client: List<String>, counselOn: Boolean, clientSignUp: Boolean): WishKind {
    val t = text.trim().lowercase()
    if (t.isEmpty()) return WishKind.None
    val kind = when {
        any(client, t) -> WishKind.Client
        any(counsel, t) -> WishKind.Counsel
        accountWish(account, t) -> if (Regex(COUNSEL_WORD, RegexOption.IGNORE_CASE).containsMatchIn(t)) WishKind.Unsure else WishKind.Client
        else -> WishKind.None
    }
    if (counselOn) return if (!clientSignUp && kind == WishKind.Client) WishKind.None else kind
    return when (kind) {
        WishKind.Counsel -> WishKind.CounselForm
        WishKind.Unsure -> WishKind.Client
        else -> kind
    }
}

/** What the chips' hrefs mean in the app: the client form, the counsel registration screen, or a page to open. */
sealed interface ChipTarget {
    data object ClientForm : ChipTarget
    data object CounselForm : ChipTarget
    data class Url(val url: String) : ChipTarget
}

fun chipTarget(href: String): ChipTarget = when (href) {
    "app:lead_onboard" -> ChipTarget.ClientForm
    "app:lead_counsel" -> ChipTarget.CounselForm
    else -> ChipTarget.Url(href)
}

/** The phrase check (Enrolment::wish), on the visitor's own words. */
fun accountWish(patterns: List<String>, text: String): Boolean {
    val t = text.lowercase()
    patterns.forEachIndexed { i, re ->
        if (!Regex(re, RegexOption.IGNORE_CASE).containsMatchIn(t)) return@forEachIndexed
        if (i == 0 && Regex("\\b(bank|demat|savings|current|trading)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) return@forEachIndexed
        return true
    }
    return false
}
