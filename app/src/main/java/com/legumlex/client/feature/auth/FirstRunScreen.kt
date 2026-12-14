package com.legumlex.client.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.R
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.ColorPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.SecondaryText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Path
import android.os.Build
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import com.legumlex.client.ui.theme.grain
import kotlinx.coroutines.Job
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.util.lerp
import com.legumlex.client.ui.brand.LegumMark
import kotlin.math.hypot
import com.legumlex.client.feature.board.rememberReducedMotion
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// REQ-103 Amendment 7: the choice screen is two tall type cards on a near-black page, no pictures. Counsel left (swipe left), Client right (swipe right);
// a swipe or a tap on a card or its bar picks. The exit widens the chosen card to the full screen, the other slides out sideways, and the side screen's
// top is that card's colour with its heading.

private const val EXIT_MS = 420
private const val HANDOFF_MS = 350
private const val RISE_MS = 240
private const val RISE_STAGGER_MS = 60
private const val SWIPE_MS = 1600
private val GOLD = DeskYellow
private val PAGE = Color(0xFF1A1918)
private val CHOOSE_MUTED = Color(0xFFA9A49A)
private val ease = FastOutSlowInEasing

private val SairaBold = FontFamily(Font(R.font.saira_condensed_bold, FontWeight.Bold))
private val SairaLight = FontFamily(Font(R.font.saira_extra_condensed_light, FontWeight.Light))

/** A side's three colours: the card, its ink, its muted. */
internal class SideLook(val card: Color, val ink: Color, val muted: Color)
internal fun sideLook(side: Side) =
    if (side == Side.Counsel) SideLook(Color(0xFF2E2D2A), Color(0xFFF4F3EF), Color(0xFFA9A49A)) else SideLook(Color(0xFFF4F3EF), Color(0xFF151513), Color(0xFF5E5B55))

/** How much of the page colour lies over the side's card colour on the sign-in screen. */
const val SIDE_OVERLAY = 0.85f

/** The sign-in screen's background when it was reached from a side: that side's card colour, the page colour at 85% over it. */
@Composable
internal fun SideBackdrop(side: Side) {
    Box(Modifier.fillMaxSize().background(sideLook(side).card)) {
        Box(Modifier.fillMaxSize().background(Lex.colors.background.copy(alpha = SIDE_OVERLAY)))
    }
}

/** The brand: the mark and LEGUM LEX (Barlow Condensed), and optionally a quiet line at the right. */
@Composable
private fun BrandRow(ink: Color, right: String?, rightColor: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(40.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        LegumMark(size = 22.dp, fillColor = ink)
        Spacer(Modifier.width(10.dp))
        Text("LEGUM LEX", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp, letterSpacing = 1.1.sp, color = ink, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (right != null) Text(right, fontFamily = SairaLight, fontWeight = FontWeight.Light, fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = 0.16.em, color = rightColor, maxLines = 1)
    }
}

/** Vertical text, top to bottom (the glyphs turned a quarter clockwise), laid out with its turned size. */
private fun Modifier.vertical() = layout { m, _ ->
    val p = m.measure(Constraints())
    layout(p.height, p.width) { p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = 90f } }
}

/** A chevron 28dp square, stroke 1.25dp, round: pointing left for [dir] < 0, right for [dir] > 0. */
@Composable
private fun Chevron(dir: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(28.dp)) {
        fun x(f: Float) = if (dir < 0f) size.width * f else size.width * (1f - f)
        val p = Path().apply { moveTo(x(0.64f), size.height * 0.21f); lineTo(x(0.36f), size.height * 0.5f); lineTo(x(0.64f), size.height * 0.79f) }
        drawPath(p, color, style = Stroke(1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** A chevron's opacity: .18 up to 1 and back over one cycle, [k] steps behind the first in the swipe direction (each step 0.16s of 1.6s). */
internal fun chevronAlpha(t: Float, k: Int): Float {
    val p = ((t - 0.1f * k) % 1f + 1f) % 1f
    return 0.18f + 0.82f * (0.5f - 0.5f * kotlin.math.cos(2f * Math.PI.toFloat() * p))
}

/** The travelling dot's fade: in over the first 15% of the cycle, out over the last 15%. */
internal fun dotAlpha(t: Float): Float = minOf(t / 0.15f, (1f - t) / 0.15f, 1f).coerceIn(0f, 1f)

/** The swipe animation (the card's lower area): four chevrons pulsing in the swipe direction, a track with a dot travelling its width, the instruction. */
@Composable
private fun SwipeHint(dir: Float, label: String, look: SideLook, reduced: Boolean, modifier: Modifier = Modifier) {
    val cycle by rememberInfiniteTransition(label = "swipe").animateFloat(0f, 1f, infiniteRepeatable(tween(SWIPE_MS, easing = LinearEasing)), label = "t")
    val t = if (reduced) 0.5f else cycle
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
        Row {
            for (i in 0 until 4) {
                val k = if (dir < 0f) 3 - i else i
                Chevron(dir, look.ink.copy(alpha = if (reduced) 1f else chevronAlpha(t, k)))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(look.muted.copy(alpha = 0.5f)))
            val pos = if (reduced) 0.5f else ease.transform(t)
            val frac = if (dir < 0f) 1f - pos else pos
            Box(Modifier.offset(x = (maxWidth - 12.dp) * frac).size(12.dp).alpha(if (reduced) 1f else dotAlpha(t)).background(look.ink, androidx.compose.foundation.shape.CircleShape))
        }
        Text(label, fontFamily = SairaLight, fontWeight = FontWeight.Light, fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.16.em, color = look.muted, maxLines = 1)
    }
}

/** One tall card (the mockup's positions, absolute): heading, two vertical labels, the bullet label, the right-hand block, and the swipe animation. */
@Composable
private fun TallCard(side: Side, w: Dp, h: Dp, rest: Float, head: Float, reduced: Boolean) {
    val l = sideLook(side)
    Box(Modifier.size(w, h).background(l.card).clipToBounds()) {
        Text(SideCopy.cardHeading(side).joinToString("\n"), Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 18.dp).alpha(head),
            fontFamily = SairaBold, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 22.sp, letterSpacing = 0.01.em, color = l.ink)
        Box(Modifier.fillMaxSize().alpha(rest)) {
            fun Modifier.small() = this
            Text("LEGUM LEX", Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 8.dp).vertical(), fontFamily = SairaLight, fontWeight = FontWeight.Light, fontSize = 11.sp, lineHeight = 12.sp, letterSpacing = 0.16.em, color = l.muted, maxLines = 1, softWrap = false)
            Text(SideCopy.vertical(side), Modifier.align(Alignment.TopEnd).padding(top = 236.dp, end = 8.dp).vertical(), fontFamily = SairaLight, fontWeight = FontWeight.Light, fontSize = 11.sp, lineHeight = 12.sp, letterSpacing = 0.16.em, color = l.muted, maxLines = 1, softWrap = false)
            Row(Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 236.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(5.dp).background(l.ink))
                Spacer(Modifier.width(8.dp))
                Text(SideCopy.forLabel(side), fontFamily = SairaLight, fontWeight = FontWeight.Light, fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.08.em, color = l.muted, maxLines = 1)
            }
            Column(Modifier.align(Alignment.TopEnd).padding(top = 266.dp, end = 28.dp), horizontalAlignment = Alignment.End) {
                SideCopy.block(side).forEach { Text(it, fontFamily = SairaBold, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 20.sp, color = l.ink, maxLines = 1) }
            }
            // the animation's area: 210dp (less on a short screen, so it never meets the block above), inset 10 at the sides, 14 at the foot
            val area = (h - 14.dp - 340.dp).coerceIn(100.dp, 210.dp)
            SwipeHint(if (side == Side.Counsel) -1f else 1f, SideCopy.swipe(side), l, reduced, Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = 14.dp).height(area).fillMaxWidth())
        }
    }
}

/** The bar under a card: the pick label and a triangle. */
@Composable
private fun PickBar(side: Side, modifier: Modifier = Modifier) {
    val ink = Color(0xFF151513)
    Row(modifier.fillMaxWidth().height(48.dp).background(if (side == Side.Counsel) Color(0xFFF4F3EF) else GOLD).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(SideCopy.bar(side), Modifier.weight(1f), fontFamily = SairaLight, fontWeight = FontWeight.Light, fontSize = 17.sp, lineHeight = 20.sp, letterSpacing = 0.12.em, color = ink, maxLines = 1)
        Canvas(Modifier.size(12.dp)) {
            val p = Path().apply { moveTo(size.width * 2f / 12f, size.height / 12f); lineTo(size.width * 11f / 12f, size.height / 2f); lineTo(size.width * 2f / 12f, size.height * 11f / 12f); close() }
            drawPath(p, ink)
        }
    }
}

/**
 * The choice screen. A swipe left chooses Counsel, right chooses Client (past 30% of the width, or on a fling); a tap on a card or its bar picks too.
 * The exit: the chosen card widens to the full screen over the page colour, the other slides out sideways, then the side screen.
 */
@Composable
fun ChoiceScreen(onChoose: (Side) -> Unit) {
    val reduced = rememberReducedMotion()
    val exit = remember { Animatable(0f) }
    var picked by remember { mutableStateOf<Side?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    fun pick(s: Side) {
        if (picked != null) return
        picked = s
        scope.launch {
            if (reduced) exit.snapTo(1f) else exit.animateTo(1f, tween(EXIT_MS, easing = ease))
            onChoose(s)
        }
    }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(PAGE)) {
        val screenW = with(density) { maxWidth.toPx() }
        val flingPx = with(density) { 800.dp.toPx() }
        val e = exit.value
        val maxW = maxWidth; val maxH = maxHeight
        val sb = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val nb = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val cardW = (maxWidth - 24.dp - 8.dp) / 2
        val topY = sb + 12.dp + 40.dp + 16.dp
        val cardH = (maxHeight - topY - 12.dp - nb - 8.dp - 48.dp).coerceAtLeast(300.dp)
        Box(
            Modifier.fillMaxSize().draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { d -> if (picked == null) dragX += d },
                onDragStarted = { dragX = 0f },
                onDragStopped = { v -> dragVerdict(dragX, v, screenW, flingPx)?.let { pick(it) }; dragX = 0f },
            ),
        ) {
            BrandRow(Color(0xFFF4F3EF), "CHOOSE YOUR SIDE", CHOOSE_MUTED, Modifier.padding(start = 12.dp, end = 12.dp, top = sb + 12.dp).alpha((1f - e * 2f).coerceAtLeast(0f)))
            for (side in Side.entries) {
                val chosen = picked == side
                val other = picked != null && !chosen
                val x0 = if (side == Side.Counsel) 12.dp else 12.dp + cardW + 8.dp
                val x = if (chosen) x0 * (1f - e) else if (other) x0 + maxW * e * (if (side == Side.Counsel) -1f else 1f) else x0
                val y = if (chosen) topY * (1f - e) else topY
                val w = if (chosen) cardW + (maxW - cardW) * e else cardW
                val h = if (chosen) cardH + (maxH - cardH) * e else cardH
                val name = if (side == Side.Counsel) "Choose Counsel" else "Choose Client"
                Column(
                    Modifier.offset(x, y).clickable(role = Role.Button) { pick(side) }.semantics(mergeDescendants = true) { contentDescription = name },
                ) {
                    TallCard(side, w, h, rest = if (chosen) (1f - e * 2f).coerceAtLeast(0f) else 1f, head = if (chosen) (1f - ((e - 0.7f) / 0.3f).coerceIn(0f, 1f)) else 1f, reduced = reduced)
                    Spacer(Modifier.height(8.dp))
                    PickBar(side, Modifier.width(cardW).alpha(if (chosen) (1f - e * 2f).coerceAtLeast(0f) else 1f))
                }
            }
        }
    }
}

/** The side screen's light panel: a flat fill whose top edge is the diagonal cut, rising left to right. [e] lifts it from the bottom edge; [originX] is the box's left in screen px. */
@Composable
private fun SidePanel(cut: SideCut, screenW: Float, screenH: Float, originX: Float, e: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val yl = lerp(screenH, cut.leftY, e); val yr = lerp(screenH, cut.rightY, e)
        val path = Path().apply { moveTo(-originX, yl); lineTo(screenW - originX, yr); lineTo(screenW - originX, screenH + 2f); lineTo(-originX, screenH + 2f); close() }
        drawPath(path, color)
    }
}

/**
 * A side's screen: the photo on top (its subject above the cut), a flat light panel below it behind a diagonal cut: a tag chip, the heading, three
 * things the person gets, then Sign In and the side's second way in side by side and a quiet Change Side. Its content rises from the bottom with a
 * short stagger (the chip is already where the choice screen's title landed). The words are in [SideCopy].
 */
@Composable
fun SideSplashScreen(side: Side, onSignIn: () -> Unit, onSecondary: () -> Unit, onChangeSide: () -> Unit) {
    val reduced = rememberReducedMotion()
    val rise = remember { List(4) { Animatable(if (reduced) 1f else 0f) } }
    LaunchedEffect(Unit) { if (!reduced) rise.forEachIndexed { i, a -> launch { delay(i * RISE_STAGGER_MS.toLong()); a.animateTo(1f, tween(RISE_MS, easing = ease)) } } }
    val density = LocalDensity.current
    val lift = with(density) { 400.dp.toPx() }
    fun Modifier.rises(i: Int) = graphicsLayer { translationY = (1f - rise[i].value) * lift }
    val nav = WindowInsets.navigationBars.getBottom(density).toFloat()
    val panel = Lex.colors.background
    val ink = OrbInk
    val look = sideLook(side)
    // The hand-off to the sign-in screen: the panel drops out, the page colour washes up over the picture (which grows to full height), the brand
    // row fades; then the sign-in opens on exactly this picture.
    val go = remember { Animatable(0f) }
    val handScope = rememberCoroutineScope()
    fun handOff(then: () -> Unit) {
        if (go.isRunning || go.value > 0f) return
        if (reduced) then() else handScope.launch { go.animateTo(1f, tween(HANDOFF_MS, easing = ease)); then() }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(look.card)) {
        val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
        val cut = sideCut(w, h, nav, density.density)
        // the top is the chosen card's colour with its heading (the card has just widened into it)
        Text(SideCopy.cardHeading(side).joinToString("\n"), Modifier.align(Alignment.TopStart).padding(start = 26.dp, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp + 40.dp + 16.dp + 18.dp).graphicsLayer { alpha = 1f - go.value },
            fontFamily = SairaBold, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 22.sp, letterSpacing = 0.01.em, color = look.ink)
        Box(Modifier.fillMaxSize().background(panel.copy(alpha = SIDE_OVERLAY * go.value)))
        BrandRow(look.ink, null, look.muted, Modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 12.dp).graphicsLayer { alpha = 1f - go.value })
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = (go.value / 0.86f).coerceAtMost(1f) * size.height * 0.7f }) {
        SidePanel(cut, w, h, 0f, 1f, panel, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            Box(Modifier.height(24.dp).clip(RoundedCornerShape(6.dp)).background(Lex.colors.secondary).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(SideCopy.tag(side).uppercase(), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.rises(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SideCopy.benefits(side).forEach { line ->
                    Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).background(GOLD))
                        Spacer(Modifier.width(12.dp))
                        Text(line, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.rises(2), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OneLineButton("Sign In", BarBlack, OffWhite, null, Modifier.weight(1f), { handOff(onSignIn) })
                OneLineButton(SideCopy.second(side), OffWhite, ink, null, Modifier.weight(1f), { handOff(onSecondary) })
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(36.dp).rises(3).clickable(onClick = onChangeSide), contentAlignment = Alignment.Center) {
                Text("Change Side", style = MaterialTheme.typography.labelLarge, color = SecondaryText, maxLines = 1)
            }
        }
        }
    }
}

/** A one-row button: 15 sp, stepping to 13 sp to fit, then an ellipsis; 52dp tall, 12dp radius. */
@Composable
private fun OneLineButton(text: String, fill: Color, textColor: Color, border: Color?, modifier: Modifier, onClick: () -> Unit) {
    var size by remember(text) { mutableStateOf(15) }
    Box(modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).background(fill).then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(12.dp)) else Modifier).clickable(onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = size.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium, color = textColor,
            onTextLayout = { r -> if (r.hasVisualOverflow && size > 13) size = 13 })
    }
}
