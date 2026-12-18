package com.legumlex.client.feature.board

import com.legumlex.client.feature.consultations.apiError
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// REQ-101: the one paywall pattern. The server's refusal (or card) carries title, line, message, cost, balance, action, target and, for
// buy_credits, packs. Nothing here decides a price, a status or a label: every word shown is the server's.

/** One credit pack on a paywall: price in rupees, GST included; [url] is the web's page for it (the app buys through the credits checkout). */
data class PaywallPack(val key: String, val label: String, val credits: Int, val price: Double, val url: String) {
    /** What one credit costs in this pack, as the web shows it. */
    val perCredit: Double get() = if (credits > 0) price / credits else 0.0
}

/** The refusal contract. [message] is the longer text, kept behind the Information icon; [action] is one of the ACTIONS. */
data class Paywall(
    val code: String, val title: String, val line: String, val message: String,
    val cost: Int?, val balance: Int?, val action: String, val target: String, val packs: List<PaywallPack> = emptyList(),
    /** REQ-105: the first load of credits is matched once (the 402 `board_wall` body carries it). */
    val firstLoadMatched: Boolean = false,
)

internal val PAYWALL_ACTIONS = setOf("buy_credits", "upgrade_plan", "pay_invoice", "none")

/** The codes the web's component draws (paywall.js `ok`), plus the notice fee's own refusal. */
internal val PAYWALL_CODES = setOf(
    "insufficient_credits", "import_needs_purchase", "pending_approval", "verify_required", "suspended", "premium_paused", "plan_limit",
    "notice_fee_unpaid", "notice_fee_due", "enquiry_fee_due",
)

/**
 * The contract from a refusal or card body, or null when the fields are absent (an older server): the caller then keeps today's behaviour.
 * [code] is the refusal's code when the map carries none of its own (a card inside a notice has no code).
 */
internal fun parsePaywall(m: Map<String, Any?>, code: String = ""): Paywall? {
    val title = m["title"].str().trim()
    val action = m["action"].str()
    if (title.isBlank() || action !in PAYWALL_ACTIONS) return null
    val c = m["code"].str().ifBlank { code }
    if (c.isNotBlank() && c !in PAYWALL_CODES) return null
    val message = m["message"].str().trim()
    return Paywall(
        code = c, title = title, line = m["line"].str().trim().ifBlank { message },
        message = message, cost = m["cost"].intOrNull(), balance = m["balance"].intOrNull(),
        action = action, target = m["target"].str(), firstLoadMatched = m["first_load_matched"] == true,
        packs = m["packs"].list().mapNotNull {
            val key = it["key"].str()
            if (key.isBlank()) null else PaywallPack(key, it["label"].str(), it["credits"].int(), it["price"].dbl(), it["url"].str())
        },
    )
}

private val bodyAdapter = Moshi.Builder().build().adapter(Map::class.java)

/** The contract from a refusal's JSON body (null when it is not one). */
@Suppress("UNCHECKED_CAST")
internal fun parsePaywallBody(body: String): Paywall? =
    runCatching { (bodyAdapter.fromJson(body) as? Map<String, Any?>)?.let { parsePaywall(it) } }.getOrNull()

/** The paywall a failed call carries: only a 402, 403 or 422 refusal can (a 403 that is no paywall stays a plain refusal). */
fun Throwable.paywall(): Paywall? = apiError().let { e -> if (e.http in setOf(402, 403, 422)) parsePaywallBody(e.body) else null }

/** The header's state as the server states it (`credit_view.state`). */
enum class CreditState { Ok, Low, Exhausted, Pending;
    companion object { fun of(s: String?) = when (s) { "low" -> Low; "exhausted" -> Exhausted; "pending" -> Pending; else -> Ok } }
}

/** Trial credits still held, and when they lapse (`credit_view.trial`). */
data class TrialCredits(val left: Int, val expiresAt: String)

/**
 * `credit_view` as the server sends it (REQ-101, additive; absent from a server that does not send it, then [UNKNOWN] and nothing extra shows):
 * the header state, the trial left, the Buy Credits card for a low or empty balance, and the import gate for a counsel who has bought nothing.
 */
data class CreditView(
    val state: CreditState, val trial: TrialCredits?, val paywall: Paywall?, val importGate: Paywall?,
    /** REQ-103: the Counsel workspace shows only the wall (balance under [wallBelow]); false from an older server. */
    val wall: Boolean = false, val wallBelow: Int = 50,
    /** REQ-105: true until the first settled load, which is then matched once (the Onboarding Offer is retired; `offer` is always null). */
    val firstLoadMatched: Boolean = false,
    /** REQ-103 A1: the custom load's bounds and rate; null when the server sends none (older server, or custom load off): the row hides. */
    val custom: CustomLoad? = null,
    /** REQ-118: the counsel's plan; null while plans are off (or an older server): the plan screens hide. */
    val plan: PlanView? = null,
) {
    companion object { val UNKNOWN = CreditView(CreditState.Ok, null, null, null) }
}

/** The wall releases once the balance reaches the line the server named. */
internal fun wallReleased(balance: Int, below: Int): Boolean = balance >= below

/** `custom_min`, `custom_max`, `per_credit` (credit_view and the board_wall refusal): checkout pack `custom` with `credits`. */
data class CustomLoad(val min: Int, val max: Int, val perCredit: Double)

internal fun parseCustom(m: Map<String, Any?>): CustomLoad? {
    val min = m["custom_min"].intOrNull() ?: return null
    val max = m["custom_max"].intOrNull() ?: return null
    val rate = (m["per_credit"] as? Number)?.toDouble() ?: (m["per_credit"] as? String)?.toDoubleOrNull() ?: return null
    return if (min > 0 && max >= min && rate > 0) CustomLoad(min, max, rate) else null
}

/** The typed amount as credits: a whole number from min to max (the server's own rule), else null. */
internal fun customCredits(text: String, c: CustomLoad): Int? =
    text.trim().takeIf { it.length in 1..7 && it.all(Char::isDigit) }?.toInt()?.takeIf { it in c.min..c.max }

/** What [n] credits cost, as the server prices them: round(per_credit x n, 2). */
internal fun customPrice(c: CustomLoad, n: Int): Double =
    java.math.BigDecimal.valueOf(c.perCredit).multiply(java.math.BigDecimal(n)).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()

internal fun parseCreditView(v: Any?): CreditView {
    val m = v.map()
    if (m.isEmpty()) return CreditView.UNKNOWN
    val t = m["trial"].map()
    return CreditView(
        CreditState.of(m["state"].strOrNull()),
        if (t.isEmpty()) null else TrialCredits(t["left"].int(), t["expires_at"].str()),
        m["paywall"].map().takeIf { it.isNotEmpty() }?.let { parsePaywall(it, "insufficient_credits") },
        m["import_gate"].map().takeIf { it.isNotEmpty() }?.let { parsePaywall(it, "import_needs_purchase") },
        wall = m["wall"] == true, wallBelow = m["wall_below"].intOrNull() ?: 50, firstLoadMatched = m["first_load_matched"] == true,
        custom = parseCustom(m),
        plan = parsePlan(m["plan"]),
    )
}

/** The trial banner's line, no credit figure (credits live on the Credits screen): "Free Trial Ends 13 Dec 2027". */
internal fun trialLine(t: TrialCredits): String =
    "Free Trial Ends" + (BoardDates.parse(t.expiresAt)?.let { " " + BoardDates.short(it, java.time.LocalDate.MIN) } ?: "")

/**
 * What a sheet's primary button does, per action. upgrade_plan shows only while the Registry workspace is on (REQ-100); pay_invoice and
 * upgrade_plan open [Paywall.target]. REQ-118: credits are bought on the website only, so buy_credits has no action in the app.
 */
sealed interface Primary {
    data object None : Primary
    data class Open(val label: String, val url: String) : Primary
}

internal fun primaryOf(p: Paywall, registryOn: Boolean): Primary = when (p.action) {
    "pay_invoice" -> if (p.target.isNotBlank()) Primary.Open(if (com.legumlex.client.feature.finance.payTokenIn(p.target) != null) "Pay Fee" else "Pay Invoice", p.target) else Primary.None
    "upgrade_plan" -> if (registryOn && p.target.isNotBlank()) Primary.Open("Upgrade Plan", p.target) else Primary.None
    else -> Primary.None
}

/** REQ-118: the title a buy_credits refusal shows, alone (the server's own words ask for a purchase, which the app may not). */
internal const val CREDITS_SHORT_TITLE = "Not Enough Credits"

/** A sheet's title: the server's, except a buy_credits refusal, which says only what is short. */
internal fun paywallTitle(p: Paywall): String = when {
    p.action != "buy_credits" -> p.title
    p.code == "import_needs_purchase" -> "Import Is Not Open Yet"
    else -> CREDITS_SHORT_TITLE
}

/** A buy_credits refusal shows its title alone: no line and no further words. */
internal fun paywallSells(p: Paywall): Boolean = p.action == "buy_credits"

/** A paywall asking to be shown, and what to run once credits were bought (null for a refusal that has nothing to resume). */
data class PaywallRequest(val paywall: Paywall, val resume: (() -> Unit)?)

/**
 * The one place a refusal is handed to. [offer] opens the sheet (mounted once, in the app's root) when the failure carries the contract
 * and says whether it did; the caller keeps its own message otherwise (today's behaviour). [resume] runs after a purchase has settled.
 */
object PaywallBus {
    private val _request = MutableStateFlow<PaywallRequest?>(null)
    val request: StateFlow<PaywallRequest?> = _request.asStateFlow()

    fun offer(e: Throwable, resume: (() -> Unit)? = null): Boolean = e.paywall()?.let { show(it, resume) } ?: false

    fun show(p: Paywall, resume: (() -> Unit)? = null): Boolean { _request.value = PaywallRequest(p, resume); return true }

    fun dismiss() { _request.value = null }
}
