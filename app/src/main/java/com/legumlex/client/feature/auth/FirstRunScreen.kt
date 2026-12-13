package com.legumlex.client.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.legumlex.client.feature.board.rememberReducedMotion
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// REQ-103 Amendment 5: the choice screen (two staggered columns of picture tiles: Counsel left, Client right) and, after it, the side's splash.

private class Tile(val res: Int, val label: String)

private val COUNSEL_TILES = listOf(
    Tile(R.drawable.choice_counsel_cause_list, "Cause List"), Tile(R.drawable.choice_counsel_cases, "Cases"),
    Tile(R.drawable.choice_counsel_hearings, "Hearings"), Tile(R.drawable.choice_counsel_orders, "Orders"),
    Tile(R.drawable.choice_counsel_court_check, "Court Check"), Tile(R.drawable.choice_counsel_courts, "Courts"),
)
private val CLIENT_TILES = listOf(
    Tile(R.drawable.choice_client_matter, "Your Matter"), Tile(R.drawable.choice_client_projects, "Projects"),
    Tile(R.drawable.choice_client_agreements, "Agreements"), Tile(R.drawable.choice_client_notices, "Notices"),
    Tile(R.drawable.choice_client_digital_office, "Digital Office"), Tile(R.drawable.choice_client_documents, "Documents"),
)

private const val ENTER_MS = 700
private const val STAGGER_MS = 90

/** How far along tile [i] is [ms] into the entrance: 0 before its turn, 1 once its 700 ms have run (eased by the caller). */
internal fun tileProgress(ms: Float, i: Int): Float = ((ms - i * STAGGER_MS) / ENTER_MS).coerceIn(0f, 1f)

/** The choice screen. A swipe left picks Counsel, a swipe right picks Client, a tap on a column picks it; the picked column grows and the other fades. */
@Composable
fun ChoiceScreen(onChoose: (Side) -> Unit) {
    val reduced = rememberReducedMotion()
    val total = ENTER_MS + STAGGER_MS * (COUNSEL_TILES.size - 1)
    val clock = remember { Animatable(if (reduced) total.toFloat() else 0f) }
    LaunchedEffect(Unit) { if (!reduced) clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing)) }
    var picked by remember { mutableStateOf<Side?>(null) }
    val scope = rememberCoroutineScope()
    fun pick(s: Side) {
        if (picked != null) return
        picked = s
        scope.launch { delay(if (reduced) 0 else 260); onChoose(s) }
    }
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    var drag by remember { mutableStateOf(0f) }
    Box(
        Modifier.fillMaxSize().background(Lex.colors.background).statusBarsPadding().navigationBarsPadding()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { swipeSide(drag, threshold)?.let(::pick); drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { _, d -> drag += d }
            },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SideColumn(Side.Counsel, "Counsel", "Swipe Left", COUNSEL_TILES, clock.value, picked, topOffset = 0, Modifier.weight(1f)) { pick(Side.Counsel) }
            // The right column sits lower, so the two interlock.
            SideColumn(Side.Client, "Client", "Swipe Right", CLIENT_TILES, clock.value, picked, topOffset = 48, Modifier.weight(1f)) { pick(Side.Client) }
        }
    }
}

@Composable
private fun SideColumn(side: Side, title: String, hint: String, tiles: List<Tile>, ms: Float, picked: Side?, topOffset: Int, modifier: Modifier, onPick: () -> Unit) {
    val grow by animateFloatAsState(if (picked == side) 1.04f else 1f, tween(220), label = "grow")
    val fade by animateFloatAsState(if (picked != null && picked != side) 0.25f else 1f, tween(220), label = "fade")
    val dir = if (side == Side.Counsel) -1f else 1f   // Counsel slides down from the top, Client slides up from the bottom
    Column(
        modifier.fillMaxSize().padding(top = topOffset.dp).clip(RoundedCornerShape(0.dp)).graphicsLayer { scaleX = grow; scaleY = grow; alpha = fade }.clickable(onClick = onPick),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Lex.colors.foreground)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
        Spacer(Modifier.height(12.dp))
        // The tiles run past the foot of the screen, as in the reference; what does not fit is clipped.
        // Unbounded height (a disabled scroll gives it), so the six tiles stack at their own size and never overlap; the box clips the rest.
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp)).verticalScroll(rememberScrollState(), enabled = false), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.forEachIndexed { i, t ->
                val p = FastOutSlowInEasing.transform(tileProgress(ms, i))
                Column(Modifier.fillMaxWidth().graphicsLayer { translationY = dir * (1f - p) * 900.dp.toPx(); alpha = p }) {
                    Image(
                        painterResource(t.res), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth(0.58f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)),
                    )
                    Text(t.label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = Lex.colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * A side's splash: its picture full bleed (cropped to fill; its lower third is empty), then one-row buttons: Sign In, the side's second way in
 * (Open An Account, or Register As Counsel), and a small Change Side.
 */
@Composable
fun SideSplashScreen(side: Side, onSignIn: () -> Unit, onSecondary: () -> Unit, onChangeSide: () -> Unit) {
    val pic = if (side == Side.Client) R.drawable.side_splash_client else R.drawable.side_splash_counsel
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // A hair of zoom from the foot hides the picture's thin pale edge at the top.
        Image(painterResource(pic), null, contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.015f; scaleY = 1.015f; transformOrigin = TransformOrigin(0.5f, 1f) })
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            OneLineButton("Sign In", primary = true, onClick = onSignIn)
            OneLineButton(if (side == Side.Client) "Open An Account" else "Register As Counsel", primary = false, onClick = onSecondary)
            OneLineButton("Change Side", primary = null, onClick = onChangeSide)
        }
    }
}

/** A one-row button: 15 sp, stepping to 13 sp to fit, then an ellipsis. [primary] true is white, false is outlined, null is plain text. */
@Composable
private fun OneLineButton(text: String, primary: Boolean?, onClick: () -> Unit) {
    var size by remember(text) { mutableStateOf(15) }
    val shape = RoundedCornerShape(8.dp)
    val base = Modifier.fillMaxWidth().heightIn(min = if (primary == null) 40.dp else 52.dp).clip(shape)
    val look = when (primary) {
        true -> base.background(Color.White)
        false -> base.background(Color.Black.copy(alpha = 0.35f)).border(1.dp, Color.White.copy(alpha = 0.7f), shape)
        null -> base
    }
    Box(look.clickable(onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = (if (primary == null) 13 else size).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold, color = if (primary == true) Color.Black else Color.White,
            onTextLayout = { r -> if (r.hasVisualOverflow && size > 13) size = 13 })
    }
}
