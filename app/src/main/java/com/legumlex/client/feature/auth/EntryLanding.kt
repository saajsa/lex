package com.legumlex.client.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.ui.theme.Display
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

// REQ-158: the landing page inside the window: the headline, the lede, the card deck and its progress lines.

internal enum class CardArt { Date, Order, Chat, Renew, Bill, Board, Find, Move, Calendar }
internal data class EntryCard(val art: CardArt, val title: String, val line: String, val area: String)
internal data class SideWords(val word: String, val lede: String, val cards: List<EntryCard>)

internal fun sideWords(side: Side): SideWords = when (side) {
    Side.Client -> SideWords("Your matters,", "Your cases, documents and bills, together in one place.", listOf(
        EntryCard(CardArt.Date, "Hearing dates", "Your next date, and a reminder before it.", "Cases"),
        EntryCard(CardArt.Order, "Court orders", "Read the orders in your matter.", "Cases"),
        EntryCard(CardArt.Chat, "Consult your advocate", "Ask, and keep every answer together.", "Consultations"),
        EntryCard(CardArt.Renew, "Agreement dates", "Know a renewal before it passes.", "Agreements"),
        EntryCard(CardArt.Bill, "Invoices", "See what is due, and pay it.", "Billing"),
    ))
    Side.Counsel -> SideWords("Your practice,", "A workspace for advocates: your diary, cause lists and court dates.", listOf(
        EntryCard(CardArt.Board, "Daily Board", "Your matters for the day, in one list.", "Workspace"),
        EntryCard(CardArt.Find, "Add a case", "Find it by its case number.", "Cases"),
        EntryCard(CardArt.Move, "Date updates", "Know when a date moves.", "Hearings"),
        EntryCard(CardArt.Order, "Court orders", "Open the order from the case.", "Orders"),
        EntryCard(CardArt.Calendar, "Your calendar", "Every next date, in one month.", "Diary"),
    ))
}

internal const val CARD_HOLD_MS = 3800
private val Out = CubicBezierEasing(.5f, 0f, .8f, .4f)

/** Where card [i] sits from the one at the front: -2..2. */
internal fun cardGap(i: Int, at: Int, n: Int = 5): Int = ((i - at) % n + n) % n - if (((i - at) % n + n) % n > n / 2) n else 0

/** The headline and lede, under the header (the mockup's .left). */
@Composable
internal fun EntryHeadline(side: Side, metrics: EntryMetrics, still: Boolean, modifier: Modifier = Modifier) {
    val words = sideWords(side)
    val size = if (metrics.small) 42.sp else 46.sp
    Column(modifier.padding(horizontal = metrics.gutter)) {
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            AnimatedContent(words.word, transitionSpec = {
                if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                else slideInVertically(tween(500, 280, Entry.Ease)) { it } togetherWith slideOutVertically(tween(280, 0, CubicBezierEasing(.6f, 0f, .8f, .3f))) { -it }
            }, modifier = Modifier.cssLine(size, size * 1.02f).clip(RoundedCornerShape(0.dp)), label = "word") { w ->
                Text(w, style = Tight, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = size, lineHeight = 1.02.em, letterSpacing = (-.012f).em, color = Entry.Paper)
            }
            Text("in plain sight.", Modifier.cssLine(size, size * 1.02f), style = Tight, fontFamily = Cormorant, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, fontSize = size,
                lineHeight = 1.02.em, letterSpacing = (-.012f).em, color = Entry.Paper)
        }
        if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP) return@Column
        Spacer(Modifier.height(12.dp))
        AnimatedContent(words.lede, transitionSpec = { fadeIn(tween(if (still) 0 else 300, if (still) 0 else 260)) togetherWith fadeOut(tween(if (still) 0 else 260)) }, label = "lede") {
            Text(it, Modifier.widthIn(max = 320.dp).heightIn(min = 44.dp), color = Entry.Mute, fontFamily = Inter, fontSize = 14.sp, lineHeight = 22.4.sp)
        }
    }
}

/** The deck: the phone outline, the five cards, the gold line they arrive on. Swipe moves it. */
@Composable
internal fun EntryDeck(side: Side, at: Int, onAt: (Int) -> Unit, still: Boolean, modifier: Modifier = Modifier) {
    val cards = sideWords(side).cards
    // The arrival, from 0 (far out) to 1 (seated): 1500ms a card, 95ms apart. A change of side deals again.
    val arrive = remember(side) { List(cards.size) { Animatable(if (still) 1f else 0f) } }
    val orbit = remember(side) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(side) {
        arrive.forEachIndexed { i, a -> launch { delay(i * 95L); a.animateTo(1f, tween(1500, easing = LinearEasing)) } }
        orbit.animateTo(1f, tween(1700, easing = LinearEasing))
    }
    val now by rememberUpdatedState(at)
    val move by rememberUpdatedState(onAt)
    BoxWithConstraints(
        modifier.pointerInput(Unit) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (abs(dx) > 40.dp.toPx()) move((now + if (dx < 0) 1 else 4) % 5) }) { _, d -> dx += d }
        },
    ) {
        // Larger text makes the card taller, so it needs more of the stage to sit whole.
        val fit = (maxHeight / (320.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f))).coerceAtMost(1f)
        if (fit < .55f) return@BoxWithConstraints      // a very short screen keeps the headline and drops the deck
        Canvas(Modifier.fillMaxSize()) {
            val k = 1.5.dp.toPx(); val w = 250.dp.toPx(); val x = (size.width - w) / 2; val y = 18.dp.toPx()
            drawRoundRect(Entry.Line, Offset(x, y), Size(w, 680.dp.toPx()), CornerRadius(50.dp.toPx()), style = Stroke(k))
            drawRoundRect(Entry.Line, Offset(size.width / 2 - 46.dp.toPx(), y + 18.dp.toPx()), Size(92.dp.toPx(), 26.dp.toPx()), CornerRadius(14.dp.toPx()), style = Stroke(k))
            val bar = Color(0xFF201F1D); val l = x + 26.dp.toPx(); val inner = w - 52.dp.toPx()
            listOf(.44f, 1f, .72f).forEachIndexed { i, f -> drawRoundRect(bar, Offset(l, y + (74 + i * 22).dp.toPx()), Size(inner * f, 10.dp.toPx()), CornerRadius(5.dp.toPx())) }
            val o = orbit.value
            if (o > 0f && o < 1f) {
                val path = Path()
                for (n in 0..90) {
                    val u = n / 90f; val r = 460.dp.toPx() * (1 - u); val a = (1 - u) * 8.4f
                    val px = center.x + cos(a) * r; val py = center.y + sin(a) * r * .72f
                    if (n == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                val m = PathMeasure().apply { setPath(path, false) }
                val e = 1 - (1 - o) * (1 - o)
                val seg = Path(); m.getSegment(m.length * (e * 1.22f - .22f), m.length * (e * 1.22f), seg, true)
                drawPath(seg, Entry.Gold, alpha = if (o < .2f) o / .2f * .55f else .55f * (1 - (o - .2f) / .8f), style = Stroke(1.2.dp.toPx()))
            }
        }
        cards.forEachIndexed { i, card ->
            val d = cardGap(i, at)
            val spec = if (still) snap<Float>() else tween(800, easing = Entry.Ease)
            val x by animateFloatAsState(d * 272f, spec, label = "x")
            val k by animateFloatAsState(if (d == 0) 1f else .84f, spec, label = "k")
            val alpha by animateFloatAsState(if (abs(d) > 1) 0f else if (d == 0) 1f else .6f, spec, label = "a")
            EntryCardFace(
                card,
                Modifier.align(Alignment.Center).zIndex((3 - abs(d)).toFloat()).width(292.dp).heightIn(min = 266.dp)
                    .graphicsLayer {
                        val t = arrive[i].value
                        val u = 1 - (1 - t) * (1 - t) * (1 - t)
                        val r = 460f * (1 - u); val a = i * 1.257f + (1 - u) * 6.6f
                        translationX = (x * u + cos(a) * r).dp.toPx(); translationY = (sin(a) * r * .72f).dp.toPx()
                        rotationZ = (1 - u) * -150f
                        val s = (.18f + (k - .18f) * u) * fit; scaleX = s; scaleY = s
                        this.alpha = (t * 4f).coerceAtMost(1f) * if (u < .8f) 1f else 1f + (alpha - 1f) * ((u - .8f) / .2f)
                    }
                    .then(if (d == 0) Modifier.semantics(mergeDescendants = true) {} else Modifier.clearAndSetSemantics {}),
            )
        }
    }
}

/** The progress lines under the room: the card in front fills over its turn; a press takes it to the front. */
@Composable
internal fun EntryProgress(side: Side, at: Int, onAt: (Int) -> Unit, still: Boolean, running: Boolean) {
    val cards = sideWords(side).cards
    val fill = remember { Animatable(0f) }
    val move by rememberUpdatedState(onAt)
    LaunchedEffect(side, at, running) {
        if (still) { fill.snapTo(1f); return@LaunchedEffect }
        fill.snapTo(0f)
        if (!running) return@LaunchedEffect
        fill.animateTo(1f, tween(CARD_HOLD_MS, easing = LinearEasing))
        move((at + 1) % cards.size)
    }
    Row(Modifier.width(80.dp).height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        cards.forEachIndexed { i, c ->
            Box(
                Modifier.weight(1f).fillMaxHeight().selectable(selected = i == at, onClick = { onAt(i) }).semantics { contentDescription = c.title },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Entry.Rule)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(if (i < at) 1f else if (i == at) fill.value else 0f).background(Entry.Ink))
                }
            }
        }
    }
}

@Composable
private fun EntryCardFace(card: EntryCard, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.background(Entry.Room, shape).border(1.dp, Entry.Line, shape).padding(20.dp)) {
        EntryCap(card.area)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 106.dp).clip(RoundedCornerShape(12.dp)).background(Entry.Ink).padding(horizontal = 12.dp, vertical = 10.dp)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.CenterStart,
        ) { Art(card.art) }
        Spacer(Modifier.height(20.dp))
        Text(card.title, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 28.sp, color = Entry.Paper)
        Spacer(Modifier.height(4.dp))
        Text(card.line, fontFamily = Inter, fontSize = 14.sp, lineHeight = 21.sp, color = Entry.Mute)
    }
}

// The small drawings on the cards: sample data, as in the mockup.
@Composable
private fun Art(art: CardArt) = when (art) {
    CardArt.Date -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Day("14", "JAN")
        Column { T("Next hearing", bold = true); T("District Court, 10:00 am", Entry.Dim, 12) }
    }
    CardArt.Order -> Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { listOf(.52f, 1f, .84f, 1f, .66f).forEachIndexed { i, f -> Rule(f, i == 2) } }
    CardArt.Chat -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Bubble("When is my next date?", Entry.Paper, Entry.Ink, Modifier.align(Alignment.End)); Bubble("14 January, at 10.", Color(0xFF2A2926), Entry.Paper, Modifier)
    }
    CardArt.Renew -> Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { Pair("Office lease", "32 days", true); Bar(.78f); Pair("Supply agreement", "4 months") }
    CardArt.Bill -> Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { Pair("Consultation", "Paid"); Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF34322E))); Pair("Drafting", "Due 5 Jan", true) }
    CardArt.Board -> Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { Pair("1   Arguments", "Court 4", true); Pair("2   Evidence", "Court 7"); Pair("3   Reply", "Court 11") }
    CardArt.Find -> Row(
        Modifier.fillMaxWidth().height(48.dp).border(1.dp, Entry.Edge, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) { Image(Lines.search(Entry.Gold), null, Modifier.size(18.dp)); T("CS / 214 / 2026", size = 15) }
    CardArt.Move -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Day("14", "JAN", old = true); Image(Lines.next(Entry.Gold), null, Modifier.size(22.dp)); Day("09", "FEB"); T("The court moved it", Entry.Dim, 12)
    }
    CardArt.Calendar -> Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        (0..20).chunked(7).forEach { week ->
            Row {
                week.forEach { i ->
                    val on = i in setOf(9, 12, 17)
                    Box(Modifier.weight(1f).background(if (on) Entry.Gold else Color.Transparent, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        T("${i + 5}", if (on) Entry.Ink else Entry.Dim, 12, bold = on)
                    }
                }
            }
        }
    }
}

@Composable
private fun T(text: String, color: Color = Entry.Paper, size: Int = 13, bold: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, modifier, color = color, fontFamily = Inter, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal, fontSize = size.sp)

@Composable
private fun Pair(a: String, b: String, gold: Boolean = false) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    T(a, bold = true); T(b, if (gold) Entry.Gold else Entry.Paper)
}

@Composable
private fun Rule(width: Float, gold: Boolean) = Box(Modifier.fillMaxWidth(width).height(7.dp).background(if (gold) Entry.Gold else Color(0xFF34322E), RoundedCornerShape(4.dp)))

@Composable
private fun Bar(fill: Float) = Box(Modifier.fillMaxWidth().height(7.dp).background(Color(0xFF34322E), RoundedCornerShape(4.dp))) {
    Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(Entry.Gold, RoundedCornerShape(4.dp)))
}

@Composable
private fun Bubble(text: String, fill: Color, ink: Color, modifier: Modifier) =
    T(text, ink, modifier = modifier.background(fill, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp))

@Composable
private fun Day(day: String, month: String, old: Boolean = false) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.size(width = 68.dp, height = 86.dp).background(if (old) Color.Transparent else Entry.Gold, shape).border(1.dp, if (old) Entry.Line else Entry.Gold, shape),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val ink = if (old) Entry.Dim else Entry.Ink
        Text(day, color = ink, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 36.sp)
        Text(month, color = ink, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp)
    }
}
