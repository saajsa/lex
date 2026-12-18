package com.legumlex.client.feature.board

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.legumlex.client.feature.auth.BarBlack
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.feature.auth.OffWhite
import com.legumlex.client.feature.finance.formatMoney
import com.legumlex.client.ui.brand.LegumMark
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.grain

// REQ-106: the credits card (web wallet_card.php and wallet_quick.php). Flat dark card with the app's grain; DeskYellow is its only accent.
internal val Raised = Color(0xFF1D1D1F)    // card and panel surface, a step above WallBg
internal val Tile = Color(0xFF282829)       // a tile inside a panel
internal val CardMuted = Color(0xFFA8A9AD)

/** The card's top-right slot (the reference's expiry): "By 31 Dec · 153", the month's end and the expected credits. */
internal fun forecastSlot(f: Forecast): String {
    val on = BoardDates.parse(f.monthEnd)?.let { "${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)}" } ?: f.monthEnd
    return "By $on \u00b7 ${creditsText(f.expected)}"
}

/** The card's top-right slot: years of practice ("11 Years"), none when the server has no year. */
internal fun yearsSlot(years: Int?): String? = years?.takeIf { it >= 0 }?.let { "$it ${if (it == 1) "Year" else "Years"}" }

/** The forecast under the card: "About 7 Credits By 31 Dec". */
internal fun forecastLine(f: Forecast): String = "About ${creditsText(f.expected)} Credits ${forecastSlot(f).substringBefore(" \u00b7")}"

/** The month gauge's fill: the balance against what is still expected this month (expected less spent), 0..1. Full when nothing more is expected. */
internal fun gaugeFill(balance: Int, f: Forecast): Float {
    val remaining = f.expected - f.spent
    return if (remaining <= 0) 1f else (balance.toFloat() / remaining).coerceIn(0f, 1f)
}

/** The gauge caption: "Covers 31 Dec", or "Short By 50 For 31 Dec". */
internal fun gaugeCaption(f: Forecast): String {
    val on = forecastSlot(f).removePrefix("By ").substringBefore(" \u00b7")
    return if (f.shortBy > 0) "Short By ${creditsText(f.shortBy)} For $on" else "Covers $on"
}

/** What Quick Load has chosen: [ring] the circle, [pack] its pack key (null for 50 and 100, which fill Custom Amount). */
data class QuickSel(val ring: Int? = null, val pack: String? = null)

/** A circle is tapped: it only selects. */
internal fun QuickSel.tap(q: QuickLoad) = QuickSel(q.credits, q.pack)

/** Custom Amount changed: a pack is deselected (unless the text is the clear that a pack tap made), and the ring stays only on 50 or 100. */
internal fun QuickSel.typed(text: String, chips: List<QuickLoad>): QuickSel =
    if (text.isEmpty() && pack != null) this
    else QuickSel(text.toIntOrNull()?.takeIf { n -> chips.any { it.pack == null && it.credits == n } }, null)

/** The pill's words: Load N More when the balance falls short, else Load Credits. */
internal fun pillLabel(f: Forecast?): String = if (f != null && f.shortBy > 0) "Load ${creditsText(f.shortBy)} More" else "Load Credits"

/** A spend as the list shows it: the credits with a minus sign. */
internal fun spendText(credits: Int) = "\u2212${creditsText(credits)}"

/** A chip's price line: whole rupees when there are no paise ("₹59"). */
internal fun quickPrice(q: QuickLoad): String = formatMoney(q.price, "₹").removeSuffix(".00")

/** A chip's second line: "+50 Matched" while the first load is matched, else none. */
internal fun quickMatched(q: QuickLoad): String? = if (q.matched > 0) matchedLine(q.matched) else null

/** One line that shrinks (down to 8 sp) rather than wrap or clip, so four chips fit at 360 dp. */
@Composable
internal fun ChipLine(text: String, color: Color, weight: FontWeight = FontWeight.Normal, start: Float = 11f, modifier: Modifier = Modifier) {
    var size by remember(text) { mutableStateOf(start) }
    Text(
        text, modifier, style = MaterialTheme.typography.labelSmall.copy(fontSize = size.sp, fontWeight = weight), color = color, maxLines = 1, softWrap = false,
        onTextLayout = { r -> if (r.hasVisualOverflow && size > 8f) size -= 1f },
    )
}



/**
 * The card's outline: a rounded rectangle with a concave notch cut from the bottom-right corner (the page shows through it), as the reference
 * card. [rc] rounds the notch's three corners.
 */
private class NotchShape(private val radius: Dp, private val notchW: Dp, private val notchH: Dp, private val rc: Dp, private val concave: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        buildNotch(size.width, size.height, with(density) { radius.toPx() }, with(density) { notchW.toPx() }, with(density) { notchH.toPx() },
            with(density) { rc.toPx() }, with(density) { concave.toPx() },
            { x, y -> p.moveTo(x, y) }, { x, y -> p.lineTo(x, y) }, { l, t, r, b, s, sw -> p.arcTo(Rect(l, t, r, b), s, sw, false) })
        p.close()
        return Outline.Generic(p)
    }
}

/**
 * The outline as moves, lines and arcs (clockwise from the top-left; arcs are rect, start angle, sweep). The notch is a rect at the bottom-right
 * of [nw] x [nh]: its top edge is horizontal at h - nh, meeting the card's right edge in a convex fillet [c]; its left edge is vertical down to the
 * bottom with a convex fillet [c]; its inner top-left corner is a concave fillet [cc]. Nothing of the card is left beside the pill.
 */
internal fun buildNotch(
    w: Float, h: Float, r: Float, nw: Float, nh: Float, c: Float, cc: Float,
    move: (Float, Float) -> Unit, line: (Float, Float) -> Unit, arc: (Float, Float, Float, Float, Float, Float) -> Unit,
) {
    move(r, 0f); line(w - r, 0f); arc(w - 2 * r, 0f, w, 2 * r, -90f, 90f)                       // top-right corner
    line(w, h - nh - c); arc(w - 2 * c, h - nh - 2 * c, w, h - nh, 0f, 90f)                      // right edge ends at the notch top, convex
    line(w - nw + cc, h - nh)                                                                     // the notch top, horizontal
    arc(w - nw, h - nh, w - nw + 2 * cc, h - nh + 2 * cc, -90f, -90f)                            // inner corner, concave
    line(w - nw, h - c); arc(w - nw - 2 * c, h - 2 * c, w - nw, h, 0f, 90f)                      // the notch's left edge to the bottom, convex
    line(r, h); arc(0f, h - 2 * r, 2 * r, h, 90f, 90f)                                           // bottom-left corner
    line(0f, r); arc(0f, 0f, 2 * r, 2 * r, 180f, 90f)                                            // top-left corner
}

/** A four-point sparkle with concave sides. */
private fun DrawScope.sparkle(cx: Float, cy: Float, r: Float, color: Color) {
    val k = r * 0.16f
    val p = Path().apply {
        moveTo(cx, cy - r); quadraticTo(cx + k, cy - k, cx + r, cy); quadraticTo(cx + k, cy + k, cx, cy + r)
        quadraticTo(cx - k, cy + k, cx - r, cy); quadraticTo(cx - k, cy - k, cx, cy - r); close()
    }
    drawPath(p, color)
}

// the pill's size; the notch is the pill plus an even 6 dp above and left, and the pill sits flush on the card's right and bottom edges
private val PILL_W = 132.dp
private val PILL_H = 32.dp
private val NOTCH_GAP = 6.dp

/**
 * The credits card, copied from the owner's reference: the mark and wordmark top left, the forecast in the expiry slot, Credit Balance, the
 * enrolment where the card number sits and the name; a tall DeskYellow panel with the mark, two sparkles, and a notch holding the pill that
 * loads credits ([onLoad]: scrolls to Custom Amount, pre-filled with Load N More's figure).
 */
@Composable
fun WalletCard(balance: Int, card: WalletCard?, forecast: Forecast?, low: Boolean, enabled: Boolean, onLoad: (Int) -> Unit, modifier: Modifier = Modifier, shadow: Boolean = false) {
    val shown by animateIntAsState(balance, tween(600, easing = WallEase), label = "balance")
    val soft = OffWhite.copy(alpha = 0.6f)
    // ID-1 proportions (1.586:1)
    NotchedCard(pillLabel(forecast), Icons.Outlined.Add, enabled, { onLoad(forecast?.shortBy ?: 0) }, modifier.fillMaxWidth().aspectRatio(1.586f), shadow) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            sparkle(size.width * 0.72f, size.height * 0.43f, 9.dp.toPx(), DeskYellow)
            sparkle(size.width * 0.63f, size.height * 0.67f, 5.dp.toPx(), DeskYellow.copy(alpha = 0.4f))
        }
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LegumMark(size = 18.dp, fillColor = OffWhite)
                Spacer(Modifier.width(8.dp))
                Text("LEGUM LEX", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.1.sp, color = OffWhite, maxLines = 1)
                Spacer(Modifier.weight(1f))
                yearsSlot(card?.years)?.let { ChipLine(it, soft, start = 13f) }
            }
            Spacer(Modifier.weight(1f))
            Text("Credit Balance", fontSize = 12.sp, color = soft)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(creditsText(shown), fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Medium, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), color = if (low) DeskYellow else OffWhite, maxLines = 1)
                Text(" credits", Modifier.padding(bottom = 8.dp), fontSize = 15.sp, color = soft, maxLines = 1)
            }
            forecast?.let { f ->
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.10f))) {
                    Box(Modifier.fillMaxWidth(gaugeFill(balance, f)).fillMaxHeight().background(DeskYellow))
                }
                Spacer(Modifier.height(6.dp))
                Text(gaugeCaption(f), fontSize = 12.sp, color = soft, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            if (card != null) Column(Modifier.padding(end = NOTCH_CLEAR)) {
                if (card.enrolment.isNotBlank()) Text(card.enrolment, fontSize = 13.sp, letterSpacing = 0.52.sp, color = soft, maxLines = 1)
                if (card.name.isNotBlank()) Text(card.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = OffWhite, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/** Room a bottom row leaves for the notch and its pill. */
internal val NOTCH_CLEAR = PILL_W + NOTCH_GAP + 16.dp

/**
 * The dark card with the notched bottom-right corner and the DeskYellow pill in it (the credits card, and REQ-118 A2's Plan card).
 * [modifier] sizes it; [content] draws inside the card's clip.
 */
@Composable
internal fun NotchedCard(
    pill: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onPill: () -> Unit, modifier: Modifier,
    shadow: Boolean = false, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val shape = NotchShape(20.dp, PILL_W + NOTCH_GAP, PILL_H + NOTCH_GAP, 12.dp, 20.dp)
    Box(modifier) {
        // one neutral, a tone shift from the top-left
        Box(
            Modifier.fillMaxSize().then(if (shadow) Modifier.shadow(12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f)) else Modifier)
                .clip(shape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF1E1E20), Color(0xFF161617)))).grain()
                .border(1.dp, Color.White.copy(alpha = 0.08f), shape),
            content = content,
        )
        // the pill sits in the notch, outside the card's clip
        val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Row(
            Modifier.align(Alignment.BottomEnd).width(PILL_W).height(PILL_H).pressScale(src)
                .clip(RoundedCornerShape(16.dp)).background(DeskYellow)
                .clickable(interactionSource = src, indication = null, enabled = enabled) { onPill() }.padding(start = 4.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box1(Modifier.size(24.dp).clip(CircleShape).background(BarBlack)) { Icon(icon, null, tint = OffWhite, modifier = Modifier.size(16.dp)) }
            ChipLine(pill, BarBlack, FontWeight.SemiBold, start = 13f)
        }
    }
}

@Composable
private fun Box1(modifier: Modifier, content: @Composable () -> Unit) =
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = Alignment.Center) { content() }

/** A dark rounded panel with a title and an optional right-hand action (the reference's Quick Send and Recent Activity). */
@Composable
private fun WalletPanel(title: String, action: String? = null, onAction: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Raised).grain().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = OffWhite)
            if (action != null) Text(action, Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAction() }.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = CardMuted, maxLines = 1)
        }
        content()
    }
}

/** Quick Load: a titled card of five equal columns split by hairlines: credits (display font), price, and a small "+N" pill when matched. A tap opens the deposit sheet. */
@Composable
fun QuickLoadChips(
    chips: List<QuickLoad>, selected: Int?, enabled: Boolean,
    fg: Color = com.legumlex.client.ui.theme.Lex.colors.foreground, muted: Color = com.legumlex.client.ui.theme.Lex.colors.mutedForeground,
    container: Color = com.legumlex.client.ui.theme.Lex.colors.card, onPick: (QuickLoad) -> Unit,
) {
    if (chips.isEmpty()) return
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth()) {
        Text("Quick Load", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = fg)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(96.dp).clip(shape).background(container).grain().border(1.dp, fg.copy(alpha = 0.08f), shape).padding(horizontal = 8.dp)) {
            chips.forEachIndexed { i, q ->
                if (i > 0) Box(Modifier.padding(vertical = 16.dp).width(1.dp).fillMaxHeight().background(fg.copy(alpha = 0.08f)))
                val src = remember { MutableInteractionSource() }
                val down by src.collectIsPressedAsState()
                Column(
                    Modifier.weight(1f).fillMaxHeight().background(if (down) fg.copy(alpha = 0.06f) else Color.Transparent)
                        .clickable(interactionSource = src, indication = null, enabled = enabled) { onPick(q) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Text(creditsText(q.credits), fontFamily = com.legumlex.client.ui.theme.Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), color = fg, maxLines = 1)
                    Text(quickPrice(q), fontSize = 13.sp, color = muted, maxLines = 1)
                    if (q.matched > 0) Text("+${creditsText(q.matched)}", Modifier.clip(RoundedCornerShape(4.dp)).background(DeskYellow).padding(horizontal = 4.dp, vertical = 1.dp), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = BarBlack, maxLines = 1)
                }
            }
        }
    }
}

/** Recent Spends, the reference's Recent Activity: a round glyph, the label and date, and the credits with a minus sign. */
@Composable
fun RecentSpends(spends: List<RecentSpend>, show: Int = 10, onSeeAll: () -> Unit) {
    if (spends.isEmpty()) return
    WalletPanel("Recent Spends", "See All", onSeeAll) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            spends.take(show).forEach { r ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tile).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box1(Modifier.size(40.dp).clip(CircleShape).background(Raised)) {
                        Icon(if (r.caseId != null) Icons.Outlined.AccountBalance else Icons.Outlined.Description, null, tint = OffWhite, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(r.label, style = MaterialTheme.typography.bodyMedium, color = OffWhite, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(BoardDates.show(r.date, BoardDates.today()), style = MaterialTheme.typography.bodySmall, color = CardMuted)
                    }
                    Text(spendText(r.credits), style = MaterialTheme.typography.titleSmall, color = OffWhite, textAlign = TextAlign.End)
                }
            }
        }
    }
}
