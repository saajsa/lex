package com.legumlex.client.feature.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.finance.formatMoney

// REQ-103: the walls, as the owner's reference draws a paywall: a dark full screen, one illustration from the clerk's desk at the top
// (WallArt, played once), the title and one short line, a plan card of list rows, the longer words behind an Information icon, and one
// prominent action. The chrome stays quiet; the yellow lives only in the illustration.

internal val WallBg = Color(0xFF121211)
internal val WallCard = Color(0xFF1B1A18)
internal val WallLine = Color(0xFF2B2A27)
internal val WallText = Color(0xFFF2F0EA)
internal val WallMuted = Color(0xFFA3A19A)
private val WallDanger = Color(0xFFE59C93)

/** One button on a wall; the first is the primary (filled), the rest are quiet outlines. All sit in one row. */
data class WallButton(val label: String, val onClick: () -> Unit)

/** A tiny press: the button sinks to 97 % while held. */
@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120, easing = WallEase), label = "press")
    return this.graphicsLayer { scaleX = k; scaleY = k }
}

@Composable
private fun WallActionButton(label: String, primary: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.pressScale(src).heightIn(min = 52.dp).clip(shape)
            .then(if (primary) Modifier.background(if (busy) WallText.copy(alpha = 0.5f) else WallText) else Modifier.border(1.dp, WallLine, shape))
            .clickable(interactionSource = src, indication = null, enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (busy && primary) "…" else label, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold, color = if (primary) Color.Black else WallText, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * The shared wall screen. [art] is its illustration ([artFill] the credits meter's level). [buttons] empty draws no button ([note] then says
 * why, e.g. Request Sent). [header] sits under the lead (the counsel's balance); [content] sits under the plan card.
 */
@Composable
fun WallScreen(
    title: String, lead: String, rows: List<String>, info: String, buttons: List<WallButton>, busy: Boolean, note: String?,
    art: WallArtKind?, artFill: Float = 0f,
    header: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxSize().background(WallBg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
            art?.let { WallArt(it, WallText.copy(alpha = 0.88f), Modifier.padding(vertical = 8.dp), height = 184.dp, fill = artFill) }
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = WallText)
            if (lead.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(lead, style = MaterialTheme.typography.bodyLarge, color = WallMuted) }
            header()
            if (rows.isNotEmpty() || info.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth().clip(shape).background(WallCard).border(1.dp, WallLine, shape)) {
                    rows.forEachIndexed { i, r ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(WallLine))
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Outlined.Check, null, tint = WallMuted, modifier = Modifier.size(18.dp))
                            Text(r, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = WallText)
                        }
                    }
                    if (info.isNotBlank()) {
                        if (rows.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(WallLine))
                        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("More Information", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = WallMuted)
                            InfoTip(info, label = "More information")
                        }
                    }
                }
            }
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
            Spacer(Modifier.height(20.dp))
            note?.let { Text(it, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = WallText) }
            // Amendment 2: several actions share one row (primary first, equal widths, labels wrap to two lines); one action is full width
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                buttons.forEachIndexed { i, b -> WallActionButton(b.label, primary = i == 0, busy = busy, modifier = Modifier.weight(1f).fillMaxHeight(), onClick = b.onClick) }
            }
        }
    }
}

/** The colours a [CustomLoadRow] draws with: the dark wall's, or the light Credits screen's. */
data class CustomLoadLook(val text: Color, val muted: Color, val line: Color, val danger: Color, val button: Color, val buttonText: Color)

internal val DarkLoadLook = CustomLoadLook(WallText, WallMuted, WallLine, WallDanger, WallText, Color.Black)

/**
 * REQ-103 A1, Custom Amount: any whole number of credits from [CustomLoad.min] to [CustomLoad.max]. The price follows the typed number
 * (round(per_credit x credits, 2), as the server prices it); Load is enabled only for a number in range. The server checks again (422
 * custom_out_of_range, its message naming min and max).
 */
@Composable
fun CustomLoadRow(c: CustomLoad, look: CustomLoadLook, enabled: Boolean, busy: Boolean, onLoad: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    val n = customCredits(text, c)
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, look.line, shape).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Custom Amount", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = look.text)
            InfoTip("Load any whole number of credits from ${creditsText(c.min)} to ${creditsText(c.max)}, at ${formatMoney(c.perCredit, "₹")} a credit, GST included.", label = "About a custom amount")
        }
        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                BasicTextField(
                    value = text, onValueChange = { v -> text = v.filter(Char::isDigit).take(7) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = TextStyle(color = look.text, fontSize = 22.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(look.text),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Credits to load" },
                    decorationBox = { inner ->
                        Box { if (text.isEmpty()) Text(creditsText(c.min), fontSize = 22.sp, color = look.muted.copy(alpha = 0.5f)); inner() }
                    },
                )
                val hint = when {
                    n != null -> "${creditsLabel(n)} for ${formatMoney(customPrice(c, n), "₹")}"
                    else -> "${creditsText(c.min)} to ${creditsText(c.max)} credits"
                }
                Text(hint, style = MaterialTheme.typography.bodySmall, color = if (text.isNotEmpty() && n == null) look.danger else look.muted)
            }
            val src = remember { MutableInteractionSource() }
            val on = enabled && !busy && n != null
            Box(
                Modifier.pressScale(src).width(88.dp).heightIn(min = 44.dp).clip(shape)
                    .background(if (on) look.button else look.button.copy(alpha = 0.3f))
                    .clickable(interactionSource = src, indication = null, enabled = on) { n?.let(onLoad) },
                contentAlignment = Alignment.Center,
            ) { Text(if (busy) "…" else "Load", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = look.buttonText) }
        }
    }
}

/** The primary action's words: the Onboarding Offer when there is one, else Load Credits. */
internal fun wallAction(offer: OnboardingOffer?): String = if (offer != null) "Load ${offer.credits}, Get ${offer.bonus} More" else "Load Credits"

/** The pack the primary action buys: the offer (checkout pack `welcome`), else the chosen pack, else the first. Null when there is nothing to buy. */
internal fun wallPick(offer: OnboardingOffer?, packs: List<PaywallPack>, chosen: String?): PaywallPack? =
    if (offer != null) PaywallPack(offer.key, offer.label, offer.credits, offer.price, "")
    else packs.firstOrNull { it.key == chosen } ?: packs.firstOrNull()

/** The custom load as a pack for the buyer (checkout pack `custom` with `credits`). */
internal fun customPack(c: CustomLoad, n: Int) = PaywallPack("custom", "Custom Load", n, customPrice(c, n), "")

/** The meter's level on the credits wall: the balance over the line it opens at, 0..1. */
internal fun wallFill(balance: Int, below: Int): Float = if (below <= 0) 1f else (balance.toFloat() / below).coerceIn(0f, 1f)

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
    var balance by remember { mutableStateOf<Int?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        repo.credits().onSuccess { c ->
            packs = c.packs.map { PaywallPack(it.key, it.label, it.credits, it.price, "") }
            balance = c.balance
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
    val busy = buyer.buying != null || buyer.waiting
    WallScreen(
        title = if (offer != null) wallAction(offer) else "Load Credits",
        lead = view.paywall?.line?.takeIf { it.isNotBlank() } ?: "Your Counsel workspace opens at ${creditsLabel(view.wallBelow)}.",
        rows = rows, info = view.paywall?.message.orEmpty(),
        buttons = listOfNotNull(pick?.let { p -> WallButton(wallAction(offer)) { buyer.buy(p) { tick++ } } }),
        busy = busy, note = buyer.note, art = WallArtKind.Credits, artFill = wallFill(balance ?: 0, view.wallBelow),
        header = {
            balance?.let { b ->
                // the total tweens when a purchase lands
                val shown by animateIntAsState(b, tween(600, easing = WallEase), label = "balance")
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(creditsText(shown), fontSize = 36.sp, fontWeight = FontWeight.Medium, color = WallText)
                    Text("of ${creditsLabel(view.wallBelow)}", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium, color = WallMuted)
                }
            }
        },
    ) {
        if (offer == null) packs.forEach { k ->
            val on = (chosen ?: packs.firstOrNull()?.key) == k.key
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, if (on) WallText else WallLine, RoundedCornerShape(8.dp))
                    .clickable { chosen = k.key }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(if (on) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked, null, tint = if (on) WallText else WallMuted, modifier = Modifier.size(18.dp))
                Column(Modifier.weight(1f)) {
                    Text("${k.label}, ${creditsLabel(k.credits)}", style = MaterialTheme.typography.titleSmall, color = WallText)
                    Text("${formatMoney(k.perCredit, "₹")} a credit", style = MaterialTheme.typography.bodySmall, color = WallMuted)
                }
                Text(formatMoney(k.price, "₹"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = WallText)
            }
        }
        view.custom?.let { c -> CustomLoadRow(c, DarkLoadLook, enabled = !busy, busy = buyer.buying == "custom") { n -> buyer.buy(customPack(c, n)) { tick++ } } }
        if (buyer.waiting) TextButton({ buyer.settle() }) { Text("Waiting for your payment. Check Again", color = WallMuted) }
    }
}
