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
import androidx.compose.ui.text.style.TextDecoration
import com.legumlex.client.feature.auth.DeskYellow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import com.legumlex.client.feature.consultations.apiError
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
 * Plan (REQ-118), the web's Plan page in the app: Your Plan and its state above a paywall (A3: benefits, a plan selector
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
    // Why no sheet opened, or what Google answered: shown by the button, until the next press.
    var refusal by remember { mutableStateOf<String?>(null) }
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
    // A refusal from Google, from the sheet or from the launch itself.
    suspend fun refused(code: Int, debug: String, words: String) {
        val pp = BoardHub.view.value.plan?.play ?: return
        val test = BoardHub.view.value.plan?.test == true
        if (code != BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            if (test) refusal = googleAnswer(code, debug) else error = words
            return
        }
        // Owned in Play but not seen here: the restore path sends this counsel's own.
        busy = true
        val owned = billing.owned().map { it.toPlay() }
        val r = verifyPurchases(owned, pp.productId, "", pp.accountId) { pid, bp, t -> repo.planPlay(pid, bp, t) }
        r?.onSuccess { p -> p?.let { BoardHub.setPlan(it) } }?.onFailure { error = it.boardMessage() }
        if (r == null) {
            if (test) refusal = googleAnswer(code, debug)
            else if (owned.none { it.account == pp.accountId }) refusal = OTHER_COUNSEL + NOT_CHARGED
            else error = words
        }
        busy = false
    }
    // Play's answer after a launched purchase: a purchased plan goes to the server, which verifies and acknowledges it.
    LaunchedEffect(play?.productId) {
        play ?: return@LaunchedEffect
        billing.updates.collect { (r, list) ->
            when (r.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    if (list.any { it.purchaseState == com.android.billingclient.api.Purchase.PurchaseState.PENDING }) note = "Your Payment Is Pending In Google Play"
                    busy = true
                    verifyPurchases(list.map { it.toPlay() }, play.productId, chosenBasePlan.orEmpty(), play.accountId) { pid, bp, t -> repo.planPlay(pid, bp, t) }
                        ?.onSuccess { p -> p?.let { BoardHub.setPlan(it) }; error = null; note = null }
                        ?.onFailure { error = it.boardMessage() }
                    busy = false
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> Unit
                else -> refused(r.responseCode, r.debugMessage, "Google Play could not complete this. Please try again.")
            }
        }
    }

    /** [mode]: Play's replacement mode when this is a change, null for a purchase. */
    fun open(base: String, offer: PlayOffer, mode: String? = null) {
        val pp = plan?.play ?: return; val d = details ?: return
        val activity = context.findActivity() ?: return
        error = null; refusal = null; busy = true
        scope.launch {
            var answer: com.android.billingclient.api.BillingResult? = null
            refusal = openSheet({ billing.owned().map { it.toPlay() } }, pp.productId, pp.accountId, change = mode != null) { old ->
                chosenBasePlan = base
                answer = billing.launch(activity, d, offer.token, pp.accountId, old?.let { it to mode!! })
            }
            busy = false
            answer?.takeIf { it.responseCode != BillingClient.BillingResponseCode.OK && it.responseCode != BillingClient.BillingResponseCode.USER_CANCELED }
                ?.let { refused(it.responseCode, it.debugMessage, "Google Play could not open. Please try again.") }
        }
    }

    // An older server: the plan by code, from the catalog.
    fun subscribe(code: String, trial: Boolean) {
        val pp = plan?.play ?: return
        val base = pp.basePlanIds[code] ?: return
        val offer = pickOffer(details?.offers().orEmpty(), base, pp.offerId, trial) ?: run { error = "This plan is not available in Google Play just now."; return }
        open(base, offer)
    }

    // REQ-145: buy a tile, or replace the running purchase with it.
    fun take(tile: PlanTile, offer: PlayOffer, mode: String?) = open(tile.basePlanId, offer, mode.takeIf { tile.action == "change" })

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
        busy = true; error = null; refusal = null
        scope.launch {
            val owned = billing.owned().map { it.toPlay() }
            val other = otherCounsel(owned, pp.productId, pp.accountId)
            if (other) refusal = OTHER_COUNSEL
            val r = verifyPurchases(owned, pp.productId, "", pp.accountId) { pid, bp, t -> repo.planPlay(pid, bp, t) }
            if (r == null) note = if (other) null else "No Purchase To Restore"
            else r.onSuccess { p -> p?.let { BoardHub.setPlan(it) }; note = null }.onFailure { error = it.boardMessage() }
            busy = false
        }
    }

    val offers = details?.offers().orEmpty()
    LaunchedEffect(offers, plan?.plans) {
        plan?.plans?.forEach { t ->
            if (tileSale(t, offers, playChecked, false).sale == Sale.OTHER_PRICE) android.util.Log.w("PlanBilling", "Play price differs from the server's for ${t.basePlanId}")
        }
    }
    PlanPage(
        plan, offers, playChecked, busy, error, note, onCredits, onAddState, onAddCase = { byNumber = true },
        onSubscribe = ::subscribe, onTake = ::take, onContinue = { c, o -> open(c.basePlanId, o, c.mode) }, onCancel = ::cancel, onChecks = ::turnOnChecks, onRestore = ::restore,
        onManage = { openPlay(context, plan?.play?.productId) }, refusal = refusal,
    )
}

/** The screen as drawn, from what the server and Play said. */
@Composable
internal fun PlanPage(
    plan: PlanView?, offers: List<PlayOffer>, playChecked: Boolean, busy: Boolean, error: String?, note: String?,
    onCredits: () -> Unit = {}, onAddState: () -> Unit = {}, onAddCase: () -> Unit = {},
    onSubscribe: (String, Boolean) -> Unit = { _, _ -> }, onTake: (PlanTile, PlayOffer, String?) -> Unit = { _, _, _ -> },
    onCancel: () -> Unit = {}, onChecks: () -> Unit = {}, onRestore: () -> Unit = {}, onManage: () -> Unit = {},
    startOn: String? = null, startAsking: Boolean = false, refusal: String? = null,
    onContinue: (PlanContinue, PlayOffer) -> Unit = { _, _ -> },
) {
    // Google's formatted price, only while it is the server's price.
    fun playPrice(code: String): String? {
        val server = plan?.let { planList(it) }?.firstOrNull { it.code == code }?.price ?: return null
        val base = plan.play?.basePlanIds?.get(code) ?: return null
        return offers.firstOrNull { it.basePlanId == base && it.offerId == null }?.takeIf { priceAgrees(it, server) }?.price
    }
    // Play has the server's trial offer, free, for this plan.
    fun freeInPlay(code: String): Boolean = plan?.play?.let { pp -> offers.any { it.basePlanId == pp.basePlanIds[code] && it.offerId == pp.offerId && it.free } } == true
    var picked by remember { mutableStateOf(startOn) }
    var way by remember(picked) { mutableStateOf(0) }   // the chosen way up, the first one to start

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
        val live = plan.isLive()
        val running = plan.running()
        // A failed payment is put right in Google Play.
        val fixPayment = plan.source == "play" && plan.status in setOf("grace", "on_hold")
        val tiles = plan.plans
        if (tiles == null) {
            // An older server: the screen as before, from the catalog.
            val plans = planList(plan)
            val main = plan.catalog.firstOrNull()
            val trialPrice = plan.catalog.firstOrNull { it.code == plan.trialPlan }?.let { playPrice(it.code) ?: planRupees(it.price) }
            if (plan.status != "none" || plan.checksStopped) item { YourPlan(plan, trialPrice, playPrice(plan.code.orEmpty()), cancelling = busy, onCancel = onCancel, onChecks = onChecks, trialShown = plan.trialPlan?.let(::freeInPlay) == true, offers = offers, onContinue = onContinue) }
            // The selector starts on the counsel's own plan, else the main one.
            val sel = plans.firstOrNull { it.code == picked } ?: plans.firstOrNull { live && it.code == plan.code } ?: main ?: return@LazyColumn
            val trial = !live && plan.trialFor(sel.code) && freeInPlay(sel.code)
            val selPrice = playPrice(sel.code)
            item { Headline() }
            item { Benefits(sel.casesCap, onCredits) }
            item {
                PlanSelector {
                    plans.forEach { c ->
                        val badge = plan.trialBadgeFor(c.code) && plan.trialStepsLeft().isEmpty() && freeInPlay(c.code)
                        PlanOption(c, playPrice(c.code) ?: planRupees(c.price), selected = c.code == sel.code, badge = if (badge) "${plan.trialDays} Days Free" else null, Modifier.weight(1f)) { picked = c.code }
                    }
                }
            }
            item {
                Centered {
                    PriceLine("${selPrice ?: planRupees(sel.price)} A Month, Including GST")
                    Small(planDisclosure(trial, trialPrice ?: selPrice ?: planRupees(sel.price), BoardDates.today().plusDays(plan.trialDays.toLong())))
                }
            }
            val left = plan.trialStepsLeft()
            val stepsFirst = !live && left.isNotEmpty() && sel.code == plan.trialPlan
            if (left.isNotEmpty() && !stepsFirst) item { TrialSteps(left, onAddCase) }
            item {
                // REQ-118: a refused Subscribe shows the existing refusal (verification or approval), or the server's words, not the button.
                if (running) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoteLine(CHANGE_AFTER_CANCEL)
                    if (plan.source == "play") LegumPrimaryButton("Manage In Google Play", onManage)
                } else if (stepsFirst) TrialFirst(plan.trialDays, left, onAddCase) {
                    when {
                        plan.subscribeRefusal != null -> Refused(plan)
                        planNeedsState(plan, false) -> NeedsState(onAddState, quiet = true)
                        else -> LegumSecondaryButton("Subscribe Now For ${selPrice ?: planRupees(sel.price)}", { onSubscribe(sel.code, false) }, enabled = !busy && selPrice != null)
                    }
                } else when {
                    plan.subscribeRefusal != null -> Refused(plan)
                    planNeedsState(plan, trial) -> NeedsState(onAddState)
                    else -> LegumPrimaryButton(planCta(trial, sel.name, available = selPrice != null || (plan.play != null && !playChecked)), { onSubscribe(sel.code, trial) }, enabled = !busy && selPrice != null)
                }
            }
        } else {
            if (plan.status != "none" || plan.checksStopped) item { YourPlan(plan, null, null, cancelling = busy, onCancel = onCancel, onChecks = onChecks, trialShown = false, offers = offers, onContinue = onContinue) }
            val steps = plan.trialStepsLeft()
            val sel = tiles.firstOrNull { it.code == picked } ?: tiles.firstOrNull { it.action == "own" }
                ?: tiles.firstOrNull { it.recommended } ?: tiles.firstOrNull()
            if (sel == null) item { NoteLine("Plans are not available just now.") }
            else {
                val s = tileSale(sel, offers, playChecked, steps.isNotEmpty())
                item { Headline() }
                item {
                    PlanSelector {
                        tiles.forEach { t ->
                            val ts = tileSale(t, offers, playChecked, steps.isNotEmpty())
                            val price = when {
                                t.action == "own" && plan.own != null -> planRupees(plan.own.price)
                                ts.sale == Sale.OK -> ts.offer!!.price
                                else -> planRupees(t.price)
                            }
                            PlanOption(PlanOffer(t.code, t.name, t.price, t.cases), price, selected = t.code == sel.code,
                                badge = if (t.action == "own") "Your Plan" else ts.badge, Modifier.weight(1f)) { picked = t.code }
                        }
                    }
                }
                item {
                    Centered {
                        PriceLine(if (s.sale == Sale.OK && sel.action != "own") "${s.offer!!.price} A Month" else sel.priceText)
                        if (sel.note.isNotBlank()) Small(sel.note)
                    }
                }
                if (sel.included.isNotEmpty()) item { Included(sel.included) }
                val offered = (sel.action == "change" && plan.changesOpen) || (!running && sel.action == "buy")
                val change = sel.change?.takeIf { offered && sel.action == "change" }
                val chosen = change?.ways?.let { it.getOrNull(way) ?: it.firstOrNull() }
                val changeText = chosen?.text ?: change?.text
                val mode = chosen?.mode ?: change?.mode
                val stepsFirst = sel.trialText != null && steps.isNotEmpty() && s.sale != Sale.OTHER_PRICE
                if (offered && s.sale != Sale.OTHER_PRICE) item {
                    Centered {
                        if (s.trial && !stepsFirst) {
                            plan.trialTerms.forEach { Small(it) }
                            Small("Cancel anytime in Google Play settings.")
                        } else Small(planDisclosure(false, "", BoardDates.today()))
                        change?.let { c ->
                            if (c.ways.isNotEmpty()) Ways(c.ways, way) { way = it }
                            PriceLine(changeText.orEmpty())
                            c.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.warning.softText, textAlign = TextAlign.Center) }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        var asking by remember(sel.code) { mutableStateOf(startAsking) }
                        if (asking) AlertDialog(
                            onDismissRequest = { asking = false },
                            title = { Text("Change Plan?") },
                            text = { Text(listOfNotNull(changeText, change?.warning).joinToString("\n\n")) },
                            confirmButton = { TextButton({ asking = false; s.offer?.let { onTake(sel, it, mode) } }) { Text("Continue", color = Lex.colors.foreground) } },
                            dismissButton = { TextButton({ asking = false }) { Text("Keep It", color = Lex.colors.foreground) } },
                            containerColor = Lex.colors.card,
                        )
                        if (stepsFirst && !running) TrialFirst(plan.trialDays, steps, onAddCase) {
                            val base = offers.firstOrNull { it.basePlanId == sel.basePlanId && it.offerId == null }
                            when {
                                plan.subscribeRefusal != null -> Refused(plan)
                                !offered -> sel.reason?.let { NoteLine(it) }
                                planNeedsState(plan, false) -> NeedsState(onAddState, quiet = true)
                                else -> LegumSecondaryButton("Subscribe Now For ${s.offer?.takeIf { s.sale == Sale.OK }?.price ?: planRupees(sel.price)}",
                                    { base?.let { onTake(sel, it, mode) } }, enabled = !busy && s.sale == Sale.OK)
                            }
                        } else when {
                            !running && plan.subscribeRefusal != null -> Refused(plan)
                            !offered -> {
                                (sel.reason ?: CHANGE_AFTER_CANCEL.takeIf { running })?.let { NoteLine(it) }
                                if (fixPayment) LegumPrimaryButton("Manage In Google Play", onManage)
                            }
                            plan.subscribeRefusal != null -> Refused(plan)
                            s.sale == Sale.OTHER_PRICE -> NoteLine(CANT_BUY)
                            planNeedsState(plan, s.trial) -> NeedsState(onAddState)
                            else -> LegumPrimaryButton(
                                if (sel.action == "change" && s.sale != Sale.NOT_IN_PLAY) "Change To ${sel.name}" else planCta(s.trial, sel.name, available = s.sale != Sale.NOT_IN_PLAY),
                                { if (sel.action == "change") asking = true else s.offer?.let { onTake(sel, it, null) } },
                                enabled = !busy && s.sale == Sale.OK,
                            )
                        }
                        if ((fixPayment && offered) || (!fixPayment && live && plan.source == "play")) LegumSecondaryButton("Manage In Google Play", onManage)
                    }
                }
            }
        }
        refusal?.let { r -> item { NoteLine(r, danger = true) } }
        item {
            val uri = LocalUriHandler.current
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton({ runCatching { uri.openUri(TERMS_URL) } }) { Text("Terms", style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground) }
                TextButton({ runCatching { uri.openUri(PRIVACY_URL) } }) { Text("Privacy", style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground) }
                if (plan.play != null) TextButton(onRestore, enabled = !busy) { Text("Restore Purchase", style = MaterialTheme.typography.labelMedium, color = Lex.colors.secondaryForeground) }
            }
        }
    }
}

@Composable
private fun Headline() = Text("Court Check On Every Case", Modifier.fillMaxWidth().padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall,
    fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground, textAlign = TextAlign.Center)

@Composable
private fun PlanSelector(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lex.colors.muted).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)

@Composable
private fun Centered(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), content = content)

@Composable
private fun PriceLine(t: String) = Text(t, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground, textAlign = TextAlign.Center)

@Composable
private fun Small(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, textAlign = TextAlign.Center)

@Composable
private fun TrialSteps(left: List<String>, onAddCase: () -> Unit) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if ("verify" in left) LegumSecondaryButton("Verify Your Profile", { VerifyBus.show() })
    if ("case" in left) LegumSecondaryButton("Add A Case To Start", onAddCase)
}

@Composable
private fun Refused(p: PlanView) {
    if (p.subscribeRefusal == "verify_required" || p.subscribeRefusal == "pending_approval") Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { AwaitingApproval() }
    else p.subscribeRefusalMessage?.let { NoteLine(it) }
}

@Composable
private fun NeedsState(onAddState: () -> Unit, quiet: Boolean = false) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    NoteLine(STATE_NEEDED)
    if (quiet) LegumSecondaryButton("Add Your State", onAddState) else LegumPrimaryButton("Add Your State", onAddState)
}

/** A trial that still waits for steps: finishing them comes first, paying now is the quiet choice. */
@Composable
private fun TrialFirst(days: Int, left: List<String>, onAddCase: () -> Unit, pay: @Composable () -> Unit) {
    fun go(step: String) = if (step == "verify") VerifyBus.show() else onAddCase()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Centered {
            PriceLine("$days days free once you finish this:")
            left.forEach { s -> TextButton({ go(s) }) { Text(if (s == "verify") "Verify Your Profile" else "Add A Case To Start", color = Lex.colors.foreground, textDecoration = TextDecoration.Underline) } }
        }
        LegumPrimaryButton("Finish The Steps", { go(left.first()) })
        pay()
    }
}

/** The ways to go up, as a choice. */
@Composable
private fun Ways(ways: List<PlanWay>, chosen: Int, onPick: (Int) -> Unit) = Column(Modifier.fillMaxWidth()) {
    ways.forEachIndexed { i, w ->
        Row(Modifier.fillMaxWidth().selectable(i == chosen, role = Role.RadioButton) { onPick(i) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(i == chosen, null, colors = RadioButtonDefaults.colors(selectedColor = Lex.colors.foreground))
            Text(w.label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
        }
    }
}

/** The server's "Included" lines. */
@Composable
private fun Included(lines: List<String>) = LexCard(title = "Included") {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        lines.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(l, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(20.dp), tint = Lex.colors.foreground)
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
internal fun YourPlan(p: PlanView, mainPrice: String?, ownPrice: String?, cancelling: Boolean, onCancel: () -> Unit, onChecks: () -> Unit = {}, trialShown: Boolean = p.trialOn(), offers: List<PlayOffer> = emptyList(), onContinue: (PlanContinue, PlayOffer) -> Unit = { _, _ -> }) {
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
                val own = p.own
                Text(if (own != null) own.name else "${p.name.orEmpty()}: Court Check For Up To ${casesLabel(p.casesCap)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                own?.included?.forEach { Line(it) }
                val price = own?.let { planRupees(it.price) } ?: ownPrice ?: p.price?.let { planRupees(it) }.orEmpty()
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
                    paymentLine(p) != null -> {
                        Line("$price A Month Including GST, Billed Monthly")
                        Line(paymentLine(p)!!)
                    }
                    else -> {
                        Line("$price A Month Including GST, Billed Monthly")
                        Line(if (p.renews) "Renews Automatically On ${planDay(p.periodEnd)} Until You Cancel" else "Cancelled: Ends ${planDay(p.periodEnd)}, Will Not Renew")
                    }
                }
                p.own?.next?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground) }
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
                own?.again?.let { c ->
                    val offer = offers.firstOrNull { it.basePlanId == c.basePlanId && it.offerId == null }
                    var going by remember { mutableStateOf(false) }
                    if (going) AlertDialog(
                        onDismissRequest = { going = false },
                        title = { Text("Continue Plan?") },
                        text = { Text(listOfNotNull(c.text, c.warning).joinToString("\n\n")) },
                        confirmButton = { TextButton({ going = false; offer?.let { onContinue(c, it) } }) { Text("Continue", color = Lex.colors.foreground) } },
                        dismissButton = { TextButton({ going = false }) { Text("Not Now", color = Lex.colors.foreground) } },
                        containerColor = Lex.colors.card,
                    )
                    Text(c.text, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                    c.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.warning.softText) }
                    LegumPrimaryButton(c.button, { going = true }, enabled = !cancelling && offer != null)
                }
                if (cancelInApp(p)) LegumSecondaryButton(if (trial && p.source == "trial") "Cancel Trial" else "Cancel Plan", { asking = true }, Modifier.padding(top = 6.dp), enabled = !cancelling)
            } else {
                Text(if (p.status == "none") "You Are On Credits" else "Your ${p.name ?: "Plan"} " + (if (p.status == "on_hold") "Is On Hold" else "Ended ${planDay(p.periodEnd)}"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                paymentLine(p)?.let { Line(it) }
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
                if (trialShown) {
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
