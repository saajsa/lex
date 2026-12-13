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
import androidx.compose.ui.text.TextStyle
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
private const val RISE_MS = 240
private const val RISE_STAGGER_MS = 60
private const val KEEP_TOP = 0.87f      // the pictures carry a sparkle mark at the lower right (below 88%): only the top 87% is ever drawn, filled to the edges
private val BRASS = Color(0xFFC8A04A)   // the seam: the only accent on these screens (the client app has no yellow of its own)
private val OFF_WHITE = Color(0xFFF4F4F2)
private const val BUTTONS_DP = 172      // Sign In 52 + 12 + second 52 + 16 + Change Side 40
private const val TITLE_START_DP = 48   // the choice title's foot above the bottom inset
private const val TITLE_END_DP = 24 + BUTTONS_DP + 24 // the side heading's foot: page margin, the buttons, 24 clear

/** Row weights while the exit runs: the chosen half grows from 1 to 2 while the other shrinks to (nearly) 0; [exit] is 0..1. Both stay above 0 (a weight must be). */
internal fun exitWeights(exit: Float): Pair<Float, Float> = (1f + exit).coerceAtLeast(0.001f) to (1f - exit).coerceAtLeast(0.001f)

/** Where the travelling title's centre sits, as a fraction of the screen width: the middle of the chosen half, ending at the screen's middle. */
internal fun titleCentre(side: Side, exit: Float): Float = if (side == Side.Counsel) (1f + exit) / 4f else 1f - (1f + exit) / 4f

private val ease = FastOutSlowInEasing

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

/** One picture, graded, filled to every edge. [scale] is the entrance settle and the exit zoom. */
@Composable
private fun Picture(side: Side, scale: () -> Float) {
    val filter = remember(side) { grade(side) }
    Image(versusPainter(side), null, contentScale = ContentScale.Crop, alignment = Alignment.Center, colorFilter = filter,
        modifier = Modifier.fillMaxSize().graphicsLayer { val k = scale(); scaleX = k; scaleY = k }
            // A soft neutral vignette: clear in the middle, 25% black at the corners.
            .drawWithContent {
                drawContent()
                drawRect(Brush.radialGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.25f), center = center, radius = hypot(size.width, size.height) / 2f))
            })
}

/** A smooth fade from clear to 72% black over the bottom 42%, for the type; no band edge. */
@Composable
private fun BottomScrim(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().fillMaxHeight(0.42f).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))))

/** The brand over the seam: the app's own mark and name, on a soft top scrim so the status bar and the name read on any picture. */
@Composable
private fun BrandTop() {
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.22f).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        LegumMark(size = 24.dp, fillColor = Color.White)
        Spacer(Modifier.width(8.dp))
        Text("Legum Lex", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun Title(text: String, size: Int, alpha: Float = 1f, modifier: Modifier = Modifier) =
    Text(text, fontSize = size.sp, lineHeight = (size + 4).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp, color = Color.White.copy(alpha = alpha), maxLines = 1, modifier = modifier)

@Composable
private fun Hint(text: String, alpha: Float = 1f) =
    Text(text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.7f * alpha), maxLines = 1)

/** The choice screen. A swipe left picks Counsel, a swipe right picks Client, a tap on a half picks it. */
@Composable
fun ChoiceScreen(onChoose: (Side) -> Unit) {
    val reduced = rememberReducedMotion()
    val enter = remember { Animatable(if (reduced) 1f else 0f) }
    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) { if (!reduced) enter.animateTo(1f, tween(ENTER_MS, easing = ease)) }
    var picked by remember { mutableStateOf<Side?>(null) }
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
    val threshold = with(density) { 64.dp.toPx() }
    val nav = WindowInsets.navigationBars.getBottom(density).toFloat()
    val seamTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 24.dp + 24.dp + 12.dp
    var drag by remember { mutableStateOf(0f) }
    val (chosenW, otherW) = exitWeights(exit.value)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = { swipeSide(drag, threshold)?.let(::pick); drag = 0f },
                onDragCancel = { drag = 0f },
            ) { _, d -> drag += d }
        },
    ) {
        val screenW = with(density) { maxWidth.toPx() }
        Row(Modifier.fillMaxSize()) {
            Half(Side.Counsel, "Counsel", "Swipe Left", dir = -1f, enter = enter.value, exit = exit.value, picked = picked,
                modifier = Modifier.weight(if (picked == Side.Client) otherW else if (picked == Side.Counsel) chosenW else 1f)) { pick(Side.Counsel) }
            // The seam: a 1dp brass rule, the only accent; it starts below the brand.
            if (picked == null) Box(Modifier.fillMaxHeight().width(1.dp).padding(top = seamTop).background(BRASS))
            Half(Side.Client, "Client", "Swipe Right", dir = 1f, enter = enter.value, exit = exit.value, picked = picked,
                modifier = Modifier.weight(if (picked == Side.Counsel) otherW else if (picked == Side.Client) chosenW else 1f)) { pick(Side.Client) }
        }
        BrandTop()
        // The chosen title leaves its half and travels up to where the side screen holds its heading, shrinking 44 to 40 and moving to the left margin.
        picked?.let { s ->
            Title(if (s == Side.Client) "Client" else "Counsel", 44, modifier = Modifier.align(Alignment.BottomStart).graphicsLayer {
                val e = exit.value
                val sc = lerp(1f, 40f / 44f, e)
                val endCx = 24.dp.toPx() + size.width * sc / 2f
                val cx = (1f - e) * titleCentre(s, e) * screenW + e * endCx
                translationX = cx - size.width / 2f
                translationY = -lerp(nav + TITLE_START_DP.dp.toPx(), nav + TITLE_END_DP.dp.toPx(), e) + (1f - sc) * size.height / 2f
                scaleX = sc; scaleY = sc
            })
        }
    }
}

@Composable
private fun Half(side: Side, label: String, hint: String, dir: Float, enter: Float, exit: Float, picked: Side?, modifier: Modifier, onPick: () -> Unit) {
    val chosen = picked == side
    val other = picked != null && !chosen
    Box(
        modifier.fillMaxHeight().clipToBounds().graphicsLayer {
            // Entrance: Counsel drops in from the top, Client rises from the bottom. Exit: the other half goes back the way it came.
            translationY = if (other) dir * exit * size.height else dir * (1f - enter) * size.height
        }.clickable(onClick = onPick),
    ) {
        // The picture settles from 1.06 to 1.0 once during its slide; the chosen one then zooms to 1.04.
        Picture(side) { (1f + 0.06f * (1f - enter)) * (if (chosen) 1f + 0.04f * exit else 1f) }
        // The chosen half brightens a touch (its scrim lifts); the other dims to 40% as it leaves.
        BottomScrim(Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = if (chosen) 1f - 0.25f * exit else 1f })
        if (other) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f * exit)))
        // The chosen half's title is the travelling one; only its hint stays and fades.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Title(label, 44, alpha = if (chosen) 0f else 1f)
            Spacer(Modifier.height(8.dp))
            Hint(hint, alpha = if (chosen) (1f - exit * 3f).coerceAtLeast(0f) else 1f)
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
        Title(if (side == Side.Client) "Client" else "Counsel", 40, modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = nav + TITLE_END_DP.dp))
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
