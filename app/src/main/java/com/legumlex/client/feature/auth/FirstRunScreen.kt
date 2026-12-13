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
import com.legumlex.client.feature.board.rememberReducedMotion
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// REQ-103 Amendment 6: the choice screen is a versus screen: two equal halves, two pictures. Counsel left (slides down from the top), Client right
// (slides up from the bottom); a swipe or a tap chooses; the chosen half grows to full width while the other slides out.

private const val ENTER_MS = 600
private const val EXIT_MS = 380

/** Row weights while the exit runs: the chosen half grows from 1 to 2 while the other shrinks to (nearly) 0; [exit] is 0..1. Both stay above 0 (a weight must be). */
internal fun exitWeights(exit: Float): Pair<Float, Float> = (1f + exit).coerceAtLeast(0.001f) to (1f - exit).coerceAtLeast(0.001f)

/** The choice screen. A swipe left picks Counsel, a swipe right picks Client, a tap on a half picks it. */
@Composable
fun ChoiceScreen(onChoose: (Side) -> Unit) {
    val reduced = rememberReducedMotion()
    val enter = remember { Animatable(if (reduced) 1f else 0f) }
    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) { if (!reduced) enter.animateTo(1f, tween(ENTER_MS, easing = FastOutSlowInEasing)) }
    var picked by remember { mutableStateOf<Side?>(null) }
    val scope = rememberCoroutineScope()
    fun pick(s: Side) {
        if (picked != null) return
        picked = s
        scope.launch {
            if (reduced) exit.snapTo(1f) else exit.animateTo(1f, tween(EXIT_MS, easing = FastOutSlowInEasing))
            onChoose(s)
        }
    }
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    var drag by remember { mutableStateOf(0f) }
    val (chosenW, otherW) = exitWeights(exit.value)
    Row(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = { swipeSide(drag, threshold)?.let(::pick); drag = 0f },
                onDragCancel = { drag = 0f },
            ) { _, d -> drag += d }
        },
    ) {
        Half(Side.Counsel, "Counsel", "Swipe Left", dir = -1f, enter = enter.value, exit = exit.value, picked = picked,
            modifier = Modifier.weight(if (picked == Side.Client) otherW else if (picked == Side.Counsel) chosenW else 1f)) { pick(Side.Counsel) }
        // The seam: one thin line between the halves.
        if (picked == null) Box(Modifier.fillMaxHeight().width(1.dp).background(Color.White.copy(alpha = 0.5f)))
        Half(Side.Client, "Client", "Swipe Right", dir = 1f, enter = enter.value, exit = exit.value, picked = picked,
            modifier = Modifier.weight(if (picked == Side.Counsel) otherW else if (picked == Side.Client) chosenW else 1f)) { pick(Side.Client) }
    }
}

@Composable
private fun Half(side: Side, label: String, hint: String, dir: Float, enter: Float, exit: Float, picked: Side?, modifier: Modifier, onPick: () -> Unit) {
    val chosen = picked == side
    val other = picked != null && !chosen
    val pic = if (side == Side.Client) R.drawable.side_splash_client else R.drawable.side_splash_counsel
    Box(
        modifier.fillMaxHeight().clipToBounds().graphicsLayer {
            // Entrance: Counsel drops in from the top, Client rises from the bottom. Exit: the other half slides out to its own side.
            translationY = dir * (1f - enter) * size.height
            translationX = if (other) (if (side == Side.Counsel) -1f else 1f) * exit * size.width else 0f
            val k = if (chosen) 1f + 0.03f * minOf(1f, exit * 4f) else 1f
            scaleX = k; scaleY = k
        }.clickable(onClick = onPick),
    ) {
        // The picture fills the half, centred on the desk (Counsel) or the middle (Client).
        Image(painterResource(pic), null, contentScale = ContentScale.Crop, alignment = Alignment.Center, modifier = Modifier.fillMaxSize())
        // A soft dark scrim under the label; the chosen half brightens a touch (the scrim lifts).
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(180.dp).background(Color.Black.copy(alpha = if (chosen) 0.35f else 0.55f)))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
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
