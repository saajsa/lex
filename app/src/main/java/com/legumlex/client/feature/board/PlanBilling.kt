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

/** REQ-145 Addition 1: one way to go up, offered to the test counsel before the press. */
data class PlanWay(val mode: String, val label: String, val text: String)

/** REQ-145: a change from the running plan, as the server words it; [mode] is Play's replacement mode by name. */
data class PlanChange(val mode: String, val text: String, val warning: String?, val ways: List<PlanWay> = emptyList())

/** REQ-145: a plan on sale (`plans`); [action] is buy, change, own or none; [trialText] is the badge while the trial is open. */
data class PlanTile(
    val code: String, val name: String, val price: Double, val priceText: String, val cases: Int, val included: List<String>,
    val note: String, val recommended: Boolean, val basePlanId: String, val offerId: String?, val trialText: String?,
    val action: String, val change: PlanChange?, val reason: String? = null,
)

/** REQ-145: the counsel's running plan (`own`), also when it is off sale; [next] is the server's line on what comes. */
data class OwnPlan(val code: String, val name: String, val price: Double, val included: List<String>, val next: String?, val again: PlanContinue? = null)

/** `own.continue`: a cancelled plan that still runs goes on again, without a charge for days already paid; also a plan off sale. */
data class PlanContinue(val basePlanId: String, val mode: String, val button: String, val text: String, val warning: String?)

/** Only with all the server's words and the one mode that charges nothing now. */
private fun parseContinue(v: Any?): PlanContinue? {
    val m = v.map()
    if (m["mode"] != "WITHOUT_PRORATION") return null
    return PlanContinue(
        m["base_plan_id"].strOrNull() ?: return null, "WITHOUT_PRORATION", m["button"].strOrNull() ?: return null,
        m["text"].strOrNull() ?: return null, m["warning"].strOrNull(),
    )
}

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
    /** Amendments 5-6: the plan the trial belongs to and what the counsel lacks for it ("verify", "case"). */
    val trialPlan: String? = null, val trialNeeds: List<String> = emptyList(),
    /** state_missing: the counsel's State is not on record; a paid Play purchase is not opened until it is (the trial is unaffected). */
    val stateMissing: Boolean = false,
    /** trial_open: the trial is unused and no plan is live; null from an older server (trial_available stands in). */
    val trialOpen: Boolean? = null,
    /** REQ-144: the plan has ended and the checks wait for the counsel's word; what one costs with credits, per "hearing" or "check". */
    val checksStopped: Boolean = false, val checksCost: Int = 0, val checksPer: String = "check",
    /** REQ-145: null from an older server (the screen then follows [catalog]); empty when nothing is sold. */
    val plans: List<PlanTile>? = null, val own: OwnPlan? = null, val trialTerms: List<String> = emptyList(),
    /** True only for the named test counsel: Google's refusals are shown as they came. */
    val test: Boolean = false,
    /** Changing plans is after launch: only the server's `changes_open` opens it while a plan runs. */
    val changesOpen: Boolean = false,
)

/** A plan that still runs (also cancelled with time left, or waiting for a payment): no second one is sold. */
internal fun PlanView.running(): Boolean = isLive() || status == "on_hold"

/** The owner's words. */
internal const val CHANGE_AFTER_CANCEL = "To change your plan, cancel it first. You can choose another when it ends."

/** In place of a renewal date once a payment has failed; null otherwise. */
internal fun paymentLine(p: PlanView): String? = if (p.status != "grace" && p.status != "on_hold") null
    else "Your payment failed." + if (p.source == "play") " Put it right in Google Play." else ""

/** Whether a paid Subscribe must wait for the counsel's State. */
internal fun planNeedsState(p: PlanView, trial: Boolean): Boolean = p.stateMissing && !trial && !p.isLive()

/** The top bar's line while the plan trial is unused (plans on, no live plan, trial_open; trial_available on older servers): days from the server; null otherwise. */
internal fun trialBarLine(p: PlanView?): String? =
    p?.takeIf { !it.isLive() && (it.trialOpen ?: it.trialAvailable) && it.trialDays > 0 }?.let { "Start Your ${it.trialDays}-Day Free Trial" }

internal const val STATE_NEEDED = "Add your State in your profile before you pay. It decides the GST on your invoice."

/** The trial is on offer: the server says so, nothing is missing, and Play has the offer. */
internal fun PlanView.trialOn(): Boolean = trialAvailable && trialNeeds.isEmpty() && play?.offerId != null

/** True while the trial is open (see [trialBarLine]); it may still lack steps from trial_needs. */
internal fun PlanView.trialIsOpen(): Boolean = trialBarLine(this) != null

/** The trial's "N Days Free" badge: on the trial plan while the trial is open, ready or not. */
internal fun PlanView.trialBadgeFor(code: String): Boolean = trialIsOpen() && code == trialPlan

/** What the open trial still needs, from the server's trial_needs only ("verify", "case"); empty when ready or not open. */
internal fun PlanView.trialStepsLeft(): List<String> = if (trialIsOpen()) trialNeeds.filter { it == "verify" || it == "case" } else emptyList()

/** The trial is shown with this plan only. */
internal fun PlanView.trialFor(code: String): Boolean = trialOn() && code == trialPlan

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
        paymentLine(p) != null -> paymentLine(p)
        p.status == "none" -> "You Are On Credits"
        on.isEmpty() -> null
        !p.held() -> "Ended $on"
        p.status == "trial" -> if (p.renews) "Trial Ends $on" else "Trial Ends $on, Will Not Renew"
        p.source == "admin" -> "Granted Until $on"
        p.renews -> "Renews $on"
        else -> "Ends $on, Will Not Renew"
    }
}

/** The plans the screen shows: a live plan first with its own price (also when off sale), then the server's order. */
internal fun planList(p: PlanView): List<PlanOffer> {
    val own = p.code?.takeIf { p.isLive() } ?: return p.catalog
    val price = p.price ?: return p.catalog
    return listOf(PlanOffer(own, p.name.orEmpty(), price, p.casesCap)) + p.catalog.filter { it.code != own }
}

/** The pill: a plan with a larger one on sale upgrades, else it changes; no plan looks at plans. */
internal fun planCardButton(p: PlanView): String = when {
    !p.held() -> "More Plans"
    (p.plans?.map { it.cases } ?: p.catalog.map { it.casesCap }).any { it > p.casesCap } -> "Upgrade"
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
        val ids = (raw as? Map<*, *>)?.entries?.mapNotNull { (k, id) -> (id as? String)?.let { k.toString() to it } }?.toMap().orEmpty()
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
        plans = (m["plans"] as? List<*>)?.mapNotNull { parseTile(it) },
        own = m["own"].map().let { o ->
            o["code"].strOrNull()?.let { OwnPlan(it, o["name"].str(), o["price"].amount(), o["included"].strings(), o["next"].map()["text"].strOrNull(), parseContinue(o["continue"])) }
        },
        trialTerms = m["trial_terms"].strings(),
        test = m["test"] == true,
        changesOpen = m["changes_open"] == true,
    )
}

private fun Any?.amount(): Double = (this as? Number)?.toDouble() ?: (this as? String)?.toDoubleOrNull() ?: 0.0
private fun Any?.strings(): List<String> = (this as? List<*>)?.filterIsInstance<String>().orEmpty()

private val MODES = setOf("CHARGE_FULL_PRICE", "WITHOUT_PRORATION")

private fun parseTile(v: Any?): PlanTile? {
    val m = v.map()
    val code = m["code"].strOrNull() ?: return null
    val c = m["change"].map()
    // Ways the app cannot make are left out; a change with none left to make offers nothing.
    val ways = (c["ways"] as? List<*>)?.mapNotNull { w ->
        val x = w.map()
        x["mode"].strOrNull()?.takeIf { it in MODES }?.let { PlanWay(it, x["label"].str(), x["text"].str()) }
    }
    val makeable = if (ways == null) c["mode"].strOrNull() in MODES else ways.isNotEmpty()
    val change = if (!makeable || c["when"] !in listOf("now", "next") || c["direction"] !in listOf("up", "down")) null
    else PlanChange(c["mode"].str(), c["text"].str(), c["warning"].strOrNull(), ways.orEmpty())
    // An unknown action, or a change the app cannot make as described, offers nothing.
    val action = m["action"].strOrNull()?.takeIf { it == "buy" || it == "own" || (it == "change" && change != null) } ?: "none"
    return PlanTile(
        code, m["name"].str(), m["price"].amount(), m["price_text"].str(), m["cases"].int(), m["included"].strings(), m["note"].str(),
        m["recommended"] == true, m["base_plan_id"].str(), m["offer_id"].strOrNull(), m["trial"].map()["text"].strOrNull(), action, change,
        m["reason"].strOrNull().takeIf { m["action"] == "none" },
    )
}

/** Whether Google Play can sell a tile: not asked yet, no such base plan, another price or currency, or yes. */
enum class Sale { CHECKING, NOT_IN_PLAY, OTHER_PRICE, OK }

data class TileSale(val sale: Sale, val offer: PlayOffer?, val trial: Boolean, val badge: String?)

/**
 * The offer behind a tile. A trial shows only when Play has the server's offer with a free first phase: a counsel never taps
 * a free trial and is charged. No badge while trial steps are still to be done.
 */
internal fun tileSale(t: PlanTile, offers: List<PlayOffer>, checked: Boolean, stepsLeft: Boolean): TileSale {
    val mine = offers.filter { it.basePlanId == t.basePlanId }
    val free = t.offerId?.let { id -> mine.firstOrNull { it.offerId == id && it.free } }
    val offer = free ?: mine.firstOrNull { it.offerId == null }
    val sale = when {
        !checked -> Sale.CHECKING
        offer == null -> Sale.NOT_IN_PLAY
        !priceAgrees(offer, t.price) -> Sale.OTHER_PRICE
        else -> Sale.OK
    }
    val trial = free != null && sale == Sale.OK
    return TileSale(sale, offer, trial, t.trialText?.takeIf { trial && !stepsLeft })
}

internal const val CANT_BUY = "This plan can't be bought with this Google account just now."

private val DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** The web's date ('j M Y'): "18 Dec 2026"; blank when there is none. */
internal fun planDay(s: String?): String = BoardDates.parse(s)?.format(DAY).orEmpty()
internal fun planDay(d: LocalDate): String = d.format(DAY)

/** An offer of the product, reduced to what the choice needs. */
data class PlayOffer(
    val basePlanId: String, val offerId: String?, val token: String, val price: String, val micros: Long,
    val currency: String = "INR", val free: Boolean = false,
)

/** Google's monthly price is the server's; else the plan is not offered. */
internal fun priceAgrees(o: PlayOffer, serverPrice: Double): Boolean = o.currency == "INR" && o.micros == Math.round(serverPrice * 1_000_000)

/**
 * The offer to buy for a base plan: the server's trial offer when the trial goes with this plan (and Play has it for this
 * user), else the base plan itself. Null when Play has neither.
 */
internal fun pickOffer(offers: List<PlayOffer>, basePlanId: String, trialOfferId: String?, trial: Boolean): PlayOffer? {
    val mine = offers.filter { it.basePlanId == basePlanId }
    if (trial && trialOfferId != null) mine.firstOrNull { it.offerId == trialOfferId }?.let { return it }
    return mine.firstOrNull { it.offerId == null }
}

/** What a purchase from Play needs for the server. */
data class PlayPurchase(val token: String, val products: List<String>, val purchased: Boolean, val acknowledged: Boolean, val account: String? = null)

/** Two counsel, one Google account (proposed words). */
internal const val OTHER_COUNSEL = "This Google account already has a Legum Lex plan for another counsel. Please buy with your own Google account."
internal const val NOT_CHARGED = " You haven't been charged."

/** A purchase made under another counsel's account id. One without an id is left to the server. */
private fun PlayPurchase.another(accountId: String) = !account.isNullOrEmpty() && account != accountId

internal fun otherCounsel(list: List<PlayPurchase>, productId: String, accountId: String): Boolean =
    list.any { productId in it.products && it.another(accountId) }

/**
 * Before Google's sheet, for a purchase and for a change: asks Play what this Google account holds. Returns why no sheet
 * opens, else null after [sheet] ran with the running purchase's token (changes only; an ended plan is not listed).
 */
internal suspend fun openSheet(
    owned: suspend () -> List<PlayPurchase>, productId: String, accountId: String, change: Boolean, sheet: (oldToken: String?) -> Unit,
): String? {
    val list = owned()
    if (otherCounsel(list, productId, accountId)) return OTHER_COUNSEL + NOT_CHARGED
    // Play lists only what still runs: a second plan is never bought over it.
    val running = list.firstOrNull { it.purchased && productId in it.products }
    if (!change && running != null) return CHANGE_AFTER_CANCEL
    val old = if (change) running?.token ?: return CANT_BUY else null
    sheet(old)
    return null
}

fun interface PlanVerifier { suspend fun verify(productId: String, basePlanId: String, token: String): Result<PlanView?> }

/**
 * Sends each purchased, unacknowledged subscription of [productId] to the server, which verifies, binds and acknowledges it.
 * A pending purchase waits (Play tells us again when it completes); an acknowledged one the server already has.
 * Null when there was nothing to send; else the last answer (a failure is kept, and the next start sends it again).
 */
internal suspend fun verifyPurchases(list: List<PlayPurchase>, productId: String, basePlanId: String, accountId: String, v: PlanVerifier): Result<PlanView?>? {
    var last: Result<PlanView?>? = null
    for (p in list) {
        if (!p.purchased || p.acknowledged || productId !in p.products || p.another(accountId)) continue
        val r = v.verify(productId, basePlanId, p.token)
        if (last == null || last.isSuccess) last = r
    }
    return last
}

internal fun Purchase.toPlay() = PlayPurchase(purchaseToken, productsList.map { it.productId }, purchaseState == Purchase.PurchaseState.PURCHASED, isAcknowledged,
    accountIdentifiers?.obfuscatedAccountId)

/** Google's answer as it came, for the test counsel. */
internal fun googleAnswer(code: Int, debug: String): String {
    val name = when (code) {   // spelled out: the release build may not keep the library's field names
        BillingClient.BillingResponseCode.SERVICE_DISCONNECTED -> "SERVICE_DISCONNECTED"
        BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED -> "FEATURE_NOT_SUPPORTED"
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE -> "SERVICE_UNAVAILABLE"
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> "BILLING_UNAVAILABLE"
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> "ITEM_UNAVAILABLE"
        BillingClient.BillingResponseCode.DEVELOPER_ERROR -> "DEVELOPER_ERROR"
        BillingClient.BillingResponseCode.ERROR -> "ERROR"
        BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> "ITEM_ALREADY_OWNED"
        BillingClient.BillingResponseCode.ITEM_NOT_OWNED -> "ITEM_NOT_OWNED"
        BillingClient.BillingResponseCode.NETWORK_ERROR -> "NETWORK_ERROR"
        else -> "CODE $code"
    }
    return "Google Play: $name. $debug".trim()
}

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

    /** [replace]: the running purchase's token and the server's mode, so the plan is changed and no second one is bought. */
    fun launch(activity: Activity, details: ProductDetails, offerToken: String, accountId: String, replace: Pair<String, String>? = null): BillingResult {
        val product = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).setOfferToken(offerToken)
        val flow = BillingFlowParams.newBuilder().setObfuscatedAccountId(accountId)
        if (replace != null) {
            val (token, mode) = replace
            product.setSubscriptionProductReplacementParams(
                BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.newBuilder()
                    .setOldProductId(details.productId)
                    .setReplacementMode(
                        if (mode == "CHARGE_FULL_PRICE") BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode.CHARGE_FULL_PRICE
                        else BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode.WITHOUT_PRORATION,
                    ).build(),
            )
            flow.setSubscriptionUpdateParams(BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(token).build())
        }
        return client.launchBillingFlow(activity, flow.setProductDetailsParamsList(listOf(product.build())).build())
    }

    fun end() = client.endConnection()
}

/** One price format: rupees as the app writes them, another currency as Google writes it. */
internal fun shownPrice(formatted: String, micros: Long, currency: String): String = if (currency == "INR") planRupees(micros / 1_000_000.0) else formatted

/** The offers of a Play product; the price shown is the recurring phase (the last), as Play formats it. */
internal fun ProductDetails.offers(): List<PlayOffer> = subscriptionOfferDetails.orEmpty().map { o ->
    val month = o.pricingPhases.pricingPhaseList.lastOrNull()
    PlayOffer(
        o.basePlanId, o.offerId, o.offerToken, month?.let { shownPrice(it.formattedPrice, it.priceAmountMicros, it.priceCurrencyCode) }.orEmpty(), month?.priceAmountMicros ?: 0,
        month?.priceCurrencyCode.orEmpty(), o.pricingPhases.pricingPhaseList.firstOrNull()?.priceAmountMicros == 0L,
    )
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
            verifyPurchases(billing.owned().map { it.toPlay() }, play.productId, "", play.accountId) { pid, bp, t -> repo.planPlay(pid, bp, t) }
                ?.onSuccess { p -> p?.let { BoardHub.setPlan(it) } }
                ?.onFailure { doneFor = null }
        } finally { billing.end() }
    }
}
