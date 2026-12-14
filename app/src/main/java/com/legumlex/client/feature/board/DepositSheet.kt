package com.legumlex.client.feature.board

import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.BarBlack
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.feature.auth.OffWhite
import com.legumlex.client.feature.finance.formatMoney
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.grain
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// REQ-106 Amendment 6: the deposit sheet. The wallet card's pill (and a Quick Load circle) opens it: an amount on an own keypad, its live price, and a swipe
// that pays through the existing checkout (custom amount, or a pack for a pack circle). Then a result: Loaded (a card rises with the new balance) or Not Loaded.

private val SheetInk = Color(0xFF161617)
private val KeyFill = Color(0xFF232325)
private val Hair = Color.White.copy(alpha = 0.12f)
private val Soft = OffWhite.copy(alpha = 0.6f)

/** What a sheet opens with: an amount (a Quick Load circle, or Load N More) and, for a pack circle, the pack. */
data class DepositSeed(val credits: Int? = null, val pack: String? = null)

/** The digits typed so far after one key: a digit, or '<' for backspace; no leading zero, at most 7 digits. */
internal fun keypad(text: String, key: Char): String = when {
    key == '<' -> text.dropLast(1)
    !key.isDigit() -> text
    text.isEmpty() && key == '0' -> text
    text.length >= 7 -> text
    else -> text + key
}

/** The credits to load: the typed whole number inside the server's bounds, else null. */
internal fun depositAmount(text: String, c: CustomLoad): Int? = customCredits(text, c)

/** The first load is matched credit for credit: the credits added on top of [credits] (0 when no first load is open). */
internal fun matchedFor(credits: Int, firstLoad: Boolean): Int = if (firstLoad) credits else 0

/** The swipe commits at 85% of the track; before that it springs back. */
internal fun swipeCommits(progress: Float): Boolean = progress >= 0.85f

/** Whole rupees without paise ("₹59"), else with them. */
internal fun depositPrice(price: Double): String = formatMoney(price, "₹").removeSuffix(".00")

/** What the sheet shows: the amount, the wait, or one of the two results. [reason] is what the checkout reported. */
internal sealed class DepositState {
    object Amount : DepositState(); object Processing : DepositState(); object Loaded : DepositState()
    data class NotLoaded(val reason: String) : DepositState()
}

/** The mapping from the buyer's own states (the existing checkout's outcomes; nothing new): paid, a note, buying or waiting, or idle. */
internal fun depositState(loaded: Boolean, note: String?, buying: Boolean, waiting: Boolean): DepositState = when {
    loaded -> DepositState.Loaded
    note != null -> DepositState.NotLoaded(depositReason(note))
    buying || waiting -> DepositState.Processing
    else -> DepositState.Amount
}

/** A pending payment says what happens next; every other note is the checkout's own words. */
internal fun depositReason(note: String): String = if (note == PENDING_NOTE) "We'll add the credits once the payment clears." else note

/** The checkout's reason under the "Payment Not Completed" title, or null when it only repeats the title. */
internal fun depositReasonLine(title: String, reason: String): String? {
    val r = reason.trim().replace(Regex("^payment not completed\\.?\\s*", RegexOption.IGNORE_CASE), "").trim()
    return r.takeIf { it.isNotEmpty() && !it.trimEnd('.').equals(title, ignoreCase = true) }
}

/** y -> h - y (Compose Matrix applies the later call first, so translate +h before scale -1). */
internal fun flipYMatrix(h: Float) = Matrix().apply { translate(0f, h); scale(1f, -1f) }

/** The wallet card's notch, cut at the top-right corner instead of the bottom-right (the same outline, flipped). */
private class TopNotchShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        with(density) { buildNotch(size.width, size.height, 12.dp.toPx(), 32.dp.toPx(), 12.dp.toPx(), 4.dp.toPx(), 4.dp.toPx(),
            { x, y -> p.moveTo(x, y) }, { x, y -> p.lineTo(x, y) }, { l, t, r, b, st, sw -> p.arcTo(Rect(l, t, r, b), st, sw, false) }) }
        p.close()
        p.transform(flipYMatrix(size.height))
        return Outline.Generic(p)
    }
}

/** The offer as one slim row: "First Load Matched" left, "+N" right (when an amount is chosen), the wallet card's notch at the top-right. */
@Composable
fun OfferRow(matched: Int?) {
    val shape = TopNotchShape()
    Row(Modifier.fillMaxWidth().height(48.dp).clip(shape).border(1.dp, Hair, shape).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("First Load Matched", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = OffWhite, maxLines = 1)
        if (matched != null && matched > 0) Text("+${creditsText(matched)}", Modifier.padding(end = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OffWhite, maxLines = 1)
    }
}

/** The coupon's big figure: "+N", "+0" when nothing is typed. */
internal fun couponFigure(matched: Int): String = "+${creditsText(matched)}"

/** "You Get T Credits" (typed plus matched), or null when no amount is typed. */
internal fun couponTotal(amount: Int?, matched: Int): String? = amount?.let { creditsText(it + matched) }

/** A rectangle with a semicircle cut from the middle of the left and right edges. */
private class CouponShape(private val corner: androidx.compose.ui.unit.Dp, private val notch: androidx.compose.ui.unit.Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { corner.toPx() }; val r = with(density) { notch.toPx() }
        val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(c))) }
        val holes = Path().apply {
            addOval(Rect(-r, size.height / 2 - r, r, size.height / 2 + r))
            addOval(Rect(size.width - r, size.height / 2 - r, size.width + r, size.height / 2 + r))
        }
        return Outline.Generic(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, body, holes))
    }
}

/** The applied first-load coupon: flat yellow ticket, live matched figure, "Applied" stamp. */
@Composable
fun AppliedCoupon(matched: Int, amount: Int?, reduced: Boolean) {
    val shape = CouponShape(12.dp, 10.dp)
    val ink = BarBlack
    val settle = remember { Animatable(if (reduced) 1f else 0f) }
    val stamp = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) { if (!reduced) { settle.animateTo(1f, tween(200)); } }
    LaunchedEffect(reduced) { if (!reduced) stamp.animateTo(1f, tween(160)) }
    val shown by androidx.compose.animation.core.animateIntAsState(matched, if (reduced) tween(0) else tween(300), label = "couponFigure")
    Box(Modifier.fillMaxWidth().graphicsLayer { val k = 0.96f + 0.04f * settle.value; scaleX = k; scaleY = k; alpha = settle.value }.clip(shape).background(DeskYellow)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 104.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Box(Modifier.width(44.dp).fillMaxHeight().drawBehind {
            val x = size.width; val inset = 12.dp.toPx()
            val cy = size.height / 2; val clear = (28 + 4).dp.toPx() // stamp radius + 4dp gap
            val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            drawLine(ink.copy(alpha = 0.35f), Offset(x, inset), Offset(x, cy - clear), 1.dp.toPx(), pathEffect = dash)
            drawLine(ink.copy(alpha = 0.35f), Offset(x, cy + clear), Offset(x, size.height - inset), 1.dp.toPx(), pathEffect = dash)
        })
        // Three full-width rows (labels 20dp, figures 40dp at 36sp, captions 16dp); each row's left and right compete only with each other.
        val total = couponTotal(amount, matched)
        val dim = ink.copy(alpha = 0.7f)
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 44.dp, end = 24.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.Center) {
            Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("First Time Offer", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = dim, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(8.dp))
                Row(Modifier.graphicsLayer { val k = 1.2f - 0.2f * stamp.value; scaleX = k; scaleY = k }.height(20.dp).border(1.dp, ink, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(12.dp), tint = ink)
                    Spacer(Modifier.width(4.dp))
                    Text("Applied", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ink, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.weight(1f))
                if (total != null) Text("You Get", Modifier.padding(start = 8.dp), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = dim, maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(couponFigure(shown), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"), color = if (matched > 0) ink else ink.copy(alpha = 0.4f), maxLines = 1, softWrap = false)
                Spacer(Modifier.weight(1f))
                if (total != null) Text(total, Modifier.padding(start = 8.dp), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"), color = ink, maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth().height(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Matched", fontSize = 12.sp, lineHeight = 16.sp, color = dim, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (total != null) Text("Credits", Modifier.padding(start = 8.dp), fontSize = 12.sp, lineHeight = 16.sp, color = dim, maxLines = 1)
            }
        }
    }
    // The round ink stamp: centred on the perforation (x = 44dp) and the coupon's middle, rotated -12 degrees.
    val inkS = ink.copy(alpha = 0.85f)
    Box(Modifier.align(Alignment.CenterStart).offset(x = 16.dp).size(56.dp)
        .graphicsLayer { val k = 1.2f - 0.2f * stamp.value; scaleX = k; scaleY = k; rotationZ = -12f - 4f * (1f - stamp.value) }
        .drawBehind {
            drawCircle(inkS, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            drawCircle(inkS, radius = size.minDimension / 2 - 4.dp.toPx(), style = Stroke(1.dp.toPx()))
        }, contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("2", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp, color = inkS, maxLines = 1)
            Text("x", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 28.sp, color = inkS, maxLines = 1)
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepositSheet(
    seed: DepositSeed, custom: CustomLoad, quick: List<QuickLoad>, packs: List<PaywallPack>, firstLoad: Boolean, card: WalletCard?, balance: Int,
    onClose: () -> Unit, onDone: () -> Unit,
) {
    val reduced = com.legumlex.client.feature.board.rememberReducedMotion()
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { BoardRepository(context) }
    val buyer = rememberPaywallBuyer()
    var text by remember { mutableStateOf(seed.credits?.toString().orEmpty()) }
    var packKey by remember { mutableStateOf(seed.pack) }
    var loaded by remember { mutableStateOf(false) }
    var loadedAmount by remember { mutableStateOf(0) }
    var loadedMatched by remember { mutableStateOf(0) }
    var newBalance by remember { mutableStateOf<Int?>(null) }
    val pack = packKey?.let { k -> packs.firstOrNull { it.key == k } }
    val amount = pack?.credits ?: depositAmount(text, custom)
    val price = pack?.price ?: amount?.let { customPrice(custom, it) }
    val matched = amount?.let { matchedFor(it, firstLoad) } ?: 0
    val state = depositState(loaded, buyer.note, buyer.buying != null, buyer.waiting)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun commit() {
        val a = amount ?: return
        loadedAmount = a; loadedMatched = matched
        val p = pack ?: customPack(custom, a)
        buyer.buy(p) {
            loaded = true
            scope.launch { repo.credits().onSuccess { newBalance = it.balance } }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { if (state != DepositState.Processing) { buyer.leave(); if (loaded) onDone() else onClose() } },
        sheetState = sheet, containerColor = SheetInk, contentColor = OffWhite, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null,
    ) {
        // One surface for handle and body, grain across both (no seam); results fill the sheet, the amount view wraps its content.
        Box(Modifier.fillMaxWidth().then(if (state is DepositState.Amount || state == DepositState.Processing) Modifier else Modifier.fillMaxHeight(0.94f)).grain()) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(width = 32.dp, height = 4.dp).clip(CircleShape).background(Soft.copy(alpha = 0.4f)))
            when (state) {
                is DepositState.Loaded -> ResultView(true, "+${creditsText(loadedAmount)} Credits Loaded", if (loadedMatched > 0) matchedLine(loadedMatched) else null,
                    "New Balance ${creditsText(newBalance ?: (balance + loadedAmount + loadedMatched))}", reduced,
                    primary = "Done" to { buyer.leave(); onDone() }, secondary = null)
                is DepositState.NotLoaded -> ResultView(false, "Payment Not Completed", null, depositReasonLine("Payment Not Completed", state.reason), reduced,
                    primary = "Try Again" to { buyer.leave() }, secondary = "Close" to { buyer.leave(); onClose() })
                else -> {
                    val busy = state == DepositState.Processing
                    Box(
                        Modifier.fillMaxWidth().then(if (busy && android.os.Build.VERSION.SDK_INT >= 31 && !reduced) Modifier.blur(12.dp) else Modifier),
                    ) {
                        AmountView(
                            text, custom, quick, pack, price, amount, matched, firstLoad, busy, reduced,
                            onKey = { k -> text = keypad(text, k); packKey = null },
                            onQuick = { q -> text = q.credits.toString(); packKey = q.pack },
                            onClose = { buyer.leave(); onClose() }, onCommit = { commit() },
                        )
                    }
                    if (busy) Processing(reduced, dim = android.os.Build.VERSION.SDK_INT < 31, Modifier.matchParentSize())
                }
            }
        }
    }
}

@Composable
private fun AmountView(
    text: String, c: CustomLoad, quick: List<QuickLoad>, pack: PaywallPack?, price: Double?, amount: Int?, matched: Int, firstLoad: Boolean, busy: Boolean, reduced: Boolean,
    onKey: (Char) -> Unit, onQuick: (QuickLoad) -> Unit, onClose: () -> Unit, onCommit: () -> Unit,
) {
    val outOfRange = pack == null && text.isNotEmpty() && amount == null
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 28.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Load Credits", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Medium, color = OffWhite)
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !busy, onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, null, tint = OffWhite)
            }
        }
        if (firstLoad) AppliedCoupon(matched, amount, reduced)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (text.isEmpty() && pack == null) "0" else creditsText(pack?.credits ?: text.toIntOrNull() ?: 0), fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 64.sp, lineHeight = 68.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"), color = if (text.isEmpty() && pack == null) Soft.copy(alpha = 0.5f) else OffWhite, maxLines = 1)
                Text(" credits", Modifier.padding(bottom = 12.dp), fontSize = 15.sp, color = Soft, maxLines = 1)
            }
            Text(price?.let { depositPrice(it) } ?: "\u2014", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = if (price != null) OffWhite else Soft)
            if (!(matched > 0 && amount != null)) Text("${creditsText(c.min)} to ${creditsText(c.max)} credits", fontSize = 14.sp, lineHeight = 20.sp, color = if (outOfRange) DeskYellow else Soft)
        }
        if (quick.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { q ->
                val on = amount == q.credits && (q.pack == null || pack?.key == q.pack)
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) OffWhite else KeyFill).clickable(enabled = !busy) { onQuick(q) },
                    contentAlignment = Alignment.Center,
                ) { Text(creditsText(q.credits), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) SheetInk else OffWhite, maxLines = 1, softWrap = false) }
            }
        }
        Keypad(onKey, enabled = !busy)
        Spacer(Modifier.height(8.dp))   // + the column's 16: 24 above the swipe track
        SwipeToPay(
            enabled = amount != null && price != null && !busy, busy = busy, reduced = reduced,
            label = if (amount != null && price != null) "Swipe To Pay ${depositPrice(price)}" else "Enter An Amount", onCommit = onCommit,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Keypad(onKey: (Char) -> Unit, enabled: Boolean) {
    val rows = listOf("123", "456", "789", " 0<")
    Column {
        rows.forEach { r ->
            Row {
                r.forEach { k ->
                    if (k == ' ') Spacer(Modifier.weight(1f).height(56.dp))
                    else {
                        val src = remember { MutableInteractionSource() }
                        val down by src.collectIsPressedAsState()
                        Box(
                            Modifier.weight(1f).height(56.dp).clickable(interactionSource = src, indication = null, enabled = enabled) { onKey(k) }
                                .semantics { contentDescription = if (k == '<') "Backspace" else k.toString() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(56.dp).graphicsLayer { val z = if (down) 0.96f else 1f; scaleX = z; scaleY = z }.clip(CircleShape).background(if (down) Color.White.copy(alpha = 0.1f) else Color.Transparent), contentAlignment = Alignment.Center) {
                                Text(if (k == '<') "⌫" else k.toString(), fontSize = 24.sp, fontWeight = FontWeight.Medium, color = OffWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The swipe track: a thumb to drag to the end; the label fades, the track fills behind the thumb only once dragged (clipped to the track); release before 85% springs back. */
@Composable
private fun SwipeToPay(enabled: Boolean, busy: Boolean, reduced: Boolean, label: String, onCommit: () -> Unit) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(32.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).clip(shape).border(1.dp, Hair, shape)) {
        val travel = with(density) { (maxWidth - 56.dp - 8.dp).toPx() }.coerceAtLeast(1f)
        var x by remember { mutableFloatStateOf(0f) }
        var locked by remember { mutableStateOf(false) }
        val shown = if (busy || locked) travel else x
        val progress = (shown / travel).coerceIn(0f, 1f)
        if (shown > 0f) Box(Modifier.fillMaxHeight().width(with(density) { shown.toDp() } + 32.dp).background(OffWhite.copy(alpha = 0.12f)))
        Text(
            if (busy || locked) "Processing" else label, Modifier.align(Alignment.Center).alpha((1f - progress * 1.6f).coerceIn(0f, 1f).let { if (busy || locked) 1f else it }),
            fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (enabled || busy || locked) OffWhite else Soft, maxLines = 1,
        )
        Box(
            Modifier.offset { IntOffset(shown.roundToInt() + 4.dp.roundToPx(), 4.dp.roundToPx()) }.size(56.dp).clip(CircleShape)
                .background(if (enabled || busy || locked) DeskYellow else Color(0xFF3A3A3C))
                .draggable(
                    orientation = Orientation.Horizontal, enabled = enabled && !locked,
                    state = rememberDraggableState { d -> x = (x + d).coerceIn(0f, travel) },
                    onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                    onDragStopped = {
                        if (swipeCommits(x / travel)) {
                            locked = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch { animate(x, travel, animationSpec = tween(120)) { v, _ -> x = v }; onCommit() }
                        } else scope.launch { animate(x, 0f, animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)) { v, _ -> x = v } }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = if (enabled || busy || locked) BarBlack else Soft, modifier = Modifier.size(24.dp)) }
    }
}

/** The wait: a slow pulsing yellow glow behind a small spinner and "Processing" (the content behind is blurred, or dimmed below API 31). */
@Composable
private fun Processing(reduced: Boolean, dim: Boolean, modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "glow").animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(1800, easing = LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "p")
    Box(modifier.background(Color.Black.copy(alpha = if (dim) 0.6f else 0.25f)).clickable(enabled = true, indication = null, interactionSource = remember { MutableInteractionSource() }) {}, contentAlignment = Alignment.Center) {
        Box(Modifier.size(200.dp).background(Brush.radialGradient(listOf(OffWhite.copy(alpha = if (reduced) 0.4f else pulse * 0.5f), Color.Transparent))))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = OffWhite)
            Text("Processing", fontSize = 15.sp, color = OffWhite)
        }
    }
}

/** A result: a dark card rises with a spring (tilting under the finger), a check or an X that draws itself, the words, and the buttons. */
@Composable
private fun ResultView(ok: Boolean, title: String, matchedLine: String?, line: String?, reduced: Boolean, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>?) {
    val density = LocalDensity.current
    val rise = remember { Animatable(if (reduced) 0f else 1f) }
    val draw = remember { Animatable(if (reduced) 1f else 0f) }
    val shake = remember { Animatable(0f) }
    val rx = remember { Animatable(0f) }; val ry = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        launch { rise.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow)) }
        launch { draw.animateTo(1f, tween(400, delayMillis = 250, easing = LinearEasing)) }
        if (!ok) { kotlinx.coroutines.delay(500); shake.animateTo(1f, tween(420, easing = LinearEasing)) }
    }
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 20.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.4f))
        Column(
            Modifier.fillMaxWidth().graphicsLayer {
                translationY = rise.value * 600.dp.toPx()
                translationX = (kotlin.math.sin(shake.value * 2f * Math.PI.toFloat() * 3f) * 6.dp.toPx()) * (if (shake.value in 0.01f..0.99f) 1f else 0f)
                rotationX = rx.value; rotationY = ry.value; cameraDistance = 12f * density.density
            }.clip(shape).background(Brush.linearGradient(listOf(Color(0xFF1E1E20), Color(0xFF111112)))).border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                .then(if (reduced) Modifier else Modifier.pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { scope.launch { launch { rx.animateTo(0f, spring()) }; launch { ry.animateTo(0f, spring()) } } },
                        onDrag = { _, d -> scope.launch { ry.snapTo((ry.value + d.x * 0.05f).coerceIn(-8f, 8f)); rx.snapTo((rx.value - d.y * 0.05f).coerceIn(-8f, 8f)) } },
                    )
                }).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val tint = if (ok) OffWhite else OffWhite.copy(alpha = 0.8f)
            Canvas(Modifier.size(64.dp)) {
                val full = Path().apply {
                    if (ok) { moveTo(size.width * 0.22f, size.height * 0.52f); lineTo(size.width * 0.43f, size.height * 0.72f); lineTo(size.width * 0.78f, size.height * 0.30f) }
                    else { moveTo(size.width * 0.28f, size.height * 0.28f); lineTo(size.width * 0.72f, size.height * 0.72f); moveTo(size.width * 0.72f, size.height * 0.28f); lineTo(size.width * 0.28f, size.height * 0.72f) }
                }
                val seg = Path(); val pm = PathMeasure().apply { setPath(full, false) }
                pm.getSegment(0f, pm.length * draw.value, seg, true)
                drawCircle(tint.copy(alpha = 0.18f), radius = size.minDimension / 2f)
                drawPath(if (reduced || draw.value >= 1f) full else seg, tint, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = OffWhite, textAlign = TextAlign.Center)
            matchedLine?.let { Text(it, fontSize = 15.sp, color = OffWhite) }
            line?.let { Text(it, fontSize = 14.sp, color = Soft, textAlign = TextAlign.Center) }
        }
        Spacer(Modifier.weight(1.6f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            secondary?.let { (label, go) ->
                Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp)).clickable(onClick = go), contentAlignment = Alignment.Center) {
                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Soft, maxLines = 1)
                }
            }
            Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(OffWhite).clickable(onClick = primary.second), contentAlignment = Alignment.Center) {
                Text(primary.first, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = BarBlack, maxLines = 1)
            }
        }
    }
}
