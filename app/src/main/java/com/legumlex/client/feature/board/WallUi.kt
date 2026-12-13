package com.legumlex.client.feature.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.legumlex.client.feature.finance.formatMoney

// REQ-103: the walls, as the owner's reference draws a paywall: a dark full screen, a plan-card style panel with list rows, one prominent
// action, short text, the longer words behind an Information icon. Used for the Counsel credit wall and the client's closed workspaces.

private val WallBg = Color(0xFF111111)
private val WallCard = Color(0xFF1B1B1B)
private val WallLine = Color(0xFF2C2C2C)
private val WallText = Color.White
private val WallMuted = Color(0xFFA3A19A)

/** The shared wall screen. [action] null draws no button ([note] then says why, e.g. Request Sent). [content] sits in the panel under the rows. */
@Composable
fun WallScreen(
    title: String, lead: String, rows: List<String>, info: String, action: String?, busy: Boolean, note: String?,
    onAction: () -> Unit, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxSize().background(WallBg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            onBack?.let { TextButton(it) { Text("Back", color = WallMuted) } }
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = WallText)
            if (lead.isNotBlank()) Text(lead, style = MaterialTheme.typography.bodyMedium, color = WallMuted)
            if (rows.isNotEmpty() || info.isNotBlank()) Column(Modifier.fillMaxWidth().clip(shape).background(WallCard).border(1.dp, WallLine, shape)) {
                rows.forEachIndexed { i, r ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(WallLine))
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = WallText, modifier = Modifier.size(20.dp))
                        Text(r, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = WallText)
                    }
                }
                if (info.isNotBlank()) {
                    if (rows.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(WallLine))
                    Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("More Information", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = WallMuted)
                        InfoTip(info, label = "More information")
                    }
                }
            }
            content()
            note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = WallText) }
            action?.let {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(8.dp)).background(if (busy) WallText.copy(alpha = 0.5f) else WallText)
                        .clickable(enabled = !busy, onClick = onAction),
                    contentAlignment = Alignment.Center,
                ) { Text(if (busy) "…" else it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.Black) }
            }
        }
    }
}

/** The primary action's words: the Onboarding Offer when there is one, else Load Credits. */
internal fun wallAction(offer: OnboardingOffer?): String = if (offer != null) "Load ${offer.credits}, Get ${offer.bonus} More" else "Load Credits"

/** The pack the primary action buys: the offer (checkout pack `welcome`), else the chosen pack, else the first. Null when there is nothing to buy. */
internal fun wallPick(offer: OnboardingOffer?, packs: List<PaywallPack>, chosen: String?): PaywallPack? =
    if (offer != null) PaywallPack(offer.key, offer.label, offer.credits, offer.price, "")
    else packs.firstOrNull { it.key == chosen } ?: packs.firstOrNull()

/**
 * The Counsel credit wall (REQ-103): shown in place of the whole workspace while the balance is under the line. It cannot be dismissed; the header
 * (workspace chooser, sign-out) stays. Buying goes through the credits checkout; once the payment settles the view is read again and the wall goes.
 */
@Composable
fun CounselWall() {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val view by BoardHub.view.collectAsState()
    val buyer = rememberPaywallBuyer()
    var packs by remember { mutableStateOf<List<PaywallPack>>(emptyList()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        repo.credits().onSuccess { c ->
            packs = c.packs.map { PaywallPack(it.key, it.label, it.credits, it.price, "") }
            BoardHub.applyBalance(c.balance)
            if (c.creditView !== CreditView.UNKNOWN) BoardHub.setView(c.creditView)
        }
    }
    val offer = view.offer
    val pick = wallPick(offer, packs, chosen)
    val rows = if (offer != null) listOf(
        "Load ${creditsLabel(offer.credits)} for ${formatMoney(offer.price, "₹")}",
        "We add ${creditsLabel(offer.bonus)} on top", "You start with ${creditsLabel(offer.total)}",
    ) else emptyList()
    WallScreen(
        title = if (offer != null) wallAction(offer) else "Load Credits",
        lead = view.paywall?.line?.takeIf { it.isNotBlank() } ?: "Your Counsel workspace opens at ${creditsLabel(view.wallBelow)}.",
        rows = rows, info = view.paywall?.message.orEmpty(),
        action = pick?.let { wallAction(offer) }, busy = buyer.buying != null || buyer.waiting, note = buyer.note,
        onAction = { pick?.let { buyer.buy(it) { tick++ } } },
    ) {
        if (offer == null) packs.forEach { k ->
            val on = (chosen ?: packs.firstOrNull()?.key) == k.key
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, if (on) WallText else WallLine, RoundedCornerShape(8.dp))
                    .clickable { chosen = k.key }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(if (on) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked, null, tint = WallText, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text("${k.label}, ${creditsLabel(k.credits)}", style = MaterialTheme.typography.titleSmall, color = WallText)
                    Text("${formatMoney(k.perCredit, "₹")} a credit", style = MaterialTheme.typography.bodySmall, color = WallMuted)
                }
                Text(formatMoney(k.price, "₹"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = WallText)
            }
        }
        if (buyer.waiting) TextButton({ buyer.settle() }) { Text("Waiting for your payment. Check Again", color = WallMuted) }
    }
}
