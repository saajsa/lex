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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Toll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.legumlex.client.feature.auth.DeskYellow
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
import com.legumlex.client.feature.counsel.VerifyBus
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.PageHeader
import com.legumlex.client.ui.components.StatusChip
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch

/**
 * Plan (REQ-118), the web's Plan page in the app: Your Plan and its state above a paywall (A3: benefits, a Plan / Small selector
 * with Play's price, the Play disclosure, one Subscribe / Start Free Trial button through Google Play only, Terms, Privacy, Restore Purchase). Manage and Cancel open Play's subscription centre. Shown only while the
 * server sends credit_view.plan; buying needs credit_view.plan.play.
 */
@Composable
fun BoardPlanScreen(onCredits: () -> Unit, onOpenCase: (Int) -> Unit = {}, onAddState: () -> Unit = {}) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    val view by BoardHub.view.collectAsState()
    val plan = view.plan
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // "Add A Case To Start" opens the normal add-by-case-number flow (never the hand-entry wizard, which is not released).
    var byNumber by remember { mutableStateOf(false) }
    if (byNumber) CaseNumberWizard(onClose = { byNumber = false }, onOpenCase = onOpenCase, onAdded = { _, bal ->
        byNumber = false
        BoardHub.applyBalance(bal)
        android.widget.Toast.makeText(context, "Case added.", android.widget.Toast.LENGTH_LONG).show()
        scope.launch { repo.credits().onSuccess { BoardHub.setView(it.creditView) } }
    })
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
        val offer = pickOffer(d.offers(), base, pp.offerId, p.trialFor(code)) ?: run { error = "This plan is not available in Google Play just now."; return }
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

    // REQ-144: the web's Turn On Checks, after a plan has ended; refused when the credits don't cover one.
    fun turnOnChecks() {
        busy = true; error = null
        scope.launch {
            repo.planChecks()
                .onSuccess { p -> if (p != null) BoardHub.setPlan(p) }
                .onFailure { e -> error = e.boardMessage(); PaywallBus.offer(e) { turnOnChecks() } }
            busy = false
        }
    }

    // Restore Purchase: owned Play purchases the server has not acknowledged go to it (as on sign-in).
    fun restore() {
        val pp = plan?.play ?: return
        busy = true; error = null
        scope.launch {
            val r = verifyPurchases(billing.owned().map { it.toPlay() }, pp.productId, "") { pid, bp, t -> repo.planPlay(pid, bp, t) }
            if (r == null) note = "No Purchase To Restore"
            else r.onSuccess { p -> p?.let { BoardHub.setPlan(it) }; note = null }.onFailure { error = it.boardMessage() }
            busy = false
        }
    }

    val offers = details?.offers().orEmpty()
    fun playPrice(code: String): String? = plan?.play?.basePlanIds?.get(code)?.let { b -> offers.firstOrNull { it.basePlanId == b && it.offerId == null }?.price }
    var picked by remember { mutableStateOf<String?>(null) }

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
        val live = plan.isLive()
        if (plan.status != "none" || plan.checksStopped) item { YourPlan(plan, plan.catalog.firstOrNull { it.code == plan.trialCode() }?.let { playPrice(it.code) ?: planRupees(it.price) }, playPrice(plan.code.orEmpty()), cancelling = busy, onCancel = ::cancel, onChecks = ::turnOnChecks) }
        // The selector starts on the counsel's own plan, else the main one.
        val sel = plan.catalog.firstOrNull { it.code == picked } ?: plan.catalog.firstOrNull { live && it.code == plan.code } ?: main ?: return@LazyColumn
        val trial = !live && plan.trialFor(sel.code)
        val trialPrice = plan.catalog.firstOrNull { it.code == plan.trialCode() }?.let { playPrice(it.code) ?: planRupees(it.price) }
        val selPrice = playPrice(sel.code)
        item {
            Text("Court Check On Every Case", Modifier.fillMaxWidth().padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground, textAlign = TextAlign.Center)
        }
        item { Benefits(sel.casesCap, onCredits) }
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lex.colors.muted).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                plan.catalog.forEach { c ->
                    PlanOption(c, playPrice(c.code) ?: planRupees(c.price), selected = c.code == sel.code, badge = if (plan.trialBadgeFor(c.code)) "${plan.trialDays} Days Free" else null, Modifier.weight(1f)) { picked = c.code }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${selPrice ?: planRupees(sel.price)} A Month, Including GST", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Text(planDisclosure(trial, trialPrice ?: selPrice ?: planRupees(sel.price), BoardDates.today().plusDays(plan.trialDays.toLong())),
                    style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, textAlign = TextAlign.Center)
            }
        }
        if (plan.trialStepsLeft().isNotEmpty()) item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val left = plan.trialStepsLeft()
                if ("verify" in left) LegumSecondaryButton("Verify Your Profile", { VerifyBus.show() })
                if ("case" in left) LegumSecondaryButton("Add A Case To Start", { byNumber = true })
            }
        }
        item {
            // REQ-118: a refused Subscribe shows the existing refusal (verification or approval), or the server's words, not the button.
            val refused = plan.subscribeRefusal
            when {
                live && plan.source == "play" -> LegumPrimaryButton("Manage In Google Play", { openPlay(context, plan.play?.productId) })
                live -> Unit   // trial, admin and website plans: Your Plan carries Cancel
                refused == "verify_required" || refused == "pending_approval" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { AwaitingApproval() }
                refused != null -> plan.subscribeRefusalMessage?.let { NoteLine(it) }
                planNeedsState(plan, trial) -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoteLine(STATE_NEEDED)
                    LegumPrimaryButton("Add Your State", onAddState)
                }
                else -> {
                    val checking = plan.play != null && !playChecked
                    LegumPrimaryButton(planCta(trial, sel.name, available = selPrice != null || checking), { subscribe(sel.code) }, enabled = !busy && selPrice != null)
                }
            }
        }
        item {
            val uri = LocalUriHandler.current
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton({ runCatching { uri.openUri(TERMS_URL) } }) { Text("Terms", style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground) }
                TextButton({ runCatching { uri.openUri(PRIVACY_URL) } }) { Text("Privacy", style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground) }
                if (plan.play != null) TextButton(::restore, enabled = !busy) { Text("Restore Purchase", style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground) }
            }
        }
    }
}

private const val TERMS_URL = "https://www.legumlex.com/website-terms"
private const val PRIVACY_URL = "https://www.legumlex.com/privacy"

/** The paywall's benefits: true features only, titles only (REQ-118); the case count follows the selected plan. */
internal fun planBenefits(cap: Int): List<String> = listOf(
    "Court Check For Up To ${casesLabel(cap)}", "Results And Alerts", "One Free Import", "Extras On Credits",
)

/** The primary button's words. */
internal fun planCta(trial: Boolean, name: String, available: Boolean): String = when {
    !available -> "Not Available Just Now"
    trial -> "Start Free Trial"
    else -> "Subscribe To $name"
}

/** The Play disclosure under the price line. */
internal fun planDisclosure(trial: Boolean, price: String, trialEnd: java.time.LocalDate): String =
    (if (trial) "Free until ${planDay(trialEnd)}, then $price a month. " else "") + "Auto-renews monthly until you cancel. Cancel anytime in Google Play settings."

@Composable
private fun Benefits(cap: Int, onCredits: () -> Unit) {
    val icons = listOf(Icons.Outlined.Gavel, Icons.Outlined.NotificationsNone, Icons.Outlined.FileUpload, Icons.Outlined.Toll)
    LexCard {
        planBenefits(cap).forEachIndexed { i, title ->
            val credits = i == 3
            Row(
                Modifier.fillMaxWidth().then(if (credits) Modifier.clickable(role = Role.Button, onClickLabel = "See Credits", onClick = onCredits) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icons[i], null, Modifier.size(22.dp), tint = Lex.colors.foreground)
                Text(title, Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(20.dp), tint = Lex.colors.foreground)
            }
        }
    }
}

@Composable
private fun PlanOption(c: PlanOffer, price: String, selected: Boolean, badge: String?, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(8.dp))
                .then(if (selected) Modifier.background(Lex.colors.card).border(1.dp, Lex.colors.foreground, RoundedCornerShape(8.dp)) else Modifier)
                .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(12.dp),
        ) {
            val ink = if (selected) Lex.colors.foreground else Lex.colors.secondaryForeground
            Text(c.name, style = MaterialTheme.typography.bodySmall, color = ink)
            Text(price, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink)
            Text("Up To ${casesLabel(c.casesCap)}", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
        }
        // Black on yellow, as the app's other gold marks.
        if (badge != null) Text(badge, Modifier.align(Alignment.TopEnd).padding(end = 8.dp).clip(RoundedCornerShape(4.dp)).background(DeskYellow).padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.Black)
    }
}

/** The base plan the last purchase was launched for (Play's answer does not say). */
private var chosenBasePlan: String? = null

@Composable
internal fun YourPlan(p: PlanView, mainPrice: String?, ownPrice: String?, cancelling: Boolean, onCancel: () -> Unit, onChecks: () -> Unit = {}) {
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
            } else {
                Text(if (p.status == "none") "You Are On Credits" else "Your ${p.name ?: "Plan"} " + (if (p.status == "on_hold") "Is On Hold" else "Ended ${planDay(p.periodEnd)}"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Line(if (p.checksStopped) CHECKS_STOPPED else "Each Court Check Uses Credits")
                if (p.checksStopped && p.subscribeRefusal == null) {
                    var turning by remember { mutableStateOf(false) }
                    if (turning) AlertDialog(
                        onDismissRequest = { turning = false },
                        title = { Text("Turn On Checks?") },
                        text = { Text(checksAsk(p)) },
                        confirmButton = { TextButton({ turning = false; onChecks() }) { Text("Turn On Checks", color = Lex.colors.foreground) } },
                        dismissButton = { TextButton({ turning = false }) { Text("Cancel", color = Lex.colors.foreground) } },
                        containerColor = Lex.colors.card,
                    )
                    LegumPrimaryButton("Turn On Checks", { turning = true }, Modifier.padding(top = 6.dp), enabled = !cancelling)
                    Line(checksPrice(p))
                }
                if (p.trialOn()) {
                    Line("${p.trialDays} Days Free, Ends ${planDay(BoardDates.today().plusDays(p.trialDays.toLong()))}")
                    if (mainPrice != null) Line("Then $mainPrice A Month Including GST To Continue")
                    Line("Once Per Enrolment Number")
                } else if (!p.trialAvailable && p.trialNeeds.isEmpty()) Line("Free Trial Used")
            }
        }
    }
}

@Composable
private fun Line(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)

internal const val CHECKS_STOPPED = "Court Checks Have Stopped. Your Cases And Orders Stay Open"

/** "2 Credits A Hearing", and the web's confirm sentence. */
internal fun checksPrice(p: PlanView): String = "${creditsTitle(p.checksCost)} A ${p.checksPer.replaceFirstChar { it.uppercase() }}"

internal fun checksAsk(p: PlanView): String = "Turn on court checks for your cases? Each " + (if (p.checksPer == "hearing") "hearing with news" else "check") +
    " costs ${creditsLabel(p.checksCost)}. Nothing is charged now."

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
