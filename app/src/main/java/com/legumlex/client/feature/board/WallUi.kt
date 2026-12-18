package com.legumlex.client.feature.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.finance.formatMoney

// REQ-103: the walls, as the owner's reference draws a paywall: a dark full screen, one illustration from the clerk's desk at the top
// (WallArt, played once), the title and one short line, a plan card of list rows, the longer words behind an Information icon, and one
// prominent action. The chrome stays quiet; the yellow lives only in the illustration.

internal val WallBg = Color(0xFF121211)
internal val WallCard = Color(0xFF1B1A18)
internal val WallLine = Color(0xFF2B2A27)
internal val WallText = Color(0xFFF2F0EA)
internal val WallMuted = Color(0xFFA3A19A)
private val WallDanger = Color(0xFFE59C93)

/**
 * A button's words on one line (owner: no two-line buttons): labelLarge, shrunk step by step to fit (floor 13 sp), ellipsis only as the last
 * resort, so three actions fit in a row at 360 dp.
 */
@Composable
fun FitText(text: String, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold) {
    val base = MaterialTheme.typography.labelLarge
    var size by remember(text) { mutableStateOf(base.fontSize) }
    Text(
        text, modifier, style = base.copy(fontSize = size, fontWeight = weight), color = color, maxLines = 1, softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        onTextLayout = { r -> if (r.hasVisualOverflow) fitStep(size.value)?.let { size = it.sp } },
    )
}

/** The next smaller size to try, 1 sp at a time down to 13 sp; null at the floor (then the ellipsis shows). */
internal fun fitStep(current: Float): Float? = if (current > 13f) maxOf(13f, current - 1f) else null

/** One button on a wall; the first is the primary (filled), the rest are quiet outlines. All sit in one row. */
data class WallButton(val label: String, val onClick: () -> Unit)

/** A tiny press: the button sinks to 97 % while held. */
@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120, easing = WallEase), label = "press")
    return this.graphicsLayer { scaleX = k; scaleY = k }
}

@Composable
private fun WallActionButton(label: String, primary: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.pressScale(src).heightIn(min = 52.dp).clip(shape)
            .then(if (primary) Modifier.background(if (busy) WallText.copy(alpha = 0.5f) else WallText) else Modifier.border(1.dp, WallLine, shape))
            .clickable(interactionSource = src, indication = null, enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FitText(if (busy && primary) "…" else label, if (primary) Color.Black else WallText, Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

/**
 * REQ-103 Amendment 3: the one drawer every wall and paywall opens in (a pop-up on the web, a drawer on the phone), dark, with the walls'
 * look. [onDismiss] given: a bottom sheet that swipe, a tap outside and back close. [onDismiss] null (the Counsel credit wall): a drawer
 * drawn inside the page, under the app's header (so the workspace chooser and Sign Out stay reachable), that nothing closes: its scrim
 * swallows taps and back is consumed. It rises once on entry.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WallDrawer(onDismiss: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp).navigationBarsPadding(), content = content)
    }
    if (onDismiss != null) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = WallBg, contentColor = WallText, shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = WallMuted.copy(alpha = 0.5f)) },
        ) { body() }
        return
    }
    androidx.activity.compose.BackHandler {}   // back is consumed: the wall stays until credits are loaded
    val reduced = reducedMotion()
    val rise = remember { androidx.compose.animation.core.Animatable(if (reduced) 0f else 1f) }
    LaunchedEffect(Unit) { if (!reduced) rise.animateTo(0f, tween(420, easing = WallEase)) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * (1f - rise.value)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {})
        Column(
            Modifier.align(Alignment.BottomCenter).padding(top = 48.dp).fillMaxWidth()
                .graphicsLayer { translationY = size.height * rise.value }
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).background(WallBg),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(32.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(WallMuted.copy(alpha = 0.3f)))
            body()
        }
    }
}

/**
 * What a wall says, inside [WallDrawer]. [art] is its illustration ([artFill] the credits meter's level). [buttons] empty draws no button
 * ([note] then says why, e.g. Request Sent). [header] sits under the lead (the counsel's balance); [content] sits under the plan card.
 */
@Composable
fun WallBody(
    title: String, lead: String, rows: List<String>, info: String, buttons: List<WallButton>, busy: Boolean, note: String?,
    art: WallArtKind?, artBalance: Int = 0, artBelow: Int = 50,
    header: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(12.dp)
    run {
        Column(Modifier.fillMaxWidth()) {
            art?.let { WallArt(it, dark = true, height = 168.dp, balance = artBalance, below = artBelow) }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = WallText)
            if (lead.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(lead, style = MaterialTheme.typography.bodyLarge, color = WallMuted) }
            header()
            if (rows.isNotEmpty() || info.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth().clip(shape).background(WallCard).border(1.dp, WallLine, shape)) {
                    rows.forEachIndexed { i, r ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(WallLine))
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Outlined.Check, null, tint = WallMuted, modifier = Modifier.size(18.dp))
                            Text(r, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = WallText)
                        }
                    }
                    if (info.isNotBlank()) {
                        if (rows.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(WallLine))
                        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("More Information", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = WallMuted)
                            InfoTip(info, label = "More information")
                        }
                    }
                }
            }
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
            Spacer(Modifier.height(20.dp))
            note?.let { Text(it, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = WallText) }
            // Amendment 2: several actions share one row (primary first, equal widths, labels wrap to two lines); one action is full width
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                buttons.forEachIndexed { i, b -> WallActionButton(b.label, primary = i == 0, busy = busy, modifier = Modifier.weight(1f).fillMaxHeight(), onClick = b.onClick) }
            }
        }
    }
}

/** The wall stays composed while a deposit sheet is open, even after the balance clears (REQ-106 A6). */
internal fun wallShown(walled: Boolean, depositHeld: Boolean): Boolean = walled || depositHeld

/**
 * The Counsel credit wall (REQ-103): a drawer over the Counsel workspace while the balance is under the line (Amendment 3). It cannot be
 * dismissed; the header (workspace chooser, sign-out) stays above it. Buying goes through the credits checkout; once the payment settles the view is read again and the wall goes.
 */
@Composable
fun CounselWall() {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    var wallet by remember { mutableStateOf<CreditsData?>(null) }
    var tick by remember { mutableStateOf(0) }
    // REQ-112 A4: a failed read of the wallet says so and offers Try Again (the wall cannot be dismissed).
    var failed by remember { mutableStateOf<String?>(null) }
    val plan = BoardHub.view.collectAsState().value.plan   // REQ-118: a plan is bought in the app (Play), so the wall offers See Plans
    LaunchedEffect(tick) {
        repo.credits().onSuccess { c ->
            failed = null
            wallet = c
            BoardHub.applyBalance(c.balance)
            if (c.creditView !== CreditView.UNKNOWN) BoardHub.setView(c.creditView)
        }.onFailure { failed = it.boardMessage() }
    }
    // REQ-118: credits are bought on the website only, so the wall is a plain state (title only, no buy action, no mention of where).
    WallDrawer(null) { WallBody(
        title = CREDITS_SHORT_TITLE, lead = "", rows = emptyList(), info = "",
        buttons = if (failed != null && wallet == null) listOf(WallButton("Try Again") { failed = null; tick++ })
            else listOfNotNull(plan?.let { WallButton("See Plans") { BoardHub.openPlans() } }), busy = false, note = if (wallet == null) failed else null, art = null,
        header = {
            wallet?.let { d ->
                Spacer(Modifier.height(16.dp))
                WalletCard(d.balance, d.card, d.forecast, low = true)
            }
        },
    ) }
}
