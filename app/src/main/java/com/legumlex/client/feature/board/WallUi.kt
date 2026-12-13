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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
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

/**
 * A button's words on one line (owner: no two-line buttons): labelLarge, shrunk step by step to fit (floor 13 sp), ellipsis only as the last
 * resort, so three actions fit in a row at 360 dp.
 */
@Composable
fun FitText(text: String, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold) {
    val base = MaterialTheme.typography.labelLarge
    var size by remember(text) { mutableStateOf(base.fontSize) }
    Text(
        text, modifier, style = base.copy(fontSize = size, fontWeight = weight), color = color, maxLines = 1, softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        onTextLayout = { r -> if (r.hasVisualOverflow) fitStep(size.value)?.let { size = it.sp } },
    )
}

/** The next smaller size to try, 1 sp at a time down to 13 sp; null at the floor (then the ellipsis shows). */
internal fun fitStep(current: Float): Float? = if (current > 13f) maxOf(13f, current - 1f) else null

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
        FitText(if (busy && primary) "…" else label, if (primary) Color.Black else WallText, Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

/**
 * REQ-103 Amendment 3: the one drawer every wall and paywall opens in (a pop-up on the web, a drawer on the phone), dark, with the walls'
 * look. [onDismiss] given: a bottom sheet that swipe, a tap outside and back close. [onDismiss] null (the Counsel credit wall): a drawer
 * drawn inside the page, under the app's header (so the workspace chooser and Sign Out stay reachable), that nothing closes: its scrim
 * swallows taps and back is consumed. It rises once on entry.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WallDrawer(onDismiss: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp).navigationBarsPadding(), content = content)
    }
    if (onDismiss != null) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WallBg, contentColor = WallText, shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = WallMuted.copy(alpha = 0.5f)) },
        ) { body() }
        return
    }
    androidx.activity.compose.BackHandler {}   // back is consumed: the wall stays until credits are loaded
    val reduced = reducedMotion()
    val rise = remember { androidx.compose.animation.core.Animatable(if (reduced) 0f else 1f) }
    LaunchedEffect(Unit) { if (!reduced) rise.animateTo(0f, tween(420, easing = WallEase)) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * (1f - rise.value)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {})
        Column(
            Modifier.align(Alignment.BottomCenter).padding(top = 48.dp).fillMaxWidth()
                .graphicsLayer { translationY = size.height * rise.value }
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).background(WallBg),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(32.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(WallMuted.copy(alpha = 0.3f)))
            body()
        }
    }
}

/**
 * What a wall says, inside [WallDrawer]. [art] is its illustration ([artFill] the credits meter's level). [buttons] empty draws no button
 * ([note] then says why, e.g. Request Sent). [header] sits under the lead (the counsel's balance); [content] sits under the plan card.
 */
@Composable
fun WallBody(
    title: String, lead: String, rows: List<String>, info: String, buttons: List<WallButton>, busy: Boolean, note: String?,
    art: WallArtKind?, artBalance: Int = 0, artBelow: Int = 50,
    header: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(12.dp)
    run {
        Column(Modifier.fillMaxWidth()) {
            art?.let { WallArt(it, dark = true, height = 168.dp, balance = artBalance, below = artBelow) }
            Spacer(Modifier.height(12.dp))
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

/** REQ-106: a Quick Load tap fills the Custom Amount; [tap] makes a second tap of the same amount count as new. */
data class Preset(val credits: Int, val tap: Int, val clear: Boolean = false)

/** The colours a [CustomLoadRow] draws with: the dark wall's, or the light Credits screen's. */
data class CustomLoadLook(val text: Color, val muted: Color, val line: Color, val danger: Color, val button: Color, val buttonText: Color)

internal val DarkLoadLook = CustomLoadLook(WallText, WallMuted, WallLine, WallDanger, WallText, Color.Black)

/**
 * REQ-103 A1, Custom Amount: any whole number of credits from [CustomLoad.min] to [CustomLoad.max]. The price follows the typed number
 * (round(per_credit x credits, 2), as the server prices it); Load is enabled only for a number in range. The server checks again (422
 * custom_out_of_range, its message naming min and max).
 */
@Composable
fun CustomLoadRow(c: CustomLoad, look: CustomLoadLook, enabled: Boolean, busy: Boolean, matched: Boolean = false, preset: Preset? = null, onText: (String) -> Unit = {}, pack: PackBuy? = null, showButton: Boolean = true, onLoad: (Int) -> Unit) {
    var text by remember(preset) { mutableStateOf(preset?.credits?.takeIf { it > 0 }?.toString().orEmpty()) }
    LaunchedEffect(text) { onText(text) }
    val n = customCredits(text, c)
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, look.line, shape).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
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
                    n != null -> "${creditsLabel(n)} for ${formatMoney(customPrice(c, n), "₹")}" + if (matched) ", ${matchedLine(n)}" else ""
                    else -> "${creditsText(c.min)} to ${creditsText(c.max)} credits"
                }
                Text(hint, style = MaterialTheme.typography.bodySmall, color = if (text.isNotEmpty() && n == null) look.danger else look.muted)
            }
            if (showButton) {
                val src = remember { MutableInteractionSource() }
                val x = pack?.credits ?: n
                val on = enabled && !busy && x != null
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                pack?.let { ChipLine(packSummary(it, matched), look.muted, modifier = Modifier.width(148.dp)) }
                Box(
                    Modifier.pressScale(src).width(148.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (on) look.button else look.button.copy(alpha = 0.3f))
                        .clickable(interactionSource = src, indication = null, enabled = on) { x?.let(onLoad) },
                    contentAlignment = Alignment.Center,
                ) { FitText(if (busy) "…" else loadLabel(x), look.buttonText) }
                }
            }
        }
    }
}

/** The muted line above the Load button for a chosen pack: "₹2,360 · +2,100 Matched" (the match only while First Load is open). */
internal fun packSummary(p: PackBuy, matched: Boolean): String =
    formatMoney(p.price, "₹").removeSuffix(".00") + if (matched) " \u00b7 ${matchedLine(p.credits)}" else ""

/** A pack bought from a Quick Load circle. */
data class PackBuy(val key: String, val credits: Int, val price: Double)

/** The primary button's one line: "Load 500 Credits", or "Load Credits" with nothing chosen. */
internal fun loadLabel(credits: Int?): String = if (credits == null) "Load Credits" else "Load ${creditsText(credits)} Credits"

/** The pack the primary action buys: the chosen pack, else the first. Null when there is nothing to buy. */
/** [chosen] "" means a Quick Load amount or a typed amount is the choice, so no pack is. */
internal fun wallPick(packs: List<PaywallPack>, chosen: String?): PaywallPack? = if (chosen == "") null else packs.firstOrNull { it.key == chosen } ?: packs.firstOrNull()

/** The web's First Load Matched (wall.php, credits.php): the first load is matched once, so a load of N credits adds N. */
internal const val FIRST_LOAD_INFO = "Your first load of credits is matched once: load any pack or amount and we add the same number."

/** The matched amount shown beside a selected pack or a typed amount: "+500 Matched". */
internal fun matchedLine(credits: Int) = "+${creditsText(credits)} Matched"

/** The one-line "First Load Matched" title with its Information icon. */
@Composable
fun FirstLoadMatchedLine(color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("First Load Matched", style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1)
        InfoTip(FIRST_LOAD_INFO, label = "About First Load Matched")
    }
}

/** The custom load as a pack for the buyer (checkout pack `custom` with `credits`). */
internal fun customPack(c: CustomLoad, n: Int) = PaywallPack("custom", "Custom Load", n, customPrice(c, n), "")


/**
 * The Counsel credit wall (REQ-103): a drawer over the Counsel workspace while the balance is under the line (Amendment 3). It cannot be
 * dismissed; the header (workspace chooser, sign-out) stays above it. Buying goes through the credits checkout; once the payment settles the view is read again and the wall goes.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun CounselWall() {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val view by BoardHub.view.collectAsState()
    val buyer = rememberPaywallBuyer()
    var packs by remember { mutableStateOf<List<PaywallPack>>(emptyList()) }
    var balance by remember { mutableStateOf<Int?>(null) }
    var wallet by remember { mutableStateOf<CreditsData?>(null) }
    var preset by remember { mutableStateOf<Preset?>(null) }
    var typed by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(QuickSel()) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        repo.credits().onSuccess { c ->
            wallet = c
            packs = c.packs.map { PaywallPack(it.key, it.label, it.credits, it.price, "") }
            balance = c.balance
            BoardHub.applyBalance(c.balance)
            if (c.creditView !== CreditView.UNKNOWN) BoardHub.setView(c.creditView)
        }
    }
    val pack = sel.pack?.let { k -> packs.firstOrNull { it.key == k } }
    val typedN = view.custom?.let { customCredits(typed, it) }
    val buy = pack ?: typedN?.let { n -> view.custom?.let { customPack(it, n) } }
    val busy = buyer.buying != null || buyer.waiting
    WallDrawer(null) { WallBody(
        title = "Load Credits",
        lead = view.paywall?.line?.takeIf { it.isNotBlank() } ?: "Your Counsel workspace opens at ${creditsLabel(view.wallBelow)}.",
        rows = emptyList(), info = view.paywall?.message.orEmpty(),
        buttons = listOfNotNull(buy?.let { p -> WallButton(loadLabel(p.credits)) { buyer.buy(p) { tick++ } } }),
        busy = busy, note = buyer.note, art = null,
        header = {
            wallet?.let { d ->
                Spacer(Modifier.height(16.dp))
                WalletCard(d.balance, d.card, d.forecast, low = true, enabled = !busy, onLoad = { n -> preset = Preset(n, (preset?.tap ?: 0) + 1) })
                d.forecast?.let { f -> Spacer(Modifier.height(12.dp)); Text(forecastLine(f), style = MaterialTheme.typography.titleSmall, color = WallText) }
            }
        },
    ) {
        if (view.firstLoadMatched) FirstLoadMatchedLine(WallText)
        wallet?.let { d ->
            QuickLoadChips(d.quickLoad, sel.ring, !busy) { q -> sel = sel.tap(q); preset = Preset(if (q.pack == null) q.credits else 0, (preset?.tap ?: 0) + 1, clear = q.pack != null) }
        }
        // a Quick Load tap or Load N More brings the filled Custom Amount into view
        val inView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        LaunchedEffect(preset) { if (preset != null && !preset!!.clear) inView.bringIntoView() }
        view.custom?.let { c -> Box(Modifier.bringIntoViewRequester(inView)) { CustomLoadRow(c, DarkLoadLook, matched = view.firstLoadMatched, preset = preset, onText = { t -> typed = t; sel = sel.typed(t, wallet?.quickLoad.orEmpty()) }, pack = pack?.let { PackBuy(it.key, it.credits, it.price) }, showButton = false, enabled = !busy, busy = buyer.buying == "custom") { } } }
        pack?.let { ChipLine(packSummary(PackBuy(it.key, it.credits, it.price), view.firstLoadMatched), WallMuted, modifier = Modifier.fillMaxWidth(), start = 13f) }
        if (buyer.waiting) TextButton({ buyer.settle() }) { FitText("Waiting for your payment. Check Again", WallMuted, weight = FontWeight.Normal) }
    } }
}

/** The packs as choosable rows on a wall or paywall drawer (the chosen one, else the first, is what the primary buys). */
@Composable
fun WallPackRows(packs: List<PaywallPack>, chosen: String?, matched: Boolean = false, onChoose: (String) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    packs.forEach { k ->
        val on = (chosen ?: packs.firstOrNull()?.key) == k.key
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, if (on) WallText else WallLine, shape)
                .clickable { onChoose(k.key) }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (on) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked, null, tint = if (on) WallText else WallMuted, modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text("${k.label}, ${creditsLabel(k.credits)}", style = MaterialTheme.typography.titleSmall, color = WallText)
                Text("${formatMoney(k.perCredit, "₹")} a credit" + if (matched && on) ", ${matchedLine(k.credits)}" else "", style = MaterialTheme.typography.bodySmall, color = WallMuted)
            }
            Text(formatMoney(k.price, "₹"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = WallText)
        }
    }
}
