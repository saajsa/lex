package com.legumlex.client.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.legumlex.client.R
import com.legumlex.client.feature.board.rememberReducedMotion
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.WizardEase
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The bounds of every element that asked to be a tour target, in window coordinates. */
class TourRegistry {
    val bounds = mutableStateMapOf<String, Rect>()
}

val LocalTourRegistry = staticCompositionLocalOf<TourRegistry?> { null }

/** Marks an element as something a tour step can point at. Costs nothing when no tour host is above it. */
fun Modifier.tourTarget(key: String): Modifier = composed {
    val reg = LocalTourRegistry.current
    if (reg == null) Modifier else {
        DisposableEffect(key, reg) { onDispose { reg.bounds.remove(key) } }
        Modifier.onGloballyPositioned { reg.bounds[key] = it.boundsInWindow() }
    }
}

/** Profile and Lead More ask for a replay here; the shell answers it for the current mode. The seen flag is not touched. */
object TourReplay {
    private val _ask = MutableStateFlow(0)
    val ask: StateFlow<Int> = _ask
    fun request() { _ask.value = _ask.value + 1 }
}

/**
 * The tour over the shell: a dim layer with a rounded cut-out round the current target, and a card above or below it.
 * Motion is the app's one easing for 200 ms, and none when the phone asks for reduced motion. The system back button skips.
 */
@Composable
fun TourHost(steps: List<TourStep>, index: Int, registry: TourRegistry, onBack: () -> Unit, onNext: () -> Unit, onSkip: () -> Unit) {
    if (steps.isEmpty()) return
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    val reduced = rememberReducedMotion()
    val ms = if (reduced) 0 else 200
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    BackHandler(onBack = onSkip)
    val raw = registry.bounds[step.key]
    val target = raw?.let { spotlightRect(it.translate(-origin.x, -origin.y), Size(size.width.toFloat(), size.height.toFloat()), with(density) { 4.dp.toPx() }) } ?: Rect.Zero
    val shown by animateRectAsState(target, tween(ms, easing = WizardEase), label = "tourRect")
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow(); size = it.size }
            .pointerInput(Unit) { detectTapGestures { } }, // the dim layer takes touches: nothing underneath is pressed by accident
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.68f))
            val r = spotlightRadius(shown, 12.dp.toPx())
            drawRoundRect(Color.Black, Offset(shown.left, shown.top), Size(shown.width.coerceAtLeast(0f), shown.height.coerceAtLeast(0f)), CornerRadius(r, r), blendMode = BlendMode.Clear)
            // A thin light ring, so a plain icon on the black bar still shows.
            drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(shown.left, shown.top), Size(shown.width.coerceAtLeast(0f), shown.height.coerceAtLeast(0f)), CornerRadius(r, r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
        // The card sits above the target when it is in the lower half of the screen, below it otherwise, so it stays on screen.
        val place = cardPlacement(target.top, target.bottom, size.height.toFloat(), with(density) { CARD_GAP_BELOW_DP.dp.toPx() }, with(density) { CARD_GAP_ABOVE_DP.dp.toPx() })
        val below = place.below
        val pad = with(density) { place.paddingPx.toDp() }
        Crossfade(step, animationSpec = tween(ms, easing = WizardEase), label = "tourCard", modifier = Modifier.fillMaxSize()) { s ->
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = if (below) Alignment.TopCenter else Alignment.BottomCenter) {
                TourCard(s, steps.indexOf(s).coerceAtLeast(0), steps.size, onBack, onNext, onSkip,
                    Modifier.padding(top = if (below) pad else 0.dp, bottom = if (below) 0.dp else pad))
            }
        }
    }
}

@Composable
private fun TourCard(step: TourStep, index: Int, count: Int, onBack: () -> Unit, onNext: () -> Unit, onSkip: () -> Unit, modifier: Modifier) {
    val last = index == count - 1
    Surface(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Lex.colors.card,
        border = BorderStroke(1.dp, Lex.colors.border), tonalElevation = 0.dp, shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Each step is announced: the words are one live region, the buttons stay separate.
            val stepOf = stringResource(R.string.tour_step_of, index + 1, count)
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stepOf, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
                Text(stringResource(step.title), style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground)
                Text(stringResource(step.body), style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                repeat(count) { i ->
                    val c by animateColorAsState(if (i == index) Lex.colors.foreground else Lex.colors.border, tween(200), label = "dot")
                    Box(Modifier.size(6.dp).clip(CircleShape).background(c))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onSkip) { Text(stringResource(R.string.tour_skip), color = Lex.colors.mutedForeground) }
                Spacer(Modifier.weight(1f))
                if (index > 0) TextButton(onBack) { Text(stringResource(R.string.tour_back), color = Lex.colors.foreground) }
                Spacer(Modifier.width(4.dp))
                LegumPrimaryButton(stringResource(if (last) R.string.tour_done else R.string.tour_next), onNext, Modifier.width(96.dp))
            }
        }
    }
}

/**
 * A quiet one-time hint: a card with its sentence and Got It. Shown once per person and key, never while a tour is open
 * or still to come; it fades in with a 4 dp rise (none under reduced motion).
 */
@Composable
fun HintCard(hint: String, account: String?, busy: Boolean, prefs: TourPrefs, modifier: Modifier = Modifier) {
    val text = hintText(hint) ?: return
    var gone by remember(hint, account) { mutableStateOf(false) }
    if (gone || !hintVisible(prefs, hint, account, busy)) return
    val reduced = rememberReducedMotion()
    val enter = remember(hint) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(hint) { if (!reduced) enter.animateTo(1f, tween(200, easing = WizardEase)) }
    val rise = with(LocalDensity.current) { 4.dp.toPx() }
    Surface(
        modifier.fillMaxWidth().graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * rise },
        shape = RoundedCornerShape(12.dp), color = Lex.colors.card, border = BorderStroke(1.dp, Lex.colors.border),
        tonalElevation = 0.dp, shadowElevation = 0.dp,
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(text), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            Spacer(Modifier.width(8.dp))
            TextButton({ prefs.put(hintSeenKey(hint, account!!)); gone = true }) { Text(stringResource(R.string.hint_got_it), color = Lex.colors.foreground) }
        }
    }
}

/** The replay row for Profile and Lead More: starts the current mode's tour again and leaves the seen flag alone. */
@Composable
fun TakeATourRow(modifier: Modifier = Modifier) {
    com.legumlex.client.ui.components.LexCard(modifier) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.tour_take), style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                Text(stringResource(R.string.tour_take_note), style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            }
            com.legumlex.client.ui.components.LegumSecondaryButton(stringResource(R.string.tour_take_short), { TourReplay.request() }, Modifier.width(96.dp))
        }
    }
}
