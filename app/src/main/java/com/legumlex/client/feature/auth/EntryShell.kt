package com.legumlex.client.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.ui.brand.bandsMonogram
import com.legumlex.client.ui.theme.Display

/*
 * REQ-158: the entry window's shell: the paper sheet, the ink room with the curved cut, the header and the bottom strip.
 * The geometry is the mockup's and lives only here; steps add their content in the room's slot.
 * The window has its own fixed colours, in either theme.
 */

internal object Entry {
    val Ink = Color(0xFF151513)
    val Room = Color(0xFF1D1C1A)
    val Paper = Color(0xFFF4F3EF)
    val Gold = Color(0xFFF5C518)
    val Mute = Color(0xFFA3A19A)
    val Dim = Color(0xFF8A877F)
    val Line = Color(0xFF2C2B28)
    val Edge = Color(0xFF3A3833)
    val Rule = Color(0xFFDDDBD4)
    val Error = Color(0xFFFF9C8F)
    val Ease = CubicBezierEasing(.2f, .7f, .2f, 1f)
}

/** The measures that change on narrow phones (the mockup's 380 and 320 breakpoints). */
internal data class EntryMetrics(val small: Boolean, val tiny: Boolean, val largeText: Boolean = false) {
    val gutter: Dp = if (small) 16.dp else 24.dp
    // Larger text: the switch grows leftwards so the words keep their room, and its icons go.
    val switchWidth: Dp = (if (tiny) 140.dp else if (small) 148.dp else 198.dp).let { if (largeText) maxOf(it, 180.dp) else it }
    val switchIcons: Boolean = !small && !largeText
    /** One half of the switch (the black pill): Sign In and Sign Up are this size too. */
    val pillWidth: Dp = (switchWidth - 8.dp) / 2
    companion object { fun of(widthDp: Int, fontScale: Float = 1f) = EntryMetrics(widthDp <= 380, widthDp <= 320, fontScale > 1.15f) }
}

private val PILL_HEIGHT = 40.dp

/** The ink room: rounded, its bottom right rising under the switch in one soft step. */
private class RoomShape(val switchWidth: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val w = size.width; val h = size.height
        val k = .82f; val r = 24.dp.toPx(); val up = (26.dp * k).toPx()
        val x = w - switchWidth.toPx() - (50.dp * k).toPx()
        fun c(n: Float) = x + (n.dp * k).toPx()
        Outline.Generic(Path().apply {
            moveTo(r, 0f); lineTo(w - r, 0f); quadraticTo(w, 0f, w, r)
            lineTo(w, h - up - r); quadraticTo(w, h - up, w - r, h - up)
            lineTo(c(44f), h - up); cubicTo(c(14f), h - up, c(20f), h, c(-14f), h)
            lineTo(r, h); quadraticTo(0f, h, 0f, h - r); lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); close()
        })
    }
}

/**
 * The window. [header] sits in the room's top right; [room] fills the room under it (its box starts at the room's top);
 * [strip] is the bottom left of the paper. With the keyboard up the strip goes under it and the room has a plain edge, so
 * a foot pinned to the room's bottom rides above the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryShell(
    side: Side,
    onSide: (Side) -> Unit,
    header: @Composable RowScope.(EntryMetrics) -> Unit,
    strip: @Composable () -> Unit,
    onMarkPlaced: (LayoutCoordinates) -> Unit = {},
    showMark: Boolean = true,
    /** The room's colour: the splash's ground while the paper is still to come. */
    ground: () -> Color = { Entry.Ink },
    contentAlpha: () -> Float = { 1f },
    room: @Composable BoxScope.(EntryMetrics) -> Unit,
) {
    val m = EntryMetrics.of(LocalConfiguration.current.screenWidthDp, LocalDensity.current.fontScale)
    val keyboard = WindowInsets.isImeVisible
    // Held here, not in the header: the header leaves with the keyboard and must not replay on its return.
    val fold = rememberSideFold(side)
    // A short room with the keyboard up (landscape): the header gives its place to the field.
    val hideHeader = keyboard && heightAboveKeyboard() < KEYBOARD_ROOM_DP
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val stripH = maxOf(64.dp, nav + 39.dp)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxSize().statusBarsPadding()
                .then(if (keyboard) Modifier.imePadding() else Modifier).padding(horizontal = 8.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(bottom = if (keyboard) 8.dp else 0.dp)
                    .clip(if (keyboard) RoundedCornerShape(24.dp) else RoomShape(m.switchWidth)).drawBehind { drawRect(ground()) }
                    .semantics { isTraversalGroup = true },
            ) {
                room(m)
                if (!hideHeader) Row(
                    // TalkBack reads the header before the room's content, which is drawn under it.
                    Modifier.fillMaxWidth().padding(start = m.gutter, end = m.gutter, top = 18.dp)
                        .semantics { isTraversalGroup = true; traversalIndex = -1f },
                    verticalAlignment = Alignment.Top,
                ) {
                    // The lock-up: the finished mark (as the splash left it) and whose side this is.
                    Row(Modifier.padding(top = 4.dp).height(39.dp), verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.size(34.dp, 39.dp).onGloballyPositioned(onMarkPlaced).alpha(if (showMark) 1f else 0f)
                            .markAt(LocalDensity.current.density) { foldProgress(fold.ms.value) })
                        if (!m.tiny) SideWord(fold, Modifier.padding(start = 10.dp).alpha(contentAlpha()))
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.alpha(contentAlpha()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { header(m) }
                }
            }
            if (!keyboard) Box(Modifier.fillMaxWidth().height(stripH).alpha(contentAlpha())) {
                Box(Modifier.align(Alignment.TopStart).padding(start = m.gutter).offset(y = 2.dp)) { strip() }
                SideSwitch(side, onSide, m, Modifier.align(Alignment.TopEnd).offset(y = (-13).dp))
            }
        }
    }
}

/** Under this height (landscape) the lede goes, and with the keyboard up the header. */
internal const val SHORT_SCREEN_DP = 500

/** With less than this above the keyboard, the header and step line give their place to the field; with less than [FOOT_ROOM_DP], the foot too. */
internal const val KEYBOARD_ROOM_DP = 460
internal const val FOOT_ROOM_DP = 260

@Composable
internal fun heightAboveKeyboard(): Int {
    val density = LocalDensity.current
    return LocalConfiguration.current.screenHeightDp - (WindowInsets.ime.getBottom(density) / density.density).toInt()
}

/** The mark's 60-unit view is 56dp; its centre sits at (16.7, 19.3) in the 34x39 lock box. */
internal const val MARK_DP = 56f
internal val MarkCentre = androidx.compose.ui.unit.DpOffset(16.7.dp, 19.3.dp)
/** The corner of a change of side: the mark folds as the splash did and the word rolls. Read [ms] in the draw phase only. */
private class SideFold(side: Side) {
    val ms = Animatable(FOLD_MS.toFloat())
    var from by mutableStateOf(side.name)
    var to by mutableStateOf(side.name)
    /** Where each of [from]'s letters stood when the roll began. */
    var fromAt = FloatArray(7)
    var dir = 1
}

@Composable
private fun rememberSideFold(side: Side): SideFold {
    val still = com.legumlex.client.feature.board.rememberReducedMotion()
    val change = remember { SideChange(side) }
    val fold = remember { SideFold(side) }
    LaunchedEffect(side) {
        if (!change.plays(side, still)) {
            fold.to = side.name
            return@LaunchedEffect
        }
        // A second change midway starts from the word on show, where its letters are.
        val t = fold.ms.value
        val early = t < 800f
        fold.fromAt = FloatArray(7) { if (early) rollOut(t, it, fold.fromAt[it], fold.dir) else rollIn(t, it, fold.dir) }
        fold.ms.snapTo(0f)
        if (!early) fold.from = fold.to
        fold.to = side.name
        fold.dir = if (side == Side.Counsel) 1 else -1
        fold.ms.animateTo(FOLD_MS.toFloat(), tween(FOLD_MS, easing = LinearEasing))
    }
    return fold
}

/** The side's word beside the mark. It keeps the widest word's room; TalkBack reads the one word. */
@Composable
private fun SideWord(fold: SideFold, modifier: Modifier) {
    Box(modifier.clipToBounds().clearAndSetSemantics { text = AnnotatedString(fold.to.uppercase()) }) {
        EntryCap(Side.Counsel.name, Modifier.alpha(0f))
        Letters(fold.from) { rollOut(fold.ms.value, it, fold.fromAt[it], fold.dir) }
        Letters(fold.to) { rollIn(fold.ms.value, it, fold.dir) }
    }
}

/** Each letter is the whole word clipped to itself, so it sits exactly where the still word has it. [offset] is read in the draw phase. */
@Composable
private fun Letters(word: String, offset: (Int) -> Float) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val boxes = remember(word, density) {
        val laid = measurer.measure(word.uppercase(), capStyle)
        List(word.length) { laid.getBoundingBox(it) }
    }
    Box {
        boxes.forEachIndexed { i, box ->
            EntryCap(word, Modifier.graphicsLayer {
                val f = offset(i)
                translationY = f * size.height
                rotationX = -70f * f
                alpha = 1f - kotlin.math.abs(f)
            }.drawWithContent { clipRect(left = box.left, right = box.right) { this@drawWithContent.drawContent() } })
        }
    }
}

/** The finished mark, drawn about [MarkCentre] of the lock box (it overhangs the box; nothing is clipped). */
@Composable
private fun Modifier.markAt(density: Float, progress: () -> Float): Modifier =
    // bandsMonogram centres on its own box: shift the box so that centre is MarkCentre.
    offset(MarkCentre.x - 17.dp, MarkCentre.y - 19.5.dp).graphicsLayer().bandsMonogram(Color.White, { _, _ -> MARK_DP * density / 60f }, progress)

private val capStyle = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.2.sp, lineHeight = 13.sp)

@Composable
internal fun EntryCap(text: String, modifier: Modifier = Modifier, color: Color = Entry.Gold) =
    Text(text.uppercase(), modifier, color = color, style = capStyle)

/** A header button: Sign In, Sign Up, Close. [width] is the switch's pill for the first two; Close is as wide as its words. */
@Composable
internal fun EntryHeaderButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, filled: Boolean, width: Dp? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    // 48dp to touch, the pill's height to see.
    Box(
        Modifier.height(48.dp).clip(shape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(PILL_HEIGHT).then(if (width != null) Modifier.width(width) else Modifier).clip(shape)
                .background(if (filled) Entry.Paper else Color.Transparent).border(1.dp, if (filled) Entry.Paper else Entry.Line, shape)
                .padding(horizontal = if (width != null) 0.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            if (icon != null) Image(icon, null, Modifier.size(if (width != null) 19.dp else 16.dp))
            Text(text, color = if (filled) Entry.Ink else Entry.Paper, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SideSwitch(side: Side, onSide: (Side) -> Unit, m: EntryMetrics, modifier: Modifier) {
    val still = com.legumlex.client.feature.board.rememberReducedMotion()
    val at by animateFloatAsState(if (side == Side.Counsel) 1f else 0f, if (still) snap() else tween(550, easing = Entry.Ease), label = "side")
    val half = m.pillWidth
    Box(
        modifier.size(m.switchWidth, 48.dp).background(Entry.Paper, RoundedCornerShape(15.dp))
            .border(1.dp, Entry.Rule, RoundedCornerShape(15.dp)).semantics { contentDescription = "Who is signing in" },
    ) {
        Box(Modifier.padding(4.dp).offset(x = half * at).size(half, PILL_HEIGHT).background(Entry.Ink, RoundedCornerShape(11.dp)))
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            listOf(Side.Client, Side.Counsel).forEach { s ->
                val on = s == side
                val ink = if (on) Entry.Paper else Entry.Ink
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = { onSide(s) }),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bg = if (on) Entry.Ink else Entry.Paper
                    if (m.switchIcons) Image(if (s == Side.Client) Duo.person(ink, bg, Entry.Ink, Entry.Gold) else Duo.band(ink), null, Modifier.size(19.dp))
                    Text(s.name, color = ink, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

/**
 * The step line of a sign up (steps B and C): "Step 2 of 5" and a node per step, those before [current] ticked.
 * [onStep] goes back to an answered step.
 */
@Composable
internal fun EntryStepLine(steps: List<String>, current: Int, modifier: Modifier = Modifier, onStep: (Int) -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // Barlow is narrower and shorter than the mockup's Oswald: 13sp stands where its 11px does.
        Text(buildAnnotatedString {
            if (current < steps.size) {
                append("STEP "); withStyle(SpanStyle(color = Entry.Gold)) { append("${current + 1}") }; append(" OF ${steps.size}")
            } else withStyle(SpanStyle(color = Entry.Gold)) { append("DONE") }
        }, color = Entry.Dim, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 2.2.sp, lineHeight = 13.sp, maxLines = 1)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            steps.forEachIndexed { i, name ->
                val was = i < current
                val back = i in 1 until current && current < steps.size
                Box(
                    Modifier.size(16.dp).clip(CircleShape)
                        .background(if (was) Entry.Gold else Color.Transparent)
                        .border(1.5.dp, if (i <= current) Entry.Gold else Color(0xFF45433D), CircleShape)
                        .clickable(enabled = back, onClick = { onStep(i) })
                        .semantics { contentDescription = "Step ${i + 1}, $name"; stateDescription = if (was) "Done" else if (i == current) "Current" else "Not yet" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (was) Image(Lines.check(Entry.Ink), null, Modifier.size(10.dp))
                    else if (i == current) Box(Modifier.size(6.dp).background(Entry.Gold, CircleShape))
                }
                if (i < steps.lastIndex) Box(Modifier.weight(1f).padding(horizontal = 5.dp).height(2.dp).background(if (was) Entry.Gold else Color(0xFF34322E)))
            }
        }
    }
}

/** The pinned foot of a sign up step (steps B and C): back, then the step's button. Put it at the bottom of the room. */
@Composable
internal fun EntryFoot(next: String, enabled: Boolean, onBack: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).clip(shape).border(1.dp, Entry.Line, shape).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack)
            .semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { Image(Lines.left(Entry.Paper), null, Modifier.size(19.dp)) }
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(shape).background(if (enabled) Entry.Paper else Color(0xFF2A2926))
                .clickable(enabled = enabled, role = Role.Button, onClick = onNext),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(next, color = if (enabled) Entry.Ink else Entry.Dim, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            Image(Lines.next(if (enabled) Entry.Ink else Entry.Dim), null, Modifier.size(20.dp))
        }
    }
}

@Preview(widthDp = 374)
@Composable
private fun StepPartsPreview() = Column(Modifier.background(Entry.Ink).padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
    EntryStepLine(listOf("Google account", "Enrolment", "Where you practise", "Mobile", "Confirm and open"), current = 2)
    EntryFoot("Continue", enabled = true, onBack = {}, onNext = {})
}
