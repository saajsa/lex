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
import com.legumlex.client.feature.counsel.verifyAction
import com.legumlex.client.feature.counsel.verifyTitle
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

/** A paywall's state in the app: only the note a failed link open leaves (REQ-118: credits are not bought in the app). */
class PaywallBuyer {
    var note by mutableStateOf<String?>(null)

    /** Not Now: clear the note. */
    fun leave() { note = null }
}

@Composable
fun rememberPaywallBuyer(): PaywallBuyer = remember { PaywallBuyer() }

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
    val plain = paywallSells(p)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(paywallTitle(p), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
            if (!plain && p.message.isNotBlank() && p.message != p.line) InfoTip(p.message, label = "About ${p.title}")
        }
        val creditView = BoardHub.view.collectAsState().value
        val plans = plain && creditView.plan != null
        if (!plain && p.line.isNotBlank()) Text(p.line, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground)
        buyer.note?.let { NoteLine(it, danger = true) }
        // REQ-103 Amendment 2: the primary and Not Now share one row, primary first; alone, a button is full width
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // REQ-118: a credits refusal has no buy action; a plan, when the server offers one, is bought in the app (Play).
            if (plans) LegumPrimaryButton("See Plans", { onClose?.invoke(); BoardHub.openPlans() }, Modifier.weight(1f))
            if (primary is Primary.Open) LegumPrimaryButton(primary.label, { if (!openPaywallLink(context, primary.url)) buyer.note = NO_BROWSER_NOTE }, Modifier.weight(1f))
            onClose?.let { LegumSecondaryButton("Not Now", it, Modifier.weight(1f)) }
        }
    }
}

/**
 * The sheet, mounted once in the app's root: shows whatever [PaywallBus] was handed. A buy_credits refusal is a plain state, its title
 * only (REQ-118: credits are bought on the website only); [onCredits] is kept for the callers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallHost(onCredits: () -> Unit) {
    val req by PaywallBus.request.collectAsState()
    val buyer = rememberPaywallBuyer()
    val r = req ?: return
    val close = { buyer.leave(); PaywallBus.dismiss() }
    // REQ-103 Amendment 3: the same drawer as the walls (one component): illustration, title, line, (i), one row of actions
    val context = LocalContext.current
    val view by BoardHub.view.collectAsState()
    val p = r.paywall
    val primary = primaryOf(p, WorkspaceSwitches.on("registry"))
    val plain = paywallSells(p)
    val first: WallButton? = when (primary) {
        is Primary.Open -> WallButton(primary.label) { if (!openPaywallLink(context, primary.url)) buyer.note = NO_BROWSER_NOTE }
        // REQ-116: a refusal for want of verification offers the certificate, while one can still be added.
        Primary.None -> if (p.code == "verify_required" || p.code == "pending_approval") BoardHub.notice.value.takeIf { it.canAddCertificate() }?.let { WallButton(verifyAction(it)) { close(); VerifyBus.show() } }
            else if (plain && view.plan != null) WallButton("See Plans") { close(); BoardHub.openPlans() } else null
    }
    WallDrawer(close) {
        WallBody(
            title = paywallTitle(p), lead = if (plain) "" else p.line, rows = emptyList(), info = if (plain) "" else p.message.takeIf { it != p.line }.orEmpty(),
            buttons = listOfNotNull(first, WallButton("Not Now", close)), busy = false, note = buyer.note,
            art = if (p.action == "buy_credits") WallArtKind.Credits else WallArtKind.Registry,
            artBalance = p.balance ?: 0, artBelow = p.cost?.takeIf { it > 0 } ?: view.wallBelow,
        )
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
        Box(if (n.canAddCertificate()) Modifier.clickable(role = Role.Button, onClickLabel = verifyAction(n)) { VerifyBus.show() } else Modifier) {
            com.legumlex.client.ui.components.StatusChip(label, Lex.colors.neutral)
        }
        n?.message?.takeIf { it.isNotBlank() }?.let { InfoTip(it, label = "About approval") }
    }
}

/**
 * Under the Counsel header: the pending-approval state (the server's title, its words behind the Information icon), the trial left, and the
 * low or empty balance as a plain state (REQ-118: no buy action). Each shows only when the server's `credit_view` or account says so.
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
        // REQ-116 A4: the title says what is missing (certificate, PAN or both); the server's words stay behind the (i).
        notice?.let { n -> Strip(verifyTitle(n).ifBlank { "Awaiting Approval" }, n.message) {
            if (n.canAddCertificate()) TextButton({ VerifyBus.show() }) { Text(verifyAction(n), color = Lex.colors.foreground, fontWeight = FontWeight.SemiBold) }
        } }
        return
    }
    val trialBar = trialBarLine(view.plan)
    if (trialBar != null) {
        // Owner 2026-12-20: plan-based model; an open plan trial is the one bar at any balance, replacing the credit strips. Neutral, with See Plans.
        Strip(trialBar, null) { TextButton({ BoardHub.openPlans() }) { Text("See Plans", color = Lex.colors.foreground, fontWeight = FontWeight.SemiBold) } }
        return
    }
    // REQ-118: the import gate's own words ask for a purchase; the tip says only that import is not open yet.
    view.trial?.let { Strip(trialLine(it), view.importGate?.let(::paywallTitle)) }
    val card = view.paywall
    if (card != null && view.state in setOf(CreditState.Low, CreditState.Exhausted)) {
        // REQ-118: a plain state, no buy action (credits are bought on the website only).
        Strip(if (view.state == CreditState.Low && paywallSells(card)) "Credits Running Low" else paywallTitle(card), null, danger = true) {
            if (paywallSells(card) && view.plan != null) TextButton({ BoardHub.openPlans() }) { Text("See Plans", color = Lex.colors.danger.softText, fontWeight = FontWeight.SemiBold) }
        }
    }
}
