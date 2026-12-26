package com.legumlex.client.feature.board

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

/**
 * REQ-118 phase 3: the Counsel plan, as credit_view.plan carries it (null while plans are off), and Google Play Billing for it.
 * The server decides everything: the app launches the purchase with the server's obfuscated account id, sends the token to
 * POST board/plan/play, and shows what comes back. The server verifies and acknowledges (the app never acknowledges).
 */
data class PlanPlay(val productId: String, val basePlanIds: Map<String, String>, val offerId: String?, val accountId: String)

/** One plan on offer (board_plan_catalog): code, name, the server's price (rupees a month incl. GST) and its case cap. */
data class PlanOffer(val code: String, val name: String, val price: Double, val casesCap: Int)

data class PlanView(
    val code: String?, val name: String?, val price: Double?, val casesCap: Int, val casesUsed: Int?,
    val status: String, val source: String?, val periodEnd: String?, val trialAvailable: Boolean, val trialDays: Int,
    val play: PlanPlay?, val catalog: List<PlanOffer>,
    /** The web's live_cases, for the above-cap line; null when the server does not send it (the line hides). */
    val liveCases: Int?,
    /** subscribe_refusal: why Subscribe is refused (a code such as verify_required, or {code, message}); null when buying is open. */
    val subscribeRefusal: String? = null, val subscribeRefusalMessage: String? = null,
    /** renews: false once cancelled (it runs to period_end and stops); true when the server leaves it out. */
    val renews: Boolean = true,
    /** Amendments 5-6: the plan the trial belongs to (the 25-case plan when absent) and what the counsel lacks for it ("verify", "case"). */
    val trialPlan: String? = null, val trialNeeds: List<String> = emptyList(),
    /** state_missing: the counsel's State is not on record; a paid Play purchase is not opened until it is (the trial is unaffected). */
    val stateMissing: Boolean = false,
    /** trial_open: the trial is unused and no plan is live; null from an older server (trial_available stands in). */
    val trialOpen: Boolean? = null,
    /** REQ-144: the plan has ended and the checks wait for the counsel's word; what one costs with credits, per "hearing" or "check". */
    val checksStopped: Boolean = false, val checksCost: Int = 0, val checksPer: String = "check",
)

/** Whether a paid Subscribe must wait for the counsel's State. */
internal fun planNeedsState(p: PlanView, trial: Boolean): Boolean = p.stateMissing && !trial && !p.isLive()

/** The top bar's line while the plan trial is unused (plans on, no live plan, trial_open; trial_available on older servers): days from the server; null otherwise. */
internal fun trialBarLine(p: PlanView?): String? =
    p?.takeIf { !it.isLive() && (it.trialOpen ?: it.trialAvailable) && it.trialDays > 0 }?.let { "Start Your ${it.trialDays}-Day Free Trial" }

internal const val STATE_NEEDED = "Add your State in your profile before you pay. It decides the GST on your invoice."

internal const val TRIAL_PLAN = "plan25"

/** The plan code the trial is given with: the server's, else the 25-case plan; never the 50-case plan. */
internal fun PlanView.trialCode(): String = trialPlan?.takeIf { it.isNotBlank() && it != "plan50" } ?: TRIAL_PLAN

/** The trial is on offer: the server says so, nothing is missing, and Play has the offer. */
internal fun PlanView.trialOn(): Boolean = trialAvailable && trialNeeds.isEmpty() && play?.offerId != null

/** True while the trial is open (see [trialBarLine]); it may still lack steps from trial_needs. */
internal fun PlanView.trialIsOpen(): Boolean = trialBarLine(this) != null

/** The trial's "N Days Free" badge: on the trial plan while the trial is open, ready or not. */
internal fun PlanView.trialBadgeFor(code: String): Boolean = trialIsOpen() && code == trialCode()

/** What the open trial still needs, from the server's trial_needs only ("verify", "case"); empty when ready or not open. */
internal fun PlanView.trialStepsLeft(): List<String> = if (trialIsOpen()) trialNeeds.filter { it == "verify" || it == "case" } else emptyList()

/** The trial is shown with this plan only. */
internal fun PlanView.trialFor(code: String): Boolean = trialOn() && code == trialCode()

/** The statuses that hold the plan's benefit (BOARD_PLAN_LIVE). */
internal fun PlanView.isLive(): Boolean = status in setOf("trial", "active", "grace")

/** The badge, as the web Plan page words it; an unknown status shows as the server sent it. */
internal fun planBadge(status: String): String = when (status) {
    "none" -> "No Plan"; "trial" -> "Free Trial"; "active" -> "Active"; "grace" -> "Payment Due"
    "on_hold" -> "On Hold"; "cancelled" -> "Cancelled"; "expired" -> "Ended"
    else -> status.replace('_', ' ').split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
}

/** REQ-118 A2, the Credits screen's Plan card: a plan that is no longer the counsel's shows as No Plan. */
private fun PlanView.held(): Boolean = status !in setOf("none", "expired", "cancelled")

internal fun planCardTitle(p: PlanView): String = if (p.held()) p.name ?: "Plan" else "No Plan"

/** The state under the name; none for No Plan (the title says it). */
internal fun planCardState(p: PlanView): String? = if (p.status == "none") null else planBadge(p.status)

/** The renewal or end line: "Renews 18 Jan 2027", "Ends 18 Jan 2027, Will Not Renew", "Trial Ends …", "Granted Until …". */
internal fun planCardLine(p: PlanView): String? {
    val on = planDay(p.periodEnd)
    return when {
        p.status == "none" -> "You Are On Credits"
        on.isEmpty() || p.status == "on_hold" -> null
        !p.held() -> "Ended $on"
        p.status == "trial" -> if (p.renews) "Trial Ends $on" else "Trial Ends $on, Will Not Renew"
        p.source == "admin" -> "Granted Until $on"
        p.renews -> "Renews $on"
        else -> "Ends $on, Will Not Renew"
    }
}

/** The pill: the larger plan changes, the smaller upgrades, no plan looks at plans. */
internal fun planCardButton(p: PlanView): String = when {
    !p.held() -> "More Plans"
    p.code == "plan25" -> "Upgrade"
    else -> "Change Plan"
}

/** The sources cancelled through the server (board/plan/cancel); a Play plan is cancelled in Google Play. */
internal fun cancelInApp(p: PlanView): Boolean = p.isLive() && (p.source in setOf("trial", "admin") || (p.source == "razorpay" && p.renews))

/** Cases above the plan's cap, which use credits (0 when not live or not known). */
internal fun planAbove(p: PlanView): Int = if (p.isLive() && p.liveCases != null) maxOf(0, p.liveCases - p.casesCap) else 0

internal fun parsePlan(v: Any?): PlanView? {
    val m = v.map()
    if (m.isEmpty()) return null
    val pl = m["play"].map()
    val play = pl["product_id"].strOrNull()?.let { pid ->
        val raw = pl["base_plan_ids"]
        // A map {plan50: "plan50-monthly"} as asked; a bare list is matched to the code by prefix (shortcut: drop once the map is live).
        val ids = (raw as? Map<*, *>)?.entries?.mapNotNull { (k, id) -> (id as? String)?.let { k.toString() to it } }?.toMap()
            ?: (raw as? List<*>)?.filterIsInstance<String>()?.associateBy { it.substringBefore('-') }.orEmpty()
        PlanPlay(pid, ids, pl["offer_id"].strOrNull(), pl["obfuscated_account_id"].str())
    }
    return PlanView(
        code = m["code"].strOrNull(), name = m["name"].strOrNull(), price = (m["price"] as? Number)?.toDouble() ?: (m["price"] as? String)?.toDoubleOrNull(),
        casesCap = m["cases_cap"].int(), casesUsed = m["cases_used"].intOrNull(), status = m["status"].strOrNull() ?: "none",
        source = m["source"].strOrNull(), periodEnd = m["period_end"].strOrNull(), trialAvailable = m["trial_available"] == true,
        trialDays = m["trial_days"].intOrNull() ?: 0, play = play,
        catalog = m["catalog"].list().mapNotNull { c ->
            val code = c["code"].strOrNull() ?: return@mapNotNull null
            PlanOffer(code, c["name"].str(), (c["price"] as? Number)?.toDouble() ?: 0.0, c["cases_cap"].int())
        },
        liveCases = m["live_cases"].intOrNull(),
        subscribeRefusal = (m["subscribe_refusal"] as? String)?.takeIf { it.isNotBlank() } ?: m["subscribe_refusal"].map()["code"].strOrNull(),
        subscribeRefusalMessage = m["subscribe_refusal"].map()["message"].strOrNull(),
        renews = m["renews"] != false,
        trialPlan = m["trial_plan"].strOrNull(),
        stateMissing = m["state_missing"] == true,
        checksStopped = m["checks_stopped"] == true, checksCost = m["checks_cost"].int(), checksPer = m["checks_per"].strOrNull() ?: "check",
        trialOpen = m["trial_open"] as? Boolean,
        trialNeeds = (m["trial_needs"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
    )
}

private val DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** The web's date ('j M Y'): "18 Dec 2026"; blank when there is none. */
internal fun planDay(s: String?): String = BoardDates.parse(s)?.format(DAY).orEmpty()
internal fun planDay(d: LocalDate): String = d.format(DAY)

/** An offer of the product, reduced to what the choice needs. */
data class PlayOffer(val basePlanId: String, val offerId: String?, val token: String, val price: String)

/**
 * The offer to buy for a base plan: the server's trial offer while it says a trial is available (and Play has it for this
 * user), else the base plan itself. Null when Play has neither.
 */
internal fun pickOffer(offers: List<PlayOffer>, basePlanId: String, trialOfferId: String?, trialAvailable: Boolean): PlayOffer? {
    val mine = offers.filter { it.basePlanId == basePlanId }
    // The trial offer belongs to the 25-case base plan only (owner, Amendment 5).
    if (trialAvailable && trialOfferId != null && basePlanId.startsWith(TRIAL_PLAN)) mine.firstOrNull { it.offerId == trialOfferId }?.let { return it }
    return mine.firstOrNull { it.offerId == null }
}

/** What a purchase from Play needs for the server. */
data class PlayPurchase(val token: String, val products: List<String>, val purchased: Boolean, val acknowledged: Boolean)

fun interface PlanVerifier { suspend fun verify(productId: String, basePlanId: String, token: String): Result<PlanView?> }

/**
 * Sends each purchased, unacknowledged subscription of [productId] to the server, which verifies, binds and acknowledges it.
 * A pending purchase waits (Play tells us again when it completes); an acknowledged one the server already has.
 * Null when there was nothing to send; else the last answer (a failure is kept, and the next start sends it again).
 */
internal suspend fun verifyPurchases(list: List<PlayPurchase>, productId: String, basePlanId: String, v: PlanVerifier): Result<PlanView?>? {
    var last: Result<PlanView?>? = null
    for (p in list) {
        if (!p.purchased || p.acknowledged || productId !in p.products) continue
        val r = v.verify(productId, basePlanId, p.token)
        if (last == null || last.isSuccess) last = r
    }
    return last
}

internal fun Purchase.toPlay() = PlayPurchase(purchaseToken, productsList.map { it.productId }, purchaseState == Purchase.PurchaseState.PURCHASED, isAcknowledged)

/** Google Play's subscription centre for this product (Manage and Cancel are Play's). */
internal fun playManageUrl(productId: String, pkg: String) =
    "https://play.google.com/store/account/subscriptions?sku=" + android.net.Uri.encode(productId) + "&package=" + android.net.Uri.encode(pkg)

/** The Play Billing client for the plan: connect, the product, launch, owned purchases. One per screen; [end] when done. */
class PlayBilling(context: Context) {
    private val _updates = MutableSharedFlow<Pair<BillingResult, List<Purchase>>>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** What Play reports after a launched purchase (also a pending one completing). */
    val updates: SharedFlow<Pair<BillingResult, List<Purchase>>> = _updates

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { r, list -> _updates.tryEmit(r to list.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    suspend fun connect(): Boolean = client.isReady || suspendCancellableCoroutine { c ->
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) { if (c.isActive) c.resume(r.responseCode == BillingClient.BillingResponseCode.OK) }
            override fun onBillingServiceDisconnected() { if (c.isActive) c.resume(false) }
        })
    }

    suspend fun product(productId: String): ProductDetails? {
        if (!connect()) return null
        val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(productId).setProductType(BillingClient.ProductType.SUBS).build(),
        )).build()
        return suspendCancellableCoroutine { c -> client.queryProductDetailsAsync(q) { _, r -> if (c.isActive) c.resume(r.productDetailsList.firstOrNull()) } }
    }

    suspend fun owned(): List<Purchase> {
        if (!connect()) return emptyList()
        val q = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        return suspendCancellableCoroutine { c ->
            client.queryPurchasesAsync(q) { r, list -> if (c.isActive) c.resume(if (r.responseCode == BillingClient.BillingResponseCode.OK) list else emptyList()) }
        }
    }

    fun launch(activity: Activity, details: ProductDetails, offerToken: String, accountId: String): BillingResult =
        client.launchBillingFlow(activity, BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).setOfferToken(offerToken).build()))
            .setObfuscatedAccountId(accountId)
            .build())

    fun end() = client.endConnection()
}

/** The offers of a Play product; the price shown is the recurring phase (the last), as Play formats it. */
internal fun ProductDetails.offers(): List<PlayOffer> = subscriptionOfferDetails.orEmpty().map { o ->
    PlayOffer(o.basePlanId, o.offerId, o.offerToken, o.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice.orEmpty())
}

/** On sign-in and app start: owned plan purchases the server has not acknowledged go to the server (restore). */
object PlanRestore {
    private var doneFor: String? = null

    suspend fun run(context: Context, account: String, play: PlanPlay) {
        if (doneFor == account) return
        doneFor = account
        val billing = PlayBilling(context)
        try {
            val repo = BoardRepository(context)
            // A Play purchase does not carry its base plan: blank, the server reads it from Google.
            verifyPurchases(billing.owned().map { it.toPlay() }, play.productId, "") { pid, bp, t -> repo.planPlay(pid, bp, t) }
                ?.onSuccess { p -> p?.let { BoardHub.setPlan(it) } }
                ?.onFailure { doneFor = null }
        } finally { billing.end() }
    }
}
