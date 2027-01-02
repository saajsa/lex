package com.legumlex.client.feature.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.stateDescription
import com.legumlex.client.ui.theme.ConnectedSteelBlue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
private const val CUT_W = 45
private const val CUT_GAP = 6

private fun signal(name: String, paths: List<String>, dot: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    addPath(addPathNodes(dot), fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f)
    paths.forEach { addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
}.build()

private const val SIGNAL_DOT = "M12 9.8a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0-4.4z"

/** Watching, in place of the eye (REQ-164). */
internal val SIGNAL_ON: ImageVector by lazy {
    signal("Signal", listOf("M8.3 15.7a5.2 5.2 0 0 1 0-7.4M15.7 8.3a5.2 5.2 0 0 1 0 7.4M5.3 18.7a9.5 9.5 0 0 1 0-13.4M18.7 5.3a9.5 9.5 0 0 1 0 13.4"), SIGNAL_DOT)
}
internal val SIGNAL_OFF: ImageVector by lazy {
    signal("SignalOff", listOf("M8.3 15.7a5.2 5.2 0 0 1-.6-6.6M15.7 8.3a5.2 5.2 0 0 1 .9 6M5.3 18.7a9.5 9.5 0 0 1-.8-12.3M18.7 5.3a9.5 9.5 0 0 1 1.2 11.9M4 3.5l16.5 17"), SIGNAL_DOT)
}

/** Update From Court is offered for a district case with a CNR, once the account is approved (the High Court is asked in the evening). */
internal fun canReadNow(c: BoardCase, awaiting: Boolean): Boolean = c.hasCnr && !awaiting && c.highCourt == null

internal const val WATCHING_NOW = "Watching This Case"
internal const val NOT_WATCHING = "Not Watching"
internal const val WATCH_STOPPED = "Watch Stopped"

/**
 * The case card: the number, the parties large (they shrink to fit), the CNR in its parts; in the cutout, right to left, Watch, Details and
 * Update From Court; on the right the connected cases box (when there are any) over the gold next-case panel.
 */
@Composable
internal fun CaseCard(
    c: BoardCase, watchOn: Boolean, watchEnabled: Boolean, /** Null: no Watch switch (a junior's or clerk's page). */ onWatch: (() -> Unit)?,
    next: NextCase?, onNext: (Int) -> Unit, onRetryNext: () -> Unit,
    onDetails: () -> Unit, refreshLabel: String, onRefresh: (() -> Unit)?, connected: Int, onConnected: () -> Unit,
) {
    val context = LocalContext.current
    val icons = 1 + (if (onRefresh != null) 1 else 0) + (if (onWatch != null) 1 else 0)
    val notchW = (CUT_W * icons + CUT_GAP).dp
    val pattern = Color.White.copy(alpha = 0.035f)
    val minH = if (connected > 0) 176.dp else 168.dp
    // The icons sit outside the card's outline (in its cutout), so the card is clipped on a layer of its own beneath them.
    Box(Modifier.fillMaxWidth()) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = minH).clip(CaseNotchShape(notchW, NOTCH_H.dp)).background(CARD_INK)
            .drawBehind {
                val step = 14.dp.toPx(); var x = -size.height
                while (x < size.width) { drawLine(pattern, Offset(x, size.height), Offset(x + size.height, 0f), 1.dp.toPx()); x += step }
            },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = minH).padding(start = 20.dp, top = 14.dp, end = 92.dp, bottom = 18.dp), verticalArrangement = Arrangement.SpaceBetween) {
          Column {
            // Owner, 20 Dec 2026: no menu by the case number; its actions are in the row of symbols under the card.
            // The number stays clear of the cutout: it wraps rather than run under the icons.
            Text(c.heading, color = Color.White, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }.padding(top = 6.dp, bottom = 6.dp, end = (notchW - 84.dp).coerceAtLeast(0.dp)))
            if (!titleRepeatsNumber(c)) {
                CardParties(c, Modifier.padding(top = 10.dp))
            }
          }
            Spacer(Modifier.height(16.dp))
            if (c.hasCnr && !sameText(c.cnr, c.heading)) Text(cnrGrouped(c.cnr), color = Color.White.copy(alpha = 0.85f), fontFamily = Inter,
                fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 2.5.sp, maxLines = 3)
        }
        // The panel under the cutout.
        val id = (next as? NextCase.Is)?.id
        val unread = next == NextCase.Unread
        Box(Modifier.matchParentSize().padding(top = (NOTCH_H + 12).dp, end = 12.dp, bottom = 12.dp), contentAlignment = Alignment.TopEnd) {
            Column(Modifier.width(64.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (connected > 0) Box(
                    Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(ConnectedSteelBlue)
                        .clickable(role = Role.Button, onClick = onConnected)
                        .semantics { contentDescription = "$connected Connected ${if (connected == 1) "Case" else "Cases"}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Link, null, tint = CARD_DARK_KNOB, modifier = Modifier.size(24.dp))
                    Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 6.dp).heightIn(min = 16.dp).widthIn(min = 16.dp).clip(CircleShape).background(CARD_INK),
                        contentAlignment = Alignment.Center) {
                        Text("$connected", color = Color.White, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f)
                        .clip(RoundedCornerShape(if (connected > 0) 16.dp else 18.dp)).background(if (id != null) CARD_GOLD else Color(0xFF34342F))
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
    }
        // The cutout, left to right: Update From Court, Details, Watch.
        Row(Modifier.align(Alignment.TopEnd)) {
            if (onRefresh != null) CutButton(Icons.Outlined.Refresh, Modifier.clickable(role = Role.Button, onClick = onRefresh).semantics { contentDescription = refreshLabel })
            CutButton(Icons.Outlined.Info, Modifier.clickable(role = Role.Button, onClick = onDetails).semantics { contentDescription = "Details" })
            if (onWatch != null) {
                // REQ-144: a High Court case whose checks have stopped cannot be switched.
                val stopped = c.highCourt?.checkStopped == true
                val on = watchOn && !stopped
                CutButton(
                    if (on) SIGNAL_ON else SIGNAL_OFF,
                    Modifier.toggleable(value = on, enabled = watchEnabled && !stopped, role = Role.Switch, onValueChange = {
                        Toast.makeText(context, if (it) WATCHING_NOW else NOT_WATCHING, Toast.LENGTH_SHORT).show()
                        onWatch()
                    }).semantics { contentDescription = WATCH_TITLE; stateDescription = if (stopped) WATCH_STOPPED else if (on) WATCH_ON else WATCH_OFF },
                    fill = if (on) CARD_GOLD else Lex.colors.muted, ink = if (on) CARD_DARK_KNOB else Lex.colors.mutedForeground, line = Color.Transparent,
                )
            }
        }
    }
}

/** A square icon in the cutout: 38 by 36 seen, 45 by 48 touched. */
@Composable
private fun CutButton(icon: ImageVector, modifier: Modifier, fill: Color = Lex.colors.card, ink: Color = Lex.colors.foreground, line: Color = Lex.colors.input) {
    Box(modifier.size(width = CUT_W.dp, height = 48.dp), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.padding(top = 3.dp).size(width = 38.dp, height = 36.dp).clip(RoundedCornerShape(12.dp)).background(fill).border(1.dp, line, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = ink, modifier = Modifier.size(19.dp)) }
    }
}

internal const val WATCH_OFF = "Not Watching"
internal const val WATCH_ON = "Watching"
internal const val NEXT_CASE = "Next Case In Your Diary"
internal const val NEXT_CASE_UNREAD = "The Next Case Could Not Be Loaded. Try Again"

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

internal val QUICK_SHARE = Icons.Filled.Share
internal val QUICK_FILE = Icons.Filled.Folder
internal val QUICK_ORDERS = Icons.Filled.PictureAsPdf
internal val QUICK_SYMBOLS = Icons.Filled.QuestionMark
internal val QUICK_REMOVE = Icons.Filled.Delete

/**
 * Needs Your Eye on the case page (owner, 20 Dec 2026): a soft red block with the two dates side by side, eCourts against the diary's (struck
 * through), and one button that opens the same answer as Alerts gives ("Take The Court's Date?").
 */
@Composable
internal fun EyeBlock(ecourts: java.time.LocalDate, diary: java.time.LocalDate?, onAccept: () -> Unit) {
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
            EyeDate("The Court", BoardDates.long(ecourts), red.softText, false, Modifier.weight(1f))
            Text("vs.", color = red.softText, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 10.dp))
            EyeDate("Your Diary", diary?.let { BoardDates.long(it) } ?: "No Date", Lex.colors.secondaryForeground, diary != null, Modifier.weight(1f))
        }
        LegumPrimaryButton(EYE_ACCEPT, onAccept, Modifier.fillMaxWidth())
    }
}

internal const val EYE_DIFFER = "The dates differ"
internal const val EYE_ACCEPT = "Accept The Court's Date"

@Composable
private fun EyeDate(label: String, date: String, ink: Color, struck: Boolean, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(Lex.colors.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
        Text(date, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1,
            textDecoration = if (struck) TextDecoration.LineThrough else null)
    }
}
