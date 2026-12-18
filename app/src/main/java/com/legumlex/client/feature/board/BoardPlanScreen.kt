package com.legumlex.client.feature.board

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import com.legumlex.client.feature.consultations.apiError
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.legumlex.client.feature.finance.formatMoney
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.PageHeader
import com.legumlex.client.ui.components.StatusChip
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch

/**
 * Plan (REQ-118), the web's Plan page in the app: Your Plan and its state, the Plan and Small cards with Play's price, and
 * Subscribe / Start Free Trial through Google Play only. Manage and Cancel open Play's subscription centre. Shown only while the
 * server sends credit_view.plan; buying needs credit_view.plan.play.
 */
@Composable
fun BoardPlanScreen(onCredits: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    val view by BoardHub.view.collectAsState()
    val plan = view.plan
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<ProductDetails?>(null) }
    var playChecked by remember { mutableStateOf(false) }
    val billing = remember { PlayBilling(context) }
    DisposableEffect(Unit) { onDispose { billing.end() } }

    // The screen reads the plan from the credits answer (also on a direct open).
    LaunchedEffect(Unit) { repo.credits().onSuccess { if (it.creditView !== CreditView.UNKNOWN) BoardHub.setView(it.creditView) }.onFailure { error = it.boardMessage() } }
    val play = plan?.play
    LaunchedEffect(play?.productId) {
        play ?: return@LaunchedEffect
        details = billing.product(play.productId); playChecked = true
    }
    // Play's answer after a launched purchase: a purchased plan goes to the server, which verifies and acknowledges it.
    LaunchedEffect(play?.productId) {
        play ?: return@LaunchedEffect
        billing.updates.collect { (r, list) ->
            when (r.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    if (list.any { it.purchaseState == com.android.billingclient.api.Purchase.PurchaseState.PENDING }) note = "Your Payment Is Pending In Google Play"
                    busy = true
                    verifyPurchases(list.map { it.toPlay() }, play.productId, chosenBasePlan.orEmpty()) { pid, bp, t -> repo.planPlay(pid, bp, t) }
                        ?.onSuccess { p -> p?.let { BoardHub.setPlan(it) }; error = null; note = null }
                        ?.onFailure { error = it.boardMessage() }
                    busy = false
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> Unit
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    // Owned in Play but not seen here: the restore path sends it.
                    busy = true
                    verifyPurchases(billing.owned().map { it.toPlay() }, play.productId, "") { pid, bp, t -> repo.planPlay(pid, bp, t) }
                        ?.onSuccess { p -> p?.let { BoardHub.setPlan(it) } }?.onFailure { error = it.boardMessage() }
                    busy = false
                }
                else -> error = "Google Play could not complete this. Please try again."
            }
        }
    }

    fun subscribe(code: String) {
        val p = plan ?: return; val pp = p.play ?: return; val d = details ?: return
        val base = pp.basePlanIds[code] ?: return
        val offer = pickOffer(d.offers(), base, pp.offerId, p.trialAvailable) ?: run { error = "This plan is not available in Google Play just now."; return }
        val activity = context.findActivity() ?: return
        error = null; chosenBasePlan = base
        val r = billing.launch(activity, d, offer.token, pp.accountId)
        if (r.responseCode != BillingClient.BillingResponseCode.OK && r.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) error = "Google Play could not open. Please try again."
    }

    // As the web's Cancel: trial, admin and website plans through the server; a Play plan (409 cancel_in_play) in Google Play.
    fun cancel() {
        busy = true; error = null
        scope.launch {
            repo.planCancel()
                .onSuccess { p -> if (p != null) BoardHub.setPlan(p) else repo.credits().onSuccess { BoardHub.setView(it.creditView) } }
                .onFailure { e ->
                    if (e.apiError().code == "cancel_in_play") openPlay(context, plan?.play?.productId)
                    else error = e.boardMessage()
                }
            busy = false
        }
    }

    val offers = details?.offers().orEmpty()
    fun playPrice(code: String): String? = plan?.play?.basePlanIds?.get(code)?.let { b -> offers.firstOrNull { it.basePlanId == b && it.offerId == null }?.price }

    LazyColumn(
        Modifier.fillMaxSize().background(Lex.colors.background),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { PageHeader(eyebrow = "Counsel", title = "Plan", plainEyebrow = true, actions = { InfoTip("A plan includes Court Check for your cases, billed monthly. Credits pay for the extras.", label = "About plans") }) }
        error?.let { e -> item { NoteLine(e, danger = true) } }
        note?.let { n -> item { NoteLine(n) } }
        if (plan == null) {
            item { NoteLine(if (error == null) "Loading…" else "Plans are not available just now.") }
            return@LazyColumn
        }
        val main = plan.catalog.firstOrNull { it.code == "plan50" } ?: plan.catalog.firstOrNull()
        val mainPrice = main?.let { playPrice(it.code) ?: planRupees(it.price) }
        item { YourPlan(plan, mainPrice, playPrice(plan.code.orEmpty()), cancelling = busy, onCancel = ::cancel) }
        if (plan.play != null && playChecked && details == null) item { Row(verticalAlignment = Alignment.CenterVertically) { Text("Not Available Just Now", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.secondaryForeground); InfoTip("Plans cannot be bought in the app just now. Please try again later.", label = "About plans in the app") } }
        plan.catalog.forEach { c ->
            item {
                val mine = plan.isLive() && plan.code == c.code
                val price = playPrice(c.code)
                PlanCard(c, price ?: planRupees(c.price), mine)
                // REQ-118: a refused Subscribe shows the existing refusal (verification or approval), or the server's words, not the button.
                val refused = plan.subscribeRefusal
                if (!plan.isLive() && refused != null) {
                    if (refused == "verify_required" || refused == "pending_approval") AwaitingApproval(Modifier.padding(top = 8.dp))
                    else plan.subscribeRefusalMessage?.let { NoteLine(it, modifier = Modifier.padding(top = 8.dp)) }
                } else if (!plan.isLive() && price != null) {
                    val trial = plan.trialAvailable && plan.play?.offerId != null
                    LegumPrimaryButton(if (trial) "Start Free Trial" else "Subscribe", { subscribe(c.code) }, Modifier.padding(top = 8.dp), enabled = !busy)
                }
            }
        }
        item {
            LexCard(title = "Extras Use Credits") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Order Copies", "Case Look-Ups, Update From Court And Add By CNR", "Cases Above Your Plan's Cap").forEach { Line(it) }
                    LegumSecondaryButton("See Credits", onCredits)
                }
            }
        }
        item {
            LexCard(title = "Cancelling") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(if (cancelInApp(plan)) "Cancel Online Here, Under Your Plan" else "Cancel In Google Play, Under Subscriptions", "A Free Trial Cancelled Before It Ends Is Not Charged", "Your Diary, Cases And Credits Stay").forEach { Line(it) }
                }
            }
        }
    }
}

/** The base plan the last purchase was launched for (Play's answer does not say). */
private var chosenBasePlan: String? = null

@Composable
private fun YourPlan(p: PlanView, mainPrice: String?, ownPrice: String?, cancelling: Boolean, onCancel: () -> Unit) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    val trial = p.status == "trial"
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(if (trial && p.source == "trial") "Cancel Trial?" else "Cancel Plan?") },
        text = { Text(cancelAsk(p)) },
        confirmButton = { TextButton({ asking = false; onCancel() }) { Text(if (trial && p.source == "trial") "Cancel Trial" else "Cancel Plan", color = Lex.colors.danger.softText) } },
        dismissButton = { TextButton({ asking = false }) { Text("Keep It", color = Lex.colors.foreground) } },
        containerColor = Lex.colors.card,
    )
    val live = p.isLive()
    val palette = when (p.status) { "active", "trial" -> Lex.colors.success; "grace", "on_hold" -> Lex.colors.warning; else -> null }
    LexCard(title = "Your Plan", trailing = {
        if (palette != null) StatusChip(planBadge(p.status), palette) else Text(planBadge(p.status), style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground)
    }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (live) {
                Text("${p.name.orEmpty()}: Court Check For Up To ${casesLabel(p.casesCap)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                val price = ownPrice ?: p.price?.let { planRupees(it) }.orEmpty()
                when {
                    p.status == "trial" && p.source != "trial" -> {
                        Line("Free Trial Ends ${planDay(p.periodEnd)}")
                        Line(if (p.renews) "First Charge Of $price Including GST On ${planDay(p.periodEnd)}, Then Monthly" else "Cancelled: Ends ${planDay(p.periodEnd)}, No Charge")
                    }
                    p.status == "trial" -> {
                        Line("Free Trial Ends ${planDay(p.periodEnd)}")
                        Line("No Card Taken, No Charge When It Ends")
                        if (mainPrice != null) Line("To Continue After, ${p.name.orEmpty()} Is $mainPrice A Month Including GST")
                    }
                    p.source == "admin" -> Line("Granted By Legum Lex Until ${planDay(p.periodEnd)}, No Charge")
                    else -> {
                        Line("$price A Month Including GST, Billed Monthly")
                        Line(if (p.renews) "Renews Automatically On ${planDay(p.periodEnd)} Until You Cancel" else "Cancelled: Ends ${planDay(p.periodEnd)}, Will Not Renew")
                    }
                }
                val used = minOf(p.casesUsed ?: 0, p.casesCap)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text("Cases On Court Check", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                    Text("$used Of ${p.casesCap} Included", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                }
                LinearProgressIndicator(progress = { if (p.casesCap > 0) used / p.casesCap.toFloat() else 0f }, Modifier.fillMaxWidth(), color = Lex.colors.foreground, trackColor = Lex.colors.border)
                val above = planAbove(p)
                if (above > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${casesLabel(above)} Above Your Cap: Uses Credits", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.warning.softText)
                    InfoTip("Your plan covers your first ${p.casesCap} cases on Court Check, oldest first. A case decided or disposed frees its place. Each case above the cap is checked with credits.", label = "About the cap")
                }
                if (cancelInApp(p)) LegumSecondaryButton(if (trial && p.source == "trial") "Cancel Trial" else "Cancel Plan", { asking = true }, Modifier.padding(top = 6.dp), enabled = !cancelling)
                else if (p.source == "play") LegumSecondaryButton("Manage Or Cancel In Google Play", { openPlay(context, p.play?.productId) }, Modifier.padding(top = 6.dp))
            } else {
                Text(if (p.status == "none") "You Are On Credits" else "Your ${p.name ?: "Plan"} Ended ${planDay(p.periodEnd)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Line("Each Court Check Uses Credits")
                if (p.trialAvailable && p.play?.offerId != null) {
                    Line("${p.trialDays} Days Free, Ends ${planDay(BoardDates.today().plusDays(p.trialDays.toLong()))}")
                    if (mainPrice != null) Line("Then $mainPrice A Month Including GST To Continue")
                    Line("Once Per Enrolment Number")
                } else if (!p.trialAvailable) Line("Free Trial Used")
            }
        }
    }
}

@Composable
private fun PlanCard(c: PlanOffer, price: String, mine: Boolean) {
    LexCard(title = c.name, borderColor = if (mine) Lex.colors.foreground else Lex.colors.border, trailing = { if (mine) StatusChip("Your Plan", Lex.colors.success) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(price, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Text(" / Month", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            }
            listOf("Court Check For Up To ${casesLabel(c.casesCap)}", "Price Includes GST", "Billed Monthly", "Renews Automatically Until You Cancel", "Cancel Anytime In Google Play").forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, Modifier.size(14.dp), tint = Lex.colors.secondaryForeground)
                    Text("  $t", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                }
            }
        }
    }
}

@Composable
private fun Line(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)

private fun casesLabel(n: Int) = "$n ${if (n == 1) "Case" else "Cases"}"

/** The web's ₹ figure: whole rupees without decimals ("₹399"), else two places, Indian grouping. */
internal fun planRupees(n: Double): String = if (n == Math.floor(n)) "₹" + formatMoney(n, "").substringBefore('.').trim() else formatMoney(n, "₹")

/** The web's confirm sentence for Cancel, by source. */
internal fun cancelAsk(p: PlanView): String = when {
    p.source == "razorpay" && p.status == "trial" -> "Cancel your plan? Nothing will be charged, and it ends on ${planDay(p.periodEnd)}."
    p.source == "razorpay" -> "Cancel your plan? It stays until ${planDay(p.periodEnd)} and does not renew."
    p.status == "trial" -> "Cancel your free trial? It ends now and cannot be started again for your enrolment number."
    else -> "Cancel this plan? It ends now."
}

/** Google Play's subscription centre: this product's page when known, else the list. */
private fun openPlay(context: android.content.Context, productId: String?) {
    val url = productId?.let { playManageUrl(it, context.packageName) } ?: "https://play.google.com/store/account/subscriptions"
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun android.content.Context.findActivity(): Activity? {
    var c: android.content.Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}
