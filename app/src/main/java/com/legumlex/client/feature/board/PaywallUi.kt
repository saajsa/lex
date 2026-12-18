package com.legumlex.client.feature.board

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.legumlex.client.feature.counsel.VerifyBus
import com.legumlex.client.feature.counsel.awaitsApproval
import com.legumlex.client.feature.counsel.canAddCertificate
import com.legumlex.client.feature.counsel.lockLabel
import com.legumlex.client.feature.finance.formatMoney
import com.legumlex.client.feature.workspace.WorkspaceSwitches
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Opens a page of the web (an invoice, a plan) in a browser tab. False when the phone has no browser or the address is empty. */
internal fun openOnWeb(context: Context, url: String): Boolean =
    url.isNotBlank() && runCatching { CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url)) }.isSuccess

/** A pay-first link (cases/pay/token) or an invoice page goes to the native checkout; anything else stays a browser tab. */
internal fun opensNativeCheckout(url: String): Boolean =
    com.legumlex.client.feature.finance.payTokenIn(url) != null || com.legumlex.client.feature.finance.CheckoutActivity.invoiceIn(url) != null

/** The paywall button's open: native checkout for pay links, else [openOnWeb]. */
internal fun openPaywallLink(context: Context, url: String): Boolean {
    if (!opensNativeCheckout(url)) return openOnWeb(context, url)
    com.legumlex.client.feature.finance.PayActivity.open(context, url); return true
}

/**
 * Buying a pack from a paywall, the app's way: pay first through the credits checkout (hosted pay page in a browser tab, no SDK, no
 * invoice until paid). Back in the app the order is asked about; once paid the balance follows and [onPaid] runs (the interrupted
 * action again). Shares the pending order's file with the Credits screen, so an order left unsettled is settled there.
 */
class PaywallBuyer(private val context: Context, private val scope: CoroutineScope) {
    private val repo = BoardRepository(context)
    private val store = PendingOrderStore(context.cacheDir)
    var buying by mutableStateOf<String?>(null)
    var waiting by mutableStateOf(false)
    var note by mutableStateOf<String?>(null)

    fun buy(p: PaywallPack, onPaid: () -> Unit) {
        if (buying != null || waiting) return
        buying = p.key; note = null; this.onPaid = onPaid
        scope.launch {
            repo.checkout(p.key, p.credits.takeIf { p.key == "custom" })
                .onSuccess {
                    if (openOnWeb(context, it.payUrl)) { store.put(PendingOrder(it.order, p.key, System.currentTimeMillis())); waiting = true }
                    else note = NO_BROWSER_NOTE
                }
                .onFailure { note = it.boardMessage() }
            buying = null
        }
    }

    private var onPaid: () -> Unit = {}

    /** Asks where the order stands (on coming back from the pay page, and by Check Again). */
    fun settle() {
        val p = store.get() ?: run { waiting = false; return }
        scope.launch {
            val res = repo.order(p.order)
            val r = res.getOrNull()
            if (r == null && orderGone(res.exceptionOrNull()?.let { (it as? retrofit2.HttpException)?.code() })) { store.clear(); waiting = false; note = EXPIRED_NOTE; return@launch }
            when (orderVerdict(r?.status)) {
                OrderVerdict.Paid -> {
                    store.clear(); waiting = false; note = null
                    repo.credits().onSuccess { BoardHub.applyBalance(it.balance) }
                    BoardHub.refresh(context)
                    onPaid()
                }
                OrderVerdict.Failed -> { store.clear(); waiting = false; note = EXPIRED_NOTE }
                OrderVerdict.Flagged -> { store.clear(); waiting = false; note = FLAGGED_NOTE }
                OrderVerdict.NotCompleted -> note = FAILED_NOTE
                OrderVerdict.Pending -> note = PENDING_NOTE
            }
        }
    }

    /** Let go of an order this buyer started (Not Now): the Credits screen settles it later. */
    fun leave() { waiting = false; note = null }
}

@Composable
fun rememberPaywallBuyer(): PaywallBuyer {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val buyer = remember { PaywallBuyer(context, scope) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && buyer.waiting) buyer.settle() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    return buyer
}

/**
 * The card every paywall shares: the title with its Information icon (the longer message), one short line, the packs as rows (each with its
 * own Buy and the price a credit) or the one primary action, and Not Now when [onClose] is given. [inline] draws it in the page (no Not Now).
 */
@Composable
fun PaywallCard(
    p: Paywall, buyer: PaywallBuyer, onPaid: () -> Unit, onCredits: () -> Unit, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val primary = primaryOf(p, WorkspaceSwitches.on("registry"))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
            if (p.message.isNotBlank() && p.message != p.line) InfoTip(p.message, label = "About ${p.title}")
        }
        if (p.line.isNotBlank()) Text(p.line, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground)
        buyer.note?.let { NoteLine(it, danger = true) }
        if (primary == Primary.Packs) p.packs.forEach { k -> PackRow(k, enabled = buyer.buying == null && !buyer.waiting, busy = buyer.buying == k.key) { buyer.buy(k, onPaid) } }
        if (buyer.waiting) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Waiting for your payment", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                TextButton({ buyer.settle() }) { Text("Check Again", color = Lex.colors.foreground) }
            }
        }
        // REQ-103 Amendment 2: the primary and Not Now share one row, primary first; alone, a button is full width
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (primary) {
                is Primary.Open -> LegumPrimaryButton(primary.label, { if (!openPaywallLink(context, primary.url)) buyer.note = NO_BROWSER_NOTE }, Modifier.weight(1f))
                Primary.Credits -> LegumPrimaryButton("Buy Credits", onCredits, Modifier.weight(1f))
                else -> Unit
            }
            onClose?.let { LegumSecondaryButton("Not Now", it, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PackRow(k: PaywallPack, enabled: Boolean, busy: Boolean, onBuy: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).border(1.dp, Lex.colors.border, shape).padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("${k.label}, ${creditsLabel(k.credits)}", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
            Text("${formatMoney(k.perCredit, "₹")} a credit", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
        }
        Text(formatMoney(k.price, "₹"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
        androidx.compose.material3.Button(
            onClick = onBuy, enabled = enabled, shape = RoundedCornerShape(8.dp),
            modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = "Buy ${k.label}" },
        ) { Text(if (busy) "…" else "Buy") }
    }
}

/**
 * The sheet, mounted once in the app's root: shows whatever [PaywallBus] was handed. Buy Credits with no packs goes to the Credits screen
 * ([onCredits]); a bought pack closes the sheet and runs the request's resume (the interrupted action again).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallHost(onCredits: () -> Unit) {
    val req by PaywallBus.request.collectAsState()
    val buyer = rememberPaywallBuyer()
    val r = req ?: return
    val close = { buyer.leave(); PaywallBus.dismiss() }
    // REQ-103 Amendment 3: the same drawer as the walls (one component): illustration, title, line, (i), packs or Custom Amount, one row of actions
    val context = LocalContext.current
    val view by BoardHub.view.collectAsState()
    var chosen by remember(r) { mutableStateOf<String?>(null) }
    val p = r.paywall
    val primary = primaryOf(p, WorkspaceSwitches.on("registry"))
    val onPaid = { PaywallBus.dismiss(); r.resume?.invoke(); Unit }
    val busy = buyer.buying != null || buyer.waiting
    val first: WallButton? = when (primary) {
        Primary.Packs -> p.packs.firstOrNull { it.key == chosen }.let { it ?: p.packs.firstOrNull() }?.let { k -> WallButton("Buy ${k.label}") { buyer.buy(k, onPaid) } }
        is Primary.Open -> WallButton(primary.label) { if (!openPaywallLink(context, primary.url)) buyer.note = NO_BROWSER_NOTE }
        Primary.Credits -> WallButton("Buy Credits") { close(); onCredits() }
        // REQ-116: a refusal for want of verification offers the certificate, while one can still be added.
        Primary.None -> if (p.code == "verify_required" || p.code == "pending_approval") BoardHub.notice.value.takeIf { it.canAddCertificate() }?.let { WallButton("Add Certificate") { close(); VerifyBus.show() } } else null
    }
    WallDrawer(close) {
        WallBody(
            title = p.title, lead = p.line, rows = emptyList(), info = p.message.takeIf { it != p.line }.orEmpty(),
            buttons = listOfNotNull(first, WallButton("Not Now", close)), busy = busy, note = buyer.note,
            art = if (p.action == "buy_credits") WallArtKind.Credits else WallArtKind.Registry,
            artBalance = p.balance ?: 0, artBelow = p.cost?.takeIf { it > 0 } ?: view.wallBelow,
        ) {
            if (primary == Primary.Packs) { if (p.firstLoadMatched) OfferRow(null); WallPackRows(p.packs, chosen, matched = p.firstLoadMatched) { chosen = it } }
            if (p.action == "buy_credits") view.custom?.let { c -> CustomLoadRow(c, DarkLoadLook, matched = p.firstLoadMatched, enabled = !busy, busy = buyer.buying == "custom") { n -> buyer.buy(customPack(c, n), onPaid) } }
            if (buyer.waiting) TextButton({ buyer.settle() }) { FitText("Waiting for your payment. Check Again", WallMuted, weight = FontWeight.Normal) }
        }
    }
}

/** True while the registration is under review: paid buttons give way to [AwaitingApproval] (the server refuses them with pending_approval). */
@Composable
fun awaitingApproval(): Boolean = BoardHub.notice.collectAsState().value.awaitsApproval()

/** What stands where a paid button would be while the registration is under review: a short state with an Information icon holding the server's words. */
@Composable
fun AwaitingApproval(modifier: Modifier = Modifier) {
    val n = BoardHub.notice.collectAsState().value
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        // REQ-116: the stage names its own word; Verify To Unlock opens the certificate sheet.
        val label = lockLabel(n?.state) ?: "Awaiting Approval"
        Box(if (n.canAddCertificate()) Modifier.clickable(role = Role.Button, onClickLabel = "Add Certificate") { VerifyBus.show() } else Modifier) {
            com.legumlex.client.ui.components.StatusChip(label, Lex.colors.neutral)
        }
        n?.message?.takeIf { it.isNotBlank() }?.let { InfoTip(it, label = "About approval") }
    }
}

/**
 * Under the Counsel header: the pending-approval state (the server's title, its words behind the Information icon), the trial left, and the
 * low or empty balance with Buy Credits (the server's card, packs included). Each shows only when the server's `credit_view` or account says so.
 */
@Composable
fun CreditBanners() {
    val view by BoardHub.view.collectAsState()
    val notice by BoardHub.notice.collectAsState()
    val pending = notice.awaitsApproval()
    if (view.wall) return   // REQ-103: the wall is the whole screen then
    @Composable fun Strip(text: String, tip: String?, danger: Boolean = false, action: (@Composable () -> Unit)? = null) {
        val tint = if (danger) Lex.colors.danger.softText else Lex.colors.mutedForeground
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (danger) Icons.Outlined.ErrorOutline else Icons.Outlined.Schedule, null, Modifier.size(16.dp), tint = tint)
                Spacer(Modifier.width(8.dp))
                Text(text, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint)
                tip?.takeIf { it.isNotBlank() }?.let { InfoTip(it, label = "More information") }
                action?.invoke()
            }
            HorizontalDivider(color = Lex.colors.border, thickness = 1.dp)
        }
    }
    if (pending) {
        notice?.let { n -> Strip(n.title.ifBlank { "Awaiting Approval" }, n.message) {
            if (n.canAddCertificate()) TextButton({ VerifyBus.show() }) { Text("Add Certificate", color = Lex.colors.foreground, fontWeight = FontWeight.SemiBold) }
        } }
        return
    }
    view.trial?.let { Strip(trialLine(it), view.importGate?.message) }
    val card = view.paywall
    if (card != null && view.state in setOf(CreditState.Low, CreditState.Exhausted)) {
        Strip(card.line.ifBlank { card.title }, card.message.takeIf { it != card.line }, danger = true) {
            TextButton({ PaywallBus.show(card) }) { Text(card.title, color = Lex.colors.danger.softText, fontWeight = FontWeight.SemiBold) }
        }
    }
}
