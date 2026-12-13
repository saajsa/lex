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

// REQ-103 Amendment 6: the choice screen is a versus screen: two equal halves, two pictures. Counsel left (slides down from the top), Client right
// (slides up from the bottom); a swipe or a tap chooses. The exit has no cross-fade: the chosen half brightens and zooms, the other leaves the way
// it came, the chosen half widens to full screen over solid black, its title travels up to be the side screen's heading, then the buttons rise.

private const val ENTER_MS = 600
private const val EXIT_MS = 330
private const val RETURN_MS = 250
private const val DRIFT_MS = 12000
private const val RISE_MS = 240
private const val RISE_STAGGER_MS = 60
private const val KEEP_TOP = 0.87f      // the pictures carry a sparkle mark at the lower right (below 88%): only the top 87% is ever drawn, filled to the edges
private val BRASS = Color(0xFFC8A04A)   // the seam and the rule over each title: the only accent on these screens (the client app has no yellow of its own)
private val OFF_WHITE = Color(0xFFF4F4F2)
private const val BUTTONS_DP = 172      // Sign In 52 + 12 + second 52 + 16 + Change Side 40
private const val TITLE_START_DP = 48   // the choice title's foot above the bottom inset
private const val TITLE_END_DP = 24 + BUTTONS_DP + 24 // the side heading's foot: page margin, the buttons, 24 clear
private const val TITLE_SP = 38f
private const val HEADING_SP = 40f

private var nudged = false              // the teaching nudge runs once per launch

/** The texture's strength through the exit: full until the last third, then fading to nothing, so the side screen settles clean. */
internal fun textureShow(exit: Float): Float = 1f - ((exit - 2f / 3f) * 3f).coerceIn(0f, 1f)

/** Where the travelling title's centre sits, as a fraction of the screen width, when Counsel holds [split] of it: the middle of the chosen half. */
internal fun titleCentre(side: Side, split: Float): Float = if (side == Side.Counsel) split / 2f else 1f - (1f - split) / 2f

private val ease = FastOutSlowInEasing

/** Fraunces, SemiBold at its largest optical size and softest (the app's chamber serif, see ahc/theme/Type.kt), for the two titles. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val FrauncesSemi = FontFamily(
    Font(
        R.font.fraunces, FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600), FontVariation.Setting("opsz", 144f), FontVariation.Setting("SOFT", 100f)),
    ),
)

@Composable
private fun versusPainter(side: Side): Painter {
    val img = ImageBitmap.imageResource(if (side == Side.Client) R.drawable.versus_client else R.drawable.versus_counsel)
    return remember(img) { BitmapPainter(img, srcSize = IntSize(img.width, (img.height * KEEP_TOP).toInt())) }
}

/** The pair grade: Counsel a little cooler and desaturated, Client a little warmer and 8% darker, so both sit at one exposure. */
private fun grade(side: Side): ColorFilter {
    val (sat, r, g, b) = if (side == Side.Counsel) listOf(0.85f, 0.96f, 1f, 1.04f) else listOf(0.9f, 0.92f * 1.03f, 0.92f, 0.92f * 0.95f)
    val m = ColorMatrix().apply { setToSaturation(sat) }
    m *= ColorMatrix(floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    return ColorFilter.colorMatrix(m)
}

/**
 * One picture, graded, filled to every edge, with its effects: the first 18% blurred a little (API 31+) so the middle stays sharpest, a faint
 * light bloom at its window, a soft vignette, and the app's paper grain. [scale] is the entrance settle, the drift and the exit zoom.
 */
@Composable
private fun Picture(side: Side, scale: () -> Float) {
    val filter = remember(side) { grade(side) }
    val painter = versusPainter(side)
    val windowX = if (side == Side.Counsel) 0.3f else 0.74f
    Box(Modifier.fillMaxSize().grain()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { val k = scale(); scaleX = k; scaleY = k }.drawWithContent {
                drawContent()
                drawRect(Brush.radialGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.25f), center = center, radius = hypot(size.width, size.height) / 2f))
                drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), center = Offset(size.width * windowX, size.height * 0.14f), radius = size.width * 0.9f), blendMode = BlendMode.Screen)
            },
        ) {
            Image(painter, null, contentScale = ContentScale.Crop, alignment = Alignment.Center, colorFilter = filter, modifier = Modifier.fillMaxSize())
            if (Build.VERSION.SDK_INT >= 31) {
                Image(painter, null, contentScale = ContentScale.Crop, alignment = Alignment.Center, colorFilter = filter,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        val r = 6.dp.toPx()
                        renderEffect = BlurEffect(r, r, TileMode.Clamp)
                    }.drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0f to Color.Black, 0.18f to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    })
            }
        }
    }
}

/** A smooth fade from clear to 72% black over the bottom 42%, for the type; no band edge. */
@Composable
private fun BottomScrim(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().fillMaxHeight(0.42f).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))))

/** The brand over the seam: the app's own mark and name, on a top scrim laid equally over both pictures so the name reads the same on each. */
@Composable
private fun BrandTop() {
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.24f).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))))
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        LegumMark(size = 24.dp, fillColor = Color.White)
        Spacer(Modifier.width(8.dp))
        Text("Legum Lex", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
    }
}

/** The short brass rule that hangs a title off the seam's colour. */
@Composable
private fun Rule(alpha: Float = 1f) = Box(Modifier.width(24.dp).height(2.dp).background(BRASS.copy(alpha = alpha)))

@Composable
private fun Title(text: String, size: Float, alpha: Float = 1f, modifier: Modifier = Modifier) =
    Text(text, fontFamily = FrauncesSemi, fontSize = size.sp, lineHeight = (size + 4f).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp,
        color = Color.White.copy(alpha = alpha), maxLines = 1, softWrap = false, modifier = modifier)

@Composable
private fun Hint(text: String, alpha: Float = 1f) =
    Text(text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.7f * alpha), maxLines = 1)

/**
 * The choice screen. Dragging moves the seam (left widens Counsel, right widens Client; the other picture is pushed, not squashed); past 30% of the
 * width, or on a fling, it commits and the exit runs; otherwise the seam returns to the centre. A tap on a half picks it too.
 */
@Composable
fun ChoiceScreen(onChoose: (Side) -> Unit) {
    val reduced = rememberReducedMotion()
    val enter = remember { Animatable(if (reduced) 1f else 0f) }
    val exit = remember { Animatable(0f) }
    val drift = remember { Animatable(0f) }
    var seam by remember { mutableFloatStateOf(0.5f) }  // Counsel's share of the width
    var from by remember { mutableFloatStateOf(0.5f) }  // where the seam was when a side was picked
    var picked by remember { mutableStateOf<Side?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val nudge = remember { arrayOfNulls<Job>(1) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        launch { enter.animateTo(1f, tween(ENTER_MS, easing = ease)) }
        launch { delay(ENTER_MS.toLong()); drift.animateTo(1f, tween(DRIFT_MS, easing = ease)) } // one slow drift, then it holds
    }
    fun pick(s: Side) {
        if (picked != null) return
        nudge[0]?.cancel()
        from = seam
        picked = s
        scope.launch {
            if (reduced) exit.snapTo(1f) else exit.animateTo(1f, tween(EXIT_MS, easing = ease))
            onChoose(s)
        }
    }
    val density = LocalDensity.current
    val nav = WindowInsets.navigationBars.getBottom(density).toFloat()
    val seamTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 24.dp + 24.dp + 12.dp
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val flingPx = with(density) { 800.dp.toPx() }
        // 'Counsel' keeps 24dp from each edge of its half: 38sp, stepping down to 32sp if it must.
        val titleSp = remember(screenW) {
            val w = measurer.measure(AnnotatedString("Counsel"), TextStyle(fontFamily = FrauncesSemi, fontWeight = FontWeight.SemiBold, fontSize = TITLE_SP.sp, letterSpacing = (-0.5).sp)).size.width
            (TITLE_SP * (screenW / 2f - 2 * 24.dp.value * density.density) / w).coerceIn(32f, TITLE_SP)
        }
        // The one teaching nudge: the seam slides 24dp and back, once per launch.
        LaunchedEffect(Unit) {
            if (reduced || nudged) return@LaunchedEffect
            delay(ENTER_MS + 600L)
            if (picked == null && dragX == 0f) {
                nudged = true
                nudge[0] = scope.launch {
                    animate(0.5f, 0.5f - 24.dp.toPx(density) / screenW, animationSpec = tween(200, easing = ease)) { v, _ -> seam = v }
                    animate(seam, 0.5f, animationSpec = tween(200, easing = ease)) { v, _ -> seam = v }
                }
            }
        }
        val split = picked?.let { lerp(from, if (it == Side.Counsel) 1f else 0f, exit.value) } ?: seam
        val counselW = split * screenW
        Box(
            Modifier.fillMaxSize().draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { d -> if (picked == null) { dragX += d; seam = (0.5f - dragX / screenW).coerceIn(0.12f, 0.88f) } },
                onDragStarted = { nudge[0]?.cancel(); dragX = 0f },
                onDragStopped = { v ->
                    val verdict = dragVerdict(dragX, v, screenW, flingPx)
                    if (verdict != null) pick(verdict) else scope.launch { animate(seam, 0.5f, animationSpec = tween(RETURN_MS, easing = ease)) { x, _ -> seam = x } }
                    dragX = 0f
                },
            ),
        ) {
            Half(Side.Counsel, "Counsel", "Swipe Left", dir = -1f, enter = enter.value, exit = exit.value, drift = drift.value, picked = picked, titleSp = titleSp,
                widthPx = counselW, screenW = screenW, screenH = screenH, reduced = reduced, modifier = Modifier.align(Alignment.CenterStart)) { pick(Side.Counsel) }
            Half(Side.Client, "Client", "Swipe Right", dir = 1f, enter = enter.value, exit = exit.value, drift = drift.value, picked = picked, titleSp = titleSp,
                widthPx = screenW - counselW, screenW = screenW, screenH = screenH, reduced = reduced, modifier = Modifier.align(Alignment.CenterEnd)) { pick(Side.Client) }
            // The seam: a 1dp brass rule, the only accent; it starts below the brand.
            if (picked == null) Box(Modifier.offset { IntOffset(counselW.roundToInt(), 0) }.fillMaxHeight().width(1.dp).padding(top = seamTop).background(BRASS))
            BrandTop()
            // The chosen title leaves its half and travels up to where the side screen holds its heading, growing 38 to 40 and moving to the left margin.
            picked?.let { s ->
                Column(Modifier.align(Alignment.BottomStart).graphicsLayer {
                    val e = exit.value
                    val sc = lerp(1f, HEADING_SP / titleSp, e)
                    val endCx = 24.dp.toPx() + size.width * sc / 2f
                    val cx = (1f - e) * titleCentre(s, split) * screenW + e * endCx
                    translationX = cx - size.width / 2f
                    translationY = -lerp(nav + TITLE_START_DP.dp.toPx(), nav + TITLE_END_DP.dp.toPx(), e) + (1f - sc) * size.height / 2f
                    scaleX = sc; scaleY = sc
                }) {
                    Rule()
                    Spacer(Modifier.height(12.dp))
                    Title(if (s == Side.Client) "Client" else "Counsel", titleSp)
                }
            }
        }
    }
}

private fun androidx.compose.ui.unit.Dp.toPx(density: androidx.compose.ui.unit.Density) = with(density) { toPx() }

@Composable
private fun Half(
    side: Side, label: String, hint: String, dir: Float, enter: Float, exit: Float, drift: Float, picked: Side?, titleSp: Float,
    widthPx: Float, screenW: Float, screenH: Float, reduced: Boolean, modifier: Modifier, onPick: () -> Unit,
) {
    val chosen = picked == side
    val other = picked != null && !chosen
    val density = LocalDensity.current
    Box(
        modifier.width(with(density) { widthPx.coerceAtLeast(0f).toDp() }).fillMaxHeight().clipToBounds().graphicsLayer {
            // Entrance: Counsel drops in from the top, Client rises from the bottom. Exit: the other half goes back the way it came.
            translationY = if (other) dir * exit * size.height else dir * (1f - enter) * size.height
        }.clickable(onClick = onPick),
    ) {
        // The picture keeps its own size and is anchored to the seam: a narrower half is pushed off the edge, never squashed; a wider one shows more.
        Box(
            Modifier.align(if (side == Side.Counsel) Alignment.CenterEnd else Alignment.CenterStart)
                .requiredWidth(with(density) { maxOf(screenW / 2f, widthPx).toDp() }).fillMaxHeight(),
        ) {
            // Settles from 1.06 to 1.0 on entrance, drifts to 1.03 once; the chosen one ends at the side screen's 1.04.
            Picture(side) {
                val base = (1f + 0.06f * (1f - enter)) * (1f + 0.03f * drift)
                if (chosen) lerp(base, 1.04f, exit) else base
            }
        }
        // The AI texture of the sign-in screen, in white, centred on the seam (it rides with it) and fading out through the exit's last third.
        AiTexture(Modifier.fillMaxSize(), heightDp = with(density) { screenH.toDp().value }, hubYDp = with(density) { (screenH / 2f).toDp().value }, show = textureShow(exit),
            reduced = reduced, ink = Color.White, widthDp = with(density) { screenW.toDp().value }, lineHub = true,
            shiftPx = { (if (side == Side.Counsel) widthPx else 0f) - screenW / 2f }, gain = 3.5f, cap = 0.5f)
        // The chosen half brightens a touch (its scrim lifts); the other dims to 40% as it leaves.
        BottomScrim(Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = if (chosen) 1f - 0.25f * exit else 1f })
        if (other) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f * exit)))
        // The chosen half's rule and title are the travelling ones; only its hint stays and fades.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(horizontalAlignment = Alignment.Start) {
                Rule(alpha = if (chosen) 0f else 1f)
                Spacer(Modifier.height(12.dp))
                Title(label, titleSp, alpha = if (chosen) 0f else 1f)
                Spacer(Modifier.height(8.dp))
                Hint(hint, alpha = if (chosen) (1f - exit * 3f).coerceAtLeast(0f) else 1f)
            }
        }
    }
}

/**
 * A side's screen: the same picture, brand and heading the choice screen ends on, then the buttons rise from the bottom with a short stagger: Sign In,
 * the side's second way in (Open An Account, or Register As Counsel), and a small Change Side.
 */
@Composable
fun SideSplashScreen(side: Side, onSignIn: () -> Unit, onSecondary: () -> Unit, onChangeSide: () -> Unit) {
    val reduced = rememberReducedMotion()
    val rise = remember { List(3) { Animatable(if (reduced) 1f else 0f) } }
    LaunchedEffect(Unit) { if (!reduced) rise.forEachIndexed { i, a -> launch { delay(i * RISE_STAGGER_MS.toLong()); a.animateTo(1f, tween(RISE_MS, easing = ease)) } } }
    val lift = with(LocalDensity.current) { 300.dp.toPx() }
    fun Modifier.rises(i: Int) = graphicsLayer { translationY = (1f - rise[i].value) * lift }
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Picture(side) { 1.04f }
        BottomScrim(Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = 0.75f })
        BrandTop()
        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = nav + TITLE_END_DP.dp)) {
            Rule()
            Spacer(Modifier.height(12.dp))
            Title(if (side == Side.Client) "Client" else "Counsel", HEADING_SP)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.rises(0)) { OneLineButton("Sign In", primary = true, onClick = onSignIn) }
            Box(Modifier.rises(1)) { OneLineButton(if (side == Side.Client) "Open An Account" else "Register As Counsel", primary = false, onClick = onSecondary) }
            Box(Modifier.padding(top = 4.dp).rises(2)) { OneLineButton("Change Side", primary = null, onClick = onChangeSide) }
        }
    }
}

/** A one-row button: 15 sp, stepping to 13 sp to fit, then an ellipsis. [primary] true is off-white, false is a white hairline, null is plain text. */
@Composable
private fun OneLineButton(text: String, primary: Boolean?, onClick: () -> Unit) {
    var size by remember(text) { mutableStateOf(15) }
    val shape = RoundedCornerShape(12.dp)
    val base = Modifier.fillMaxWidth().heightIn(min = if (primary == null) 40.dp else 52.dp).clip(shape)
    val look = when (primary) {
        true -> base.background(OFF_WHITE)
        false -> base.border(1.dp, Color.White.copy(alpha = 0.4f), shape)
        null -> base
    }
    Box(look.clickable(onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = (if (primary == null) 14 else size).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            fontWeight = if (primary == null) FontWeight.Normal else FontWeight.Medium, color = if (primary == true) Color(0xFF141414) else Color.White.copy(alpha = if (primary == null) 0.8f else 1f),
            onTextLayout = { r -> if (r.hasVisualOverflow && size > 13) size = 13 })
    }
}
