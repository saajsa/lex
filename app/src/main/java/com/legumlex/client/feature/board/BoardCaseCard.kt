package com.legumlex.client.feature.board

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.theme.Lex

// The case page's head (owner, 20 Dec 2026, from the mock-up in docs/mockups, case page round 3): a dark case card with the Watch switch in a
// cutout at its top right and a gold panel to the next case in the diary; four quick actions under it; a Needs Your Eye block when eCourts differs.

internal val CARD_INK = Color(0xFF121211)
internal val CARD_GOLD = Color(0xFFF5C518)
private val CARD_DARK_KNOB = Color(0xFF141414)

/** The parties' sizes: 28sp down to 22sp over 2 lines, then 20sp to 16sp over 3; an ellipsis only at the last. */
internal val PARTY_STEPS = listOf(28 to 2, 26 to 2, 24 to 2, 22 to 2, 20 to 3, 18 to 3, 16 to 3)

/** How the parties are set: the step of [PARTY_STEPS], and each side as shown ([second] null for a title that is not "A v. B"). */
internal data class FittedParties(val step: Int, val first: String, val second: String?)

/**
 * The first step at which the whole title fits its lines. When even the last does not, each side is shortened by itself with "…",
 * so the second party's name is always there (REQ-144).
 */
internal fun fitParties(first: String, second: String?, fits: (step: Int, first: String, second: String?) -> Boolean): FittedParties {
    PARTY_STEPS.indices.forEach { if (fits(it, first, second)) return FittedParties(it, first, second) }
    fun cut(s: String, n: Int) = if (s.length <= n) s else s.take(n).trimEnd() + "…"
    var low = 1
    var high = maxOf(first.length, second?.length ?: 0)
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (fits(PARTY_STEPS.lastIndex, cut(first, mid), second?.let { cut(it, mid) })) low = mid else high = mid - 1
    }
    return FittedParties(PARTY_STEPS.lastIndex, cut(first, low), second?.let { cut(it, low) })
}

/** A CNR read in its parts, "PBPT 02 000077 2024" (state and district, establishment, number, year); any other form is left as it is. */
internal fun cnrGrouped(cnr: String): String {
    val s = cnr.filterNot(Char::isWhitespace)
    return if (s.length == 16) "${s.substring(0, 4)} ${s.substring(4, 6)} ${s.substring(6, 12)} ${s.substring(12)}" else cnr
}

/** What follows a case in the diary: a case, nothing (the last one), or not known because the list could not be read. */
internal sealed interface NextCase {
    data class Is(val id: Int) : NextCase
    data object Last : NextCase
    data object Unread : NextCase
}

/** The next case in a page of the diary: the one after [id], or null when [id] is last on it or not on it. */
internal fun nextAfter(ids: List<Int>, id: Int): Int? = ids.indexOf(id).takeIf { it >= 0 }?.let { ids.getOrNull(it + 1) }

/**
 * The card's outline: a rounded card whose top right is cut out [nw] wide and [nh] tall for the Watch switch. The card's corners at the cut are
 * convex ([c]); the cut's own inner corner is concave ([k]).
 */
internal class CaseNotchShape(private val nw: Dp, private val nh: Dp, private val r: Dp = 24.dp, private val c: Dp = 16.dp, private val k: Dp = 22.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val w = size.width; val h = size.height
        val R = r.toPx(); val C = c.toPx(); val K = k.toPx()
        val nW = nw.toPx().coerceIn(C + K, w - R - C); val nH = nh.toPx().coerceIn(C + K, h - R - C)
        val x0 = w - nW
        val p = Path().apply {
            moveTo(0f, R)
            arcTo(Rect(0f, 0f, 2 * R, 2 * R), 180f, 90f, false)
            lineTo(x0 - C, 0f)
            arcTo(Rect(x0 - 2 * C, 0f, x0, 2 * C), 270f, 90f, false)
            lineTo(x0, nH - K)
            arcTo(Rect(x0, nH - 2 * K, x0 + 2 * K, nH), 180f, -90f, false)
            lineTo(w - C, nH)
            arcTo(Rect(w - 2 * C, nH, w, nH + 2 * C), 270f, 90f, false)
            lineTo(w, h - R)
            arcTo(Rect(w - 2 * R, h - 2 * R, w, h), 0f, 90f, false)
            lineTo(R, h)
            arcTo(Rect(0f, h - 2 * R, 2 * R, h), 90f, 90f, false)
            close()
        }
        Outline.Generic(p)
    }
}

@Composable
private fun CardParties(c: BoardCase, modifier: Modifier) {
    val muted = Color.White.copy(alpha = 0.55f)
    val pair = if (c.namesHidden) null else partiesOf(c.petitioner, c.respondent, c.title)
    val one = if (c.namesHidden) NAMES_NOT_SHOWN else c.title.ifBlank { c.cnr }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    fun style(step: Int) = PARTY_STEPS[step].first.let { TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = it.sp, lineHeight = (it * 1.18f).sp) }
    fun text(a: String, b: String?) = if (b == null) AnnotatedString(a) else partiesText(a, b, "", "", muted)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val fit = remember(pair, one, width, density) {
            fitParties(pair?.first ?: one, pair?.second) { step, a, b ->
                measurer.measure(text(a, b), style(step), constraints = Constraints(maxWidth = width)).lineCount <= PARTY_STEPS[step].second
            }
        }
        Text(text(fit.first, fit.second), color = Color.White, style = style(fit.step), maxLines = PARTY_STEPS[fit.step].second, overflow = TextOverflow.Ellipsis)
    }
}

private const val NOTCH_H = 46
private const val PILL_H = 38
private const val KNOB = 30
private const val PILL_PAD = 4

/**
 * The case card: the number with its ⋮, the parties large (they shrink to fit), the CNR in its parts; the Watch switch in the cutout; the gold
 * next-case panel on the right (grey and off on the last case of the diary and while the list is read; Try Again when it could not be read).
 */
@Composable
internal fun CaseCard(
    c: BoardCase, watchOn: Boolean, watchEnabled: Boolean, onWatch: () -> Unit,
    next: NextCase?, onNext: (Int) -> Unit, onRetryNext: () -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    // The switch's width follows its label; the cutout follows the switch.
    val labelW = remember(watchOn, density) { with(density) { measurer.measure(if (watchOn) WATCH_ON else WATCH_OFF, labelStyle).size.width.toDp() } }
    val pillTarget = labelW + 58.dp
    val reduced = rememberReducedMotion()
    val pillW by animateDpAsState(pillTarget, if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "pill")
    val notchW = pillW + 12.dp
    val pattern = Color.White.copy(alpha = 0.035f)
    // The switch sits outside the card's outline (in its cutout), so the card is clipped on a layer of its own beneath it.
    Box(Modifier.fillMaxWidth()) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 168.dp).clip(CaseNotchShape(notchW, NOTCH_H.dp)).background(CARD_INK)
            .drawBehind {
                val step = 14.dp.toPx(); var x = -size.height
                while (x < size.width) { drawLine(pattern, Offset(x, size.height), Offset(x + size.height, 0f), 1.dp.toPx()); x += step }
            },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 168.dp).padding(start = 20.dp, top = 14.dp, end = 92.dp, bottom = 18.dp), verticalArrangement = Arrangement.SpaceBetween) {
          Column {
            // Owner, 20 Dec 2026: no menu by the case number; its actions are in the row of symbols under the card.
            Text(c.heading, color = Color.White, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 6.dp))
            if (!titleRepeatsNumber(c)) {
                CardParties(c, Modifier.padding(top = 10.dp))
            }
          }
            Spacer(Modifier.height(16.dp))
            if (c.hasCnr && !sameText(c.cnr, c.heading)) Text(cnrGrouped(c.cnr), color = Color.White.copy(alpha = 0.85f), fontFamily = Inter,
                fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 2.5.sp, maxLines = 1)
        }
        // The next case panel, under the cutout.
        val id = (next as? NextCase.Is)?.id
        val unread = next == NextCase.Unread
        Box(Modifier.matchParentSize().padding(top = (NOTCH_H + 12).dp, end = 12.dp, bottom = 12.dp), contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier.width(64.dp).fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp)).background(if (id != null) CARD_GOLD else Color(0xFF34342F))
                    .clickable(enabled = id != null || unread, role = Role.Button, onClickLabel = if (unread) "Try Again" else NEXT_CASE) { if (id != null) onNext(id) else onRetryNext() }
                    .semantics { contentDescription = if (unread) NEXT_CASE_UNREAD else NEXT_CASE },
                contentAlignment = Alignment.Center,
            ) {
                if (unread) Text("Try\nAgain", color = Color.White, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                else Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = if (id != null) CARD_DARK_KNOB else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(26.dp))
            }
        }
    }
        // REQ-144: a High Court case whose checks have stopped has no switch.
        if (c.highCourt?.checkStopped == true) Box(Modifier.align(Alignment.TopEnd).padding(top = PILL_PAD.dp, end = PILL_PAD.dp).width(pillW).height(PILL_H.dp).clip(CircleShape).background(Lex.colors.muted),
            contentAlignment = Alignment.Center) { Text("Stopped", color = Lex.colors.foreground, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        else WatchSwitch(watchOn, watchEnabled, labelW, pillW, onWatch, Modifier.align(Alignment.TopEnd).padding(top = PILL_PAD.dp, end = 0.dp))
    }
}

internal const val WATCH_OFF = "Watch"
internal const val WATCH_ON = "Watching"
internal const val NEXT_CASE = "Next Case In Your Diary"
internal const val NEXT_CASE_UNREAD = "The Next Case Could Not Be Loaded. Try Again"

/**
 * Watch Case as a switch in the card's cutout (owner, 20 Dec 2026): off, a light track with a white knob on the left and "Watch"; on, a gold track
 * with a dark knob on the right and "Watching". The knob slides on a spring; turning on sends one soft ripple inside the switch.
 */
@Composable
private fun WatchSwitch(on: Boolean, enabled: Boolean, labelW: Dp, width: Dp, onToggle: () -> Unit, modifier: Modifier) {
    val reduced = rememberReducedMotion()
    val motion = if (reduced) snap<Dp>() else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
    val knobX by animateDpAsState(if (on) width - (KNOB + PILL_PAD).dp else PILL_PAD.dp, motion, label = "knob")
    val textX by animateDpAsState(if (on) (PILL_PAD + 12).dp else (PILL_PAD + KNOB + 8).dp, motion, label = "label")
    val track by animateColorAsState(if (on) CARD_GOLD else Lex.colors.border, if (reduced) snap() else tween(300), label = "track")
    val knob by animateColorAsState(if (on) CARD_DARK_KNOB else Color.White, if (reduced) snap() else tween(300), label = "knobColour")
    val ink by animateColorAsState(if (on) CARD_DARK_KNOB else Lex.colors.secondaryForeground, if (reduced) snap() else tween(300), label = "ink")
    val ripple = remember { Animatable(0f) }
    var first by remember { mutableIntStateOf(0) }
    LaunchedEffect(on) {
        if (first++ > 0 && on && !reduced) { ripple.snapTo(1f); ripple.animateTo(0f, tween(700)) }
    }
    Box(
        modifier.padding(end = PILL_PAD.dp).width(width).height(PILL_H.dp).clip(CircleShape).background(track)
            .drawBehind { if (ripple.value > 0f) drawRoundRect(Color.White.copy(alpha = 0.85f * ripple.value), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                style = Stroke((3f + 11f * (1f - ripple.value)).dp.toPx())) }
            .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = { onToggle() })
            .semantics { contentDescription = WATCH_TITLE },
    ) {
        Text(if (on) WATCH_ON else WATCH_OFF, color = ink, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = textX).width(labelW + 2.dp))
        Box(Modifier.align(Alignment.CenterStart).offset(x = knobX).size(KNOB.dp).clip(CircleShape).background(knob), contentAlignment = Alignment.Center) {
            Icon(if (on) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, null, tint = if (on) CARD_GOLD else Color(0xFF8A877F), modifier = Modifier.size(18.dp))
        }
    }
}

/** The quick actions under the card (owner, 20 Dec 2026): ink symbols, no captions; each named on long press and for screen readers. */
@Composable
internal fun CaseQuickActions(items: List<Triple<ImageVector, String, () -> Unit>>) {
    // Up to seven (owner, 20 Dec 2026, the menu's actions joined the row): each takes an equal share of the width, at most 56 dp.
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEach { (icon, name, go) -> Box(Modifier.weight(1f, fill = false).widthIn(max = 56.dp), contentAlignment = Alignment.Center) { QuickAction(icon, name, go) } }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun QuickAction(icon: ImageVector, name: String, onClick: () -> Unit) {
    androidx.compose.material3.TooltipBox(positionProvider = OnScreenTooltip, tooltip = { PlainTooltip { Text(name) } }, state = androidx.compose.material3.rememberTooltipState()) {
        androidx.compose.material3.IconButton(onClick, Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = name }) {
            Icon(icon, null, tint = Lex.colors.foreground, modifier = Modifier.size(26.dp))
        }
    }
}

internal val QUICK_UPDATE = Icons.Filled.Refresh
internal val QUICK_SHARE = Icons.Filled.Share
internal val QUICK_FILE = Icons.Filled.Folder
internal val QUICK_DETAILS = Icons.Filled.Info
internal val QUICK_ORDERS = Icons.Filled.PictureAsPdf
internal val QUICK_SYMBOLS = Icons.Filled.QuestionMark
internal val QUICK_REMOVE = Icons.Filled.Delete

/**
 * Needs Your Eye on the case page (owner, 20 Dec 2026): a soft red block with the two dates side by side, eCourts against the diary's (struck
 * through), and one button that opens the same answer as Alerts gives ("eCourts Is Right?").
 */
@Composable
internal fun EyeBlock(ecourts: java.time.LocalDate, diary: java.time.LocalDate?, court: String = "eCourts", onAccept: () -> Unit) {
    val red = Lex.colors.danger
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(red.softBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(red.solid), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PriorityHigh, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(Sym.NeedsEye.label, color = red.softText, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(EYE_DIFFER, color = red.softText, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EyeDate(court, BoardDates.long(ecourts), red.softText, false, Modifier.weight(1f))
            Text("vs.", color = red.softText, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 10.dp))
            EyeDate("Your Diary", diary?.let { BoardDates.long(it) } ?: "No Date", Lex.colors.secondaryForeground, diary != null, Modifier.weight(1f))
        }
        LegumPrimaryButton(if (court == "eCourts") EYE_ACCEPT else "Accept $court Date", onAccept, Modifier.fillMaxWidth())
    }
}

internal const val EYE_DIFFER = "The dates differ"
internal const val EYE_ACCEPT = "Accept eCourts Date"

@Composable
private fun EyeDate(label: String, date: String, ink: Color, struck: Boolean, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(Lex.colors.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
        Text(date, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1,
            textDecoration = if (struck) TextDecoration.LineThrough else null)
    }
}
