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

// REQ-103 Amendment 6: the choice screen is a versus screen: two equal halves, two pictures. Counsel left (slides down from the top), Client right
// (slides up from the bottom); a swipe or a tap chooses. The exit has no cross-fade: the chosen half brightens and zooms, the other leaves the way
// it came, the chosen half widens to full screen over solid black, its title travels up to be the side screen's heading, then the buttons rise.

private const val ENTER_MS = 600
private const val EXIT_MS = 330
private const val RETURN_MS = 250
private const val DRIFT_MS = 12000
private const val HANDOFF_MS = 350
private const val RISE_MS = 240
private const val RISE_STAGGER_MS = 60
private const val KEEP_TOP = 0.87f      // the pictures carry a sparkle mark at the lower right (below 88%): only the top 87% is ever drawn, filled to the edges
// The sign-in screen's own colours and type (LoginScreen.kt): ink OrbInk, its yellow, its black and off-white buttons, its page colour and text roles.
private val GOLD = DeskYellow
private const val TITLE_START_DP = 48   // the choice title's foot above the bottom inset
private const val TITLE_SP = 40f
private const val SIDE_FOCUS = 0.1f    // the side photo's vertical focus (-1 top, 1 bottom): the subject sits above the cut
private const val FADE_DP = 96          // the photo fades into the light panel over this height
private const val PANEL_DP = 120        // the choice panel above the bottom inset: 16 air, rule 2 + 12, title 42, 8, hint 16, 24 margin

private var nudged = false              // the teaching nudge runs once per launch

/** The texture's strength through the exit: full until the last third, then fading to nothing, so the side screen settles clean. */
internal fun textureShow(exit: Float): Float = 1f - ((exit - 2f / 3f) * 3f).coerceIn(0f, 1f)

/** Where the travelling title's centre sits, as a fraction of the screen width, when Counsel holds [split] of it: the middle of the chosen half. */
internal fun titleCentre(side: Side, split: Float): Float = if (side == Side.Counsel) split / 2f else 1f - (1f - split) / 2f

private val ease = FastOutSlowInEasing

/** How much of the page colour lies over the side's picture on the sign-in screen. */
const val SIDE_OVERLAY = 0.85f

/** The sign-in screen's background when it was reached from a side: that side's picture full-bleed, the page colour at 85% over it. */
@Composable
internal fun SideBackdrop(side: Side) {
    Box(Modifier.fillMaxSize()) {
        Picture(side, bias = 0f, grain = false) { 1.04f }
        Box(Modifier.fillMaxSize().background(Lex.colors.background.copy(alpha = SIDE_OVERLAY)))
    }
}

/** The two pictures, decoded once off the main thread and kept, so no screen decodes them on its first frame. */
internal object VersusImages {
    private val cache = java.util.concurrent.ConcurrentHashMap<Side, ImageBitmap>()
    fun peek(side: Side): ImageBitmap? = cache[side]
    suspend fun load(context: android.content.Context, side: Side): ImageBitmap = cache[side] ?: withContext(Dispatchers.IO) {
        val id = if (side == Side.Client) R.drawable.versus_client else R.drawable.versus_counsel
        android.graphics.BitmapFactory.decodeResource(context.resources, id).asImageBitmap().also { cache[side] = it }
    }
    suspend fun warm(context: android.content.Context) { Side.entries.forEach { load(context, it) } }
}

@Composable
private fun versusPainter(side: Side): Painter {
    val context = LocalContext.current
    val img by produceState(VersusImages.peek(side), side) { value = VersusImages.load(context, side) }
    return remember(img) { img?.let { i -> BitmapPainter(i, srcSize = IntSize(i.width, (i.height * KEEP_TOP).toInt())) } ?: ColorPainter(Color.Black) }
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
internal fun Picture(side: Side, bias: Float = 0f, grain: Boolean = true, scale: () -> Float) {
    val filter = remember(side) { grade(side) }
    val painter = versusPainter(side)
    val windowX = if (side == Side.Counsel) 0.3f else 0.74f
    Box(Modifier.fillMaxSize().then(if (grain) Modifier.grain() else Modifier)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { val k = scale(); scaleX = k; scaleY = k }.drawWithContent {
                drawContent()
                drawRect(Brush.radialGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.25f), center = center, radius = hypot(size.width, size.height) / 2f))
                drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), center = Offset(size.width * windowX, size.height * 0.14f), radius = size.width * 0.9f), blendMode = BlendMode.Screen)
            },
        ) {
            Image(painter, null, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, bias), colorFilter = filter, modifier = Modifier.fillMaxSize())
            if (Build.VERSION.SDK_INT >= 31) {
                Image(painter, null, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, bias), colorFilter = filter,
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

/** The brand over the seam: the app's own mark and name, on a top scrim laid equally over both pictures so the name reads the same on each. */
@Composable
private fun BrandTop() {
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.24f).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))))
    // As the landing page's footer writes it: capitals, Bold, tracked .06em, the name at 0.64 of the mark's height, 12dp from the mark.
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        LegumMark(size = 28.dp, fillColor = Color.White)
        Spacer(Modifier.width(12.dp))
        Text("LEGUM LEX", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.1.sp, color = Color.White, maxLines = 1)
    }
}

/** The short gold rule that hangs a title off the seam's colour. */
@Composable
private fun Rule(alpha: Float = 1f) = Box(Modifier.width(24.dp).height(2.dp).background(GOLD.copy(alpha = alpha)))

/** A title in the sign-in screen's big type: Barlow Condensed (Display), SemiBold, as its weekday and date. */
@Composable
private fun Title(text: String, size: Float, color: Color, alpha: Float = 1f, modifier: Modifier = Modifier) =
    Text(text, fontFamily = Display, fontSize = size.sp, lineHeight = (size + 2f).sp, fontWeight = FontWeight.SemiBold,
        color = color.copy(alpha = color.alpha * alpha), maxLines = 1, softWrap = false, modifier = modifier)

/** The sign-in screen's eyebrow: labelSmall, capitals. */
@Composable
private fun Hint(text: String, color: Color, alpha: Float = 1f) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp), color = color.copy(alpha = color.alpha * alpha), maxLines = 1)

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
    val seamTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 24.dp + 28.dp + 12.dp
    val measurer = rememberTextMeasurer()
    val ink = OrbInk
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val flingPx = with(density) { 800.dp.toPx() }
        // 'Counsel' keeps 24dp from each edge of its half: 38sp, stepping down to 32sp if it must.
        val titleSp = remember(screenW) {
            val w = measurer.measure(AnnotatedString("Counsel"), TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = TITLE_SP.sp)).size.width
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
        val cut = sideCut(screenW, screenH, nav, density.density)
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
                widthPx = counselW, screenW = screenW, screenH = screenH, cut = cut, reduced = reduced, modifier = Modifier.align(Alignment.CenterStart)) { pick(Side.Counsel) }
            Half(Side.Client, "Client", "Swipe Right", dir = 1f, enter = enter.value, exit = exit.value, drift = drift.value, picked = picked, titleSp = titleSp,
                widthPx = screenW - counselW, screenW = screenW, screenH = screenH, cut = cut, reduced = reduced, modifier = Modifier.align(Alignment.CenterEnd)) { pick(Side.Client) }
            // The seam: a 1dp brass rule, the only accent; it starts below the brand.
            if (picked == null) Box(Modifier.offset { IntOffset(counselW.roundToInt(), 0) }.fillMaxHeight().width(1.dp).padding(top = seamTop).background(GOLD))
            BrandTop()
            // The chosen title leaves the choice panel and travels up into the side panel, shrinking to the size of its tag chip (ink on the light panel throughout).
            picked?.let { s ->
                Title(if (s == Side.Client) "Client" else "Counsel", titleSp, ink, modifier = Modifier.align(Alignment.TopStart).graphicsLayer {
                    val e = exit.value
                    val sc = lerp(1f, 11f / titleSp, e)
                    val endCx = (24 + 10).dp.toPx() + size.width * sc / 2f
                    val cx = (1f - e) * titleCentre(s, split) * screenW + e * endCx
                    val cy0 = screenH - (nav + TITLE_START_DP.dp.toPx()) - size.height / 2f
                    val cy1 = cut.leftY + 16.dp.toPx() + 12.dp.toPx()
                    translationX = cx - size.width / 2f
                    translationY = lerp(cy0, cy1, e) - size.height / 2f
                    scaleX = sc; scaleY = sc
                })
            }
        }
    }
}

private fun androidx.compose.ui.unit.Dp.toPx(density: androidx.compose.ui.unit.Density) = with(density) { toPx() }

/** The side screen's light panel: a flat fill whose top edge is the diagonal cut, rising left to right. [e] lifts it from the bottom edge; [originX] is the box's left in screen px. */
@Composable
private fun SidePanel(cut: SideCut, screenW: Float, screenH: Float, originX: Float, e: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val yl = lerp(screenH, cut.leftY, e); val yr = lerp(screenH, cut.rightY, e)
        val path = Path().apply { moveTo(-originX, yl); lineTo(screenW - originX, yr); lineTo(screenW - originX, screenH + 2f); lineTo(-originX, screenH + 2f); close() }
        drawPath(path, color)
    }
}

@Composable
private fun Half(
    side: Side, label: String, hint: String, dir: Float, enter: Float, exit: Float, drift: Float, picked: Side?, titleSp: Float,
    widthPx: Float, screenW: Float, screenH: Float, cut: SideCut, reduced: Boolean, modifier: Modifier, onPick: () -> Unit,
) {
    val chosen = picked == side
    val other = picked != null && !chosen
    val density = LocalDensity.current
    val panel = Lex.colors.background
    val panelH = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + PANEL_DP.dp
    Box(
        modifier.width(with(density) { widthPx.coerceAtLeast(0f).toDp() }).fillMaxHeight().clipToBounds().graphicsLayer {
            // Entrance: Counsel drops in from the top, Client rises from the bottom. Exit: the other half goes back the way it came.
            translationY = if (other) dir * exit * size.height else dir * (1f - enter) * size.height
        }.clickable(onClick = onPick),
    ) {
        // The picture keeps its own size and is anchored to the seam: a narrower half is pushed off the edge, never squashed; a wider one shows more.
        // In the exit the chosen picture shortens to the side screen's photo and lowers its focus to sit above the cut.
        Box(
            Modifier.align(if (side == Side.Counsel) Alignment.TopEnd else Alignment.TopStart)
                .requiredWidth(with(density) { maxOf(screenW / 2f, widthPx).toDp() })
                .height(with(density) { (if (chosen) lerp(screenH, cut.leftY, exit) else screenH).toDp() }),
        ) {
            // Settles from 1.06 to 1.0 on entrance, drifts to 1.03 once; the chosen one ends at the side screen's 1.04.
            Picture(side, bias = if (chosen) SIDE_FOCUS * exit else 0f) {
                val base = (1f + 0.06f * (1f - enter)) * (1f + 0.03f * drift)
                if (chosen) lerp(base, 1.04f, exit) else base
            }
        }
        // The AI texture of the sign-in screen, in white, centred on the seam (it rides with it); the photo fades into the panel under it.
        AiTexture(Modifier.fillMaxSize(), heightDp = with(density) { screenH.toDp().value }, hubYDp = with(density) { (screenH / 2f).toDp().value }, show = textureShow(exit),
            reduced = reduced, ink = Color.White, widthDp = with(density) { screenW.toDp().value }, lineHub = true,
            shiftPx = { (if (side == Side.Counsel) widthPx else 0f) - screenW / 2f }, gain = 1.5f, cap = 0.25f)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = panelH).height(FADE_DP.dp).background(Brush.verticalGradient(listOf(Color.Transparent, panel))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(panelH).background(panel))
        // The chosen half's panel rises into the side screen's panel with its diagonal cut.
        if (chosen) SidePanel(cut, screenW, screenH, if (side == Side.Counsel) 0f else screenW - widthPx, exit, panel, Modifier.fillMaxSize())
        // The chosen half's title is the travelling one; its rule and hint fade.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(horizontalAlignment = Alignment.Start) {
                Rule(alpha = if (chosen) (1f - exit * 3f).coerceAtLeast(0f) else 1f)
                Spacer(Modifier.height(12.dp))
                Title(label, titleSp, OrbInk, alpha = if (chosen) 0f else 1f)
                Spacer(Modifier.height(8.dp))
                Hint(hint, SecondaryText, alpha = if (chosen) (1f - exit * 3f).coerceAtLeast(0f) else 1f)
            }
        }
        if (other) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f * exit)))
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
    // The hand-off to the sign-in screen: the panel drops out, the page colour washes up over the picture (which grows to full height), the brand
    // row fades; then the sign-in opens on exactly this picture.
    val go = remember { Animatable(0f) }
    val handScope = rememberCoroutineScope()
    fun handOff(then: () -> Unit) {
        if (go.isRunning || go.value > 0f) return
        if (reduced) then() else handScope.launch { go.animateTo(1f, tween(HANDOFF_MS, easing = ease)); then() }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
        val cut = sideCut(w, h, nav, density.density)
        Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(with(density) { lerp(cut.leftY, h, go.value).toDp() })) { Picture(side, bias = SIDE_FOCUS * (1f - go.value)) { 1.04f } }
        Box(Modifier.fillMaxSize().background(panel.copy(alpha = SIDE_OVERLAY * go.value)))
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - go.value }) { BrandTop() }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = (go.value / 0.86f).coerceAtMost(1f) * size.height * 0.7f }) {
        SidePanel(cut, w, h, 0f, 1f, panel, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            Box(Modifier.height(24.dp).clip(RoundedCornerShape(6.dp)).background(Lex.colors.secondary).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(SideCopy.tag(side).uppercase(), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.rises(0).height(36.dp), contentAlignment = Alignment.CenterStart) { Text(SideCopy.heading(side), style = MaterialTheme.typography.headlineMedium, color = ink, maxLines = 1) }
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
