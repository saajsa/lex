package com.legumlex.client.feature.board

import android.app.Application
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import com.legumlex.client.feature.counsel.isVerified
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.components.WizardEase
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// -----------------------------------------------------------------------------
// The Counsel Home (REQ-090, the web's Home v3): who the counsel is (a card that folds), the four tiles, the practice
// Specialty Trait ring. Everything is read from board/home.
// -----------------------------------------------------------------------------

sealed interface HomeState {
    data object Loading : HomeState
    data class Ready(val home: CounselHome) : HomeState
    data class Error(val message: String, val offline: Boolean) : HomeState
}

class CounselHomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = BoardRepository(app)
    private val _state = MutableStateFlow<HomeState>(HomeState.Loading)
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            if (_state.value !is HomeState.Ready) _state.value = HomeState.Loading
            repo.home()
                .onSuccess { _state.value = HomeState.Ready(it); if (it.accountSent) BoardHub.setNotice(it.account) }
                .onFailure { e -> if (_state.value !is HomeState.Ready) _state.value = HomeState.Error(e.boardMessage(), e.isOffline()) }
        }
    }
}

/** True when the system's animator duration scale is 0 (the phone asks for reduced motion): nothing moves. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

private fun detailsPrefs(context: Context) = context.getSharedPreferences("counsel_home", Context.MODE_PRIVATE)

@Composable
fun CounselHomeScreen(onOpenCalendar: () -> Unit, onOpenCases: () -> Unit, onOpenCredits: () -> Unit = {}, onOpenCase: ((Int) -> Unit)? = null) {
    val vm: CounselHomeViewModel = viewModel()
    val state by vm.state.collectAsState()
    RefreshOnResumeAndRollover(vm::load)
    when (val s = state) {
        HomeState.Loading -> Box(Modifier.fillMaxSize().background(Lex.colors.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
        }
        is HomeState.Error -> Box(Modifier.fillMaxSize().background(Lex.colors.background).padding(16.dp), contentAlignment = Alignment.Center) {
            LexCard {
                LexEmpty(
                    title = if (s.offline) "You Are Offline" else "Home Could Not Be Opened", body = s.message,
                    icon = if (s.offline) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline,
                    action = { LegumSecondaryButton("Try Again", vm::load) },
                )
            }
        }
        is HomeState.Ready -> HomePage(s.home, onOpenCalendar, onOpenCases, onOpenCredits, vm::load, onOpenCase)
    }
}

@Composable
private fun HomePage(h: CounselHome, onOpenCalendar: () -> Unit, onOpenCases: () -> Unit, onOpenCredits: () -> Unit, onReload: () -> Unit, onOpenCase: ((Int) -> Unit)? = null) {
    var picked by remember { mutableStateOf<Int?>(null) }
    val steps = h.firstSteps
    LaunchedEffect(steps == null) { HomeBand.dark.value = steps == null }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { HomeBand.dark.value = false } }
    // REQ-119 A2: the panels run edge to edge; the page itself takes the dark panel's colour, so it reaches the screen's foot behind the bar.
    Column(
        Modifier.fillMaxSize().background(if (steps == null) PanelInk else Lex.colors.background).pointerInput(Unit) { detectTapGestures { picked = null } }.verticalScroll(rememberScrollState())
            .padding(bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // REQ-119 A1: two panels; the light profile panel and its notch lie over the top of the dark panel.
        Column(Modifier.fillMaxWidth()) {
            ProfileCard(h.profile, h.specialty, picked, { picked = it }, onReload, Modifier.zIndex(1f))
            if (steps == null) {
                // Under the bump, the room below it for the tap target, and the bottom corners.
                val pull = BumpDepth + BumpBelow + PanelRadius
                Column(
                    Modifier.fillMaxWidth().layout { m, c -> val px = pull.roundToPx(); val pl = m.measure(c); layout(pl.width, pl.height - px) { pl.place(0, -px) } }
                        .background(PanelInk).padding(start = 16.dp, end = 16.dp, top = pull + 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    h.week?.let { SaturationCard(it, BoardDates.api(BoardDates.today())) }
                    // The tiles in a checkerboard: dark grey with white text, yellow with black text.
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HomeTile("Diary", h.tiles.ongoing.toString(), "ongoing", diaryLine(h.tiles), Modifier.weight(1f).fillMaxHeight(), onOpenCases, gold = false)
                        HomeTile("This Month", h.tiles.hearings.toString(), if (h.tiles.hearings == 1) "hearing" else "hearings", busiestLine(h.tiles), Modifier.weight(1f).fillMaxHeight(), onOpenCalendar, gold = true)
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HomeTile("Dates Caught", h.tiles.datesCaught.toString(), if (h.tiles.datesCaught == 1) "change" else "changes", "Caught Before eCourts", Modifier.weight(1f).fillMaxHeight(), null, gold = true)
                        HomeTile("Disposed", h.tiles.disposedThisYear.toString(), "this year", oldestLine(h.tiles), Modifier.weight(1f).fillMaxHeight(), null, gold = false)
                    }
                }
            }
        }
        if (steps != null) Box(Modifier.padding(horizontal = 16.dp)) { FirstStepsBlock(steps, onRefresh = onReload, onCredits = onOpenCredits, onOpenCase = onOpenCase, homeDistrict = h.profile.homeDistrict, districts = h.profile.districts) }
    }
}

// ---- the profile card (7f) -------------------------------------------------------------------

@Composable
private fun ProfileCard(p: HomeProfile, sp: HomeSpecialty, picked: Int?, onPick: (Int?) -> Unit, onChambersSaved: () -> Unit, modifier: Modifier = Modifier) {
    val trade = sp.trade
    val context = LocalContext.current
    var editChambers by rememberSaveable { mutableStateOf(false) }
    var editDistrict by rememberSaveable { mutableStateOf(false) }
    if (editChambers || editDistrict) ChambersWizard(
        onClose = { editChambers = false; editDistrict = false }, onSaved = { editChambers = false; editDistrict = false; onChambersSaved() },
        districtOptions = p.districtOptions, homeDistrict = p.homeDistrict, startAtDistrict = editDistrict, addressNow = p.address, cityNow = p.city, zipNow = p.zip,
    )
    var open by remember { mutableStateOf(detailsPrefs(context).getBoolean("details_open", true)) }
    // REQ-119 A2: square at the header and the screen edges; the bottom is one curve with the centre bump.
    val shape = PanelShape
    // REQ-119 A1: the light panel (the card surface, ink text) in both themes; gold stays the one accent.
    val surface = Lex.colors.card
    val onInk = Lex.colors.foreground
    val soft = onInk.copy(alpha = 0.7f)
    Box(modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth()) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(surface, shape).padding(bottom = BumpDepth)) {
    // REQ-095: the ring joins the card (right edge, below the name row); a narrow card shrinks the ring and the number.
    val ring = ringSizeDp(maxWidth.value).dp
    val hasLean = sp.lean != null
    val numberSp = enrolmentSp(maxWidth.value)
    // Owner, 20 Dec 2026: more room under the last line, so the arrow's bump does not crowd it.
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 36.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(CounselGold), contentAlignment = Alignment.Center) {
                Text(p.initials.take(2).ifBlank { "AD" }, fontWeight = FontWeight.Medium, fontSize = 20.sp, color = Color(0xFF09090B))
            }
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    // REQ-116/119: the Verified mark sits inline after the name's last word and wraps with it (a word joiner keeps them together).
                    val name = p.displayName.ifBlank { p.name }
                    if (BoardHub.notice.collectAsState().value.isVerified()) {
                        val markW = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toSp() }
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString { append(name); append("\u2060"); appendInlineContent("verified", "Verified") },
                            fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp, color = onInk,
                            inlineContent = mapOf("verified" to androidx.compose.foundation.text.InlineTextContent(
                                androidx.compose.ui.text.Placeholder(markW, markW, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
                            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { com.legumlex.client.feature.counsel.VerifiedMark() } }),
                        )
                    } else Text(name, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp, color = onInk)
                    profileSubs(trade, p).forEach { Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = soft) }
                }
            }
        }
        val council = councilLine(p); val years = yearsLine(p)
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(end = if (hasLean) ring + 8.dp else 0.dp)) {
                if (p.enrolmentNo.isNotBlank() || council.isNotEmpty() || years.isNotEmpty()) {
                    // Owner, 20 Dec 2026: one tick a year at the Bar (the last one gold), rising one after another.
                    yearTicks(p.yearsAtBar).let { if (it > 0) YearTicks(it, onInk) }
                    Column(Modifier.padding(top = 14.dp)) {
                        if (p.enrolmentNo.isNotBlank()) {
                            Text("Enrolment", fontSize = 12.sp, lineHeight = 16.sp, color = onInk.copy(alpha = 0.6f))
                            Text(p.enrolmentNo, fontSize = numberSp.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), color = onInk, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        if (council.isNotEmpty()) Text(council, fontSize = 14.sp, lineHeight = 20.sp, color = onInk)
                        // Owner, 20 Dec 2026: the years as a gold badge; its number counts up, again each time the details open.
                        p.yearsAtBar?.let { YearsBadge(it, open) }
                    }
                }
            }
            if (hasLean) Column(Modifier.align(Alignment.TopEnd).padding(top = 16.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TraitRing(sp, picked, onPick, ring, onInk)
                RingSentence(ringHeading(sp.lean), onInk)
            }
        }
        enrolmentLine(p, BoardHub.notice.collectAsState().value?.state)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = soft, modifier = Modifier.padding(top = 12.dp)) }
        // Owner, 20 Dec 2026 (from the mock-up): the details grow open over 550 ms; the rule draws from the left and the lines rise in, 70 ms apart.
        val calm = rememberReducedMotion()
        androidx.compose.animation.AnimatedVisibility(
            open,
            enter = if (calm) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(tween(550, easing = FoldEase), expandFrom = Alignment.Top),
            exit = if (calm) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(tween(420, easing = FoldEase), shrinkTowards = Alignment.Top) +
                androidx.compose.animation.fadeOut(tween(200)),
        ) {
            Column(
                Modifier.padding(top = 12.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Owner, 20 Dec 2026: the details as plain lines, a quiet label over each value, no icons; Edit as a word.
                val rule = remember { Animatable(if (calm) 1f else 0f) }
                LaunchedEffect(Unit) { if (!calm) { kotlinx.coroutines.delay(50); rule.animateTo(1f, tween(500, easing = FoldEase)) } }
                androidx.compose.material3.HorizontalDivider(
                    Modifier.graphicsLayer { scaleX = rule.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) },
                    color = onInk.copy(alpha = 0.2f),
                )
                var i = 0
                RiseIn(i++, calm) { DetailLine("Chambers", p.chambers, onInk, edit = "Edit Chambers") { editChambers = true } }
                if (p.districtOptions.isNotEmpty()) RiseIn(i++, calm) { DetailLine("Where You Practise", p.homeDistrict.ifBlank { "Not chosen" }, onInk, edit = "Edit Where You Practise") { editDistrict = true } }
                RiseIn(i++, calm) { DetailLine("Email", p.email, onInk) }
                RiseIn(i++, calm) { DetailLine("Mobile", p.mobile, onInk) }
                RiseIn(i, calm) { DetailLine("Courts And Districts", courtsLine(p), onInk, last = true) }
            }
        }
    }
    }
    Spacer(Modifier.height(BumpBelow))
    }
    // The bump on the panel's bottom edge carries the arrow that folds the details; a 48 dp target over it.
    // Owner, 20 Dec 2026 (from the mock-up): the arrow turns over 550 ms with a small overshoot, dips while pressed, and a faint ring
    // spreads from it on each tap; until the first tap it nods down now and then to say it opens.
    val calm = rememberReducedMotion()
    val turn by animateFloatAsState(if (open) 180f else 0f, if (calm) snap() else tween(550, easing = TurnEase), label = "notch")
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val dip by animateFloatAsState(if (pressed && !calm) 0.82f else 1f, if (calm) snap() else androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 700f), label = "dip")
    val ring = remember { Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var used by remember { mutableStateOf(detailsPrefs(context).getBoolean("details_used", false)) }
    val nod = remember { Animatable(0f) }
    LaunchedEffect(used, calm) {
        if (used || calm) { nod.snapTo(0f); return@LaunchedEffect }
        while (true) { kotlinx.coroutines.delay(900); nod.animateTo(1f, tween(450, easing = WizardEase)); nod.animateTo(0f, tween(450, easing = WizardEase)) }
    }
    Box(
        Modifier.align(Alignment.BottomCenter).width(BumpWidth).height(48.dp)
            .clickable(interactionSource = press, indication = null) {
                open = !open
                if (!used) used = true
                detailsPrefs(context).edit().putBoolean("details_open", open).putBoolean("details_used", true).apply()
                if (!calm) scope.launch { ring.snapTo(0f); ring.animateTo(1f, tween(550, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
            }
            .semantics { contentDescription = if (open) "Hide Details" else "Show Details" },
        contentAlignment = Alignment.TopCenter,
    ) {
        val top = 48.dp - BumpBelow - BumpDepth / 2 - 4.dp
        // The ring: a small disc of ink that grows five times over and fades (18% to nothing).
        Canvas(Modifier.padding(top = top - 1.dp).size(10.dp).graphicsLayer { val k = 1f + 4f * ring.value; scaleX = k; scaleY = k; alpha = 0.18f * (1f - ring.value) }) {
            drawCircle(onInk)
        }
        // A thin chevron in the bump (down to open, up to close), centred on the bump's depth.
        Canvas(Modifier.padding(top = top).size(14.dp, 8.dp).graphicsLayer {
            rotationZ = turn; scaleX = dip; scaleY = dip; translationY = nod.value * 3.dp.toPx()
        }) {
            val sw = 1.5.dp.toPx()
            drawLine(onInk, Offset(sw, sw), Offset(size.width / 2, size.height - sw), sw, StrokeCap.Round)
            drawLine(onInk, Offset(size.width / 2, size.height - sw), Offset(size.width - sw, sw), sw, StrokeCap.Round)
        }
    }
    }
}

/** The mock-up's curves: the fold (cubic-bezier .2,.8,.2,1) and the arrow's turn with its overshoot (.34,1.56,.64,1). */
private val FoldEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val TurnEase = androidx.compose.animation.core.CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/** One detail line rising 8 dp into place as it fades in, [i] x 70 ms after a 120 ms start (at once under reduced motion). */
@Composable
private fun RiseIn(i: Int, calm: Boolean, content: @Composable () -> Unit) {
    val a = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { if (!calm) { kotlinx.coroutines.delay(120L + i * 70L); a.animateTo(1f, tween(500, easing = FoldEase)) } }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 8.dp.toPx() }) { content() }
}

private val PanelRadius = 32.dp
/** Owner, 20 Dec 2026: a larger bump for the arrow (was 84 x 14 dp), near the mock-up's 120 x 28. */
private val BumpWidth = 120.dp
private val BumpDepth = 26.dp
/** Room under the bump so the 48 dp tap target fits inside the card's bounds. */
private val BumpBelow = 17.dp

/**
 * The light panel's outline: square top, 32 dp bottom corners, and in the middle of the bottom edge a low bump that
 * leaves the edge on concave fillets and rounds over its crest (two S-shaped cubics, no straight sides). The bump
 * occupies the last [BumpDepth] of the height; the caller pads for it.
 */
private val PanelShape = object : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val r = with(density) { PanelRadius.toPx() }; val d = with(density) { BumpDepth.toPx() }; val hw = with(density) { BumpWidth.toPx() } / 2
        val w = size.width; val b = size.height - d; val cx = w / 2
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, b - r)
            arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r, b - 2 * r, w, b), 0f, 90f, false)
            lineTo(cx + hw, b)
            cubicTo(cx + hw * 0.45f, b, cx + hw * 0.55f, b + d, cx, b + d)
            cubicTo(cx - hw * 0.55f, b + d, cx - hw * 0.45f, b, cx - hw, b)
            lineTo(r, b)
            arcTo(androidx.compose.ui.geometry.Rect(0f, b - 2 * r, 2 * r, b), 90f, 90f, false)
            close()
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}
/** REQ-119 A2: whether Home's dark panel runs to the screen's foot; the counsel bar paints the gesture strip below it to match. */
object HomeBand {
    val dark = MutableStateFlow(false)
}

/** The dark panel: near-black in both themes. */
internal val PanelInk = Color(0xFF18181B)

@Composable
private fun DetailLine(name: String, text: String, ink: Color, edit: String? = null, last: Boolean = false, onEdit: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                Text(name.uppercase(), fontSize = 10.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.3.sp, color = ink.copy(alpha = 0.55f))
                Text(text.ifBlank { "Not given" }, style = MaterialTheme.typography.bodyMedium, color = ink)
            }
            if (edit != null) Text("Edit", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ink,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = Modifier.padding(start = 12.dp).clickable(onClickLabel = edit) { onEdit() }.semantics { contentDescription = edit }.padding(vertical = 6.dp))
        }
        if (!last) androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 10.dp), color = ink.copy(alpha = 0.1f))
    }
}

/** How many year ticks the card draws: one a year, at least one, at most [MAX_YEAR_TICKS]; none when the years are not known. */
internal fun yearTicks(years: Int?): Int = years?.coerceIn(1, MAX_YEAR_TICKS) ?: 0
internal const val MAX_YEAR_TICKS = 30

/** The ticks rise in, 22 ms apart (at once under reduced motion); the last one is gold. */
@Composable
private fun YearTicks(n: Int, ink: Color) {
    val still = rememberReducedMotion()
    Row(Modifier.padding(top = 16.dp).height(12.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        repeat(n) { i ->
            val a = remember { Animatable(if (still) 1f else 0f) }
            LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(i * 22L); a.animateTo(1f, tween(400, easing = WizardEase)) } }
            Box(Modifier.width(2.dp).height(12.dp).graphicsLayer { scaleY = a.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
                .clip(RoundedCornerShape(1.dp)).background(if (i == n - 1) CounselGold else ink.copy(alpha = 0.3f)))
        }
    }
}

/** "14 Years At The Bar" as a gold badge; the number counts up from 0 (700 ms) when shown and each time [open] turns on, with a small pop. */
@Composable
private fun YearsBadge(years: Int, open: Boolean) {
    val still = rememberReducedMotion()
    val n = remember { Animatable(if (still) years.toFloat() else 0f) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(open, years) {
        if (still || !open && n.value == years.toFloat()) return@LaunchedEffect
        n.snapTo(0f)
        kotlinx.coroutines.coroutineScope {
            launch { n.animateTo(years.toFloat(), tween(700, easing = androidx.compose.animation.core.CubicBezierEasing(0.33f, 1f, 0.68f, 1f))) }
            launch { pop.snapTo(0.92f); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f)) }
        }
    }
    val ink = Color(0xFF17170F)
    Row(
        Modifier.padding(top = 12.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(RoundedCornerShape(8.dp)).background(CounselGold)
            .padding(start = 9.dp, end = 12.dp, top = 5.dp, bottom = 5.dp).clearAndSetSemantics { contentDescription = yearsLine(years) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(n.value.toInt().toString(), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 28.sp, color = ink,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 34.dp))
        Text(if (years == 1) "Year\nAt The Bar" else "Years\nAt The Bar", fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = ink)
    }
}



// ---- Specialty Trait: the ring of the practice mix (REQ-091) ----------------------------------------

@Composable
private fun TraitRing(s: HomeSpecialty, picked: Int?, onPick: (Int?) -> Unit, ring: androidx.compose.ui.unit.Dp, onInk: Color) {
    val c = Lex.colors
    val still = rememberReducedMotion()
    val rows = remember(s.mix) { ringRows(s.mix) }
    val owners = remember(rows) { tickOwners(rows.map { it.share }) }
    // Each tick's colour: its row's side and rank, 'both' alternating ink and gold by the tick's place in its row.
    val dark = Lex.colors.isDark
    val colours = remember(owners, rows, dark) {
        val rank = HashMap<TraitSide, Int>()
        val rowRank = rows.map { r -> val side = traitSide(r.side); val n = rank.getOrDefault(side, 0); rank[side] = n + 1; n }
        val seen = IntArray(rows.size)
        owners.map { o -> o?.let { tickColour(traitSide(rows[it].side), rowRank[it], seen[it]++, dark) } }
    }
    // Ticks appear 18 ms apart, each fading in over 400 ms; one clock in milliseconds drives them all, and the score counts up on it.
    val total = (TickCount - 1) * 18f + 400f
    val clock = remember { Animatable(if (still) total else 0f) }
    LaunchedEffect(still) { if (!still) clock.animateTo(total, tween(total.toInt(), easing = LinearEasing)) }
    // A pick lifts its segment 3 dp and dims the rest to 30 percent, one easing over 200 ms (none under reduced motion).
    val spec = if (still) snap<Float>() else tween(200, easing = WizardEase)
    val focus by animateFloatAsState(if (picked != null) 1f else 0f, spec, label = "focus")
    var last by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(picked) { if (picked != null) last = picked }
    val shown = picked ?: last
    val winning = remember(rows, s.lean) { rows.map { isWinningRow(s.lean, it) } }
    // On the light panel off ticks are ink at 20 percent.
    val off = onInk.copy(alpha = 0.2f)
    val muted = onInk.copy(alpha = 0.6f)
    val description = ringDescription(s.lean)
    val score = scoreOf(s.lean)
    Box(
        Modifier.size(ring).clearAndSetSemantics {
            contentDescription = description
            customActions = rows.mapIndexed { i, r -> CustomAccessibilityAction("Show ${r.label}") { onPick(i); true } }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(ring), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(owners) {
                    fun hit(o: Offset) = onPick(hitTick(o.x, o.y, size.width / 2f, size.height / 2f, 62f * size.width / 200f, 98f * size.width / 200f, owners))
                    detectTapGestures(onLongPress = { hit(it) }, onTap = { hit(it) })
                },
            ) {
                val mid = Offset(size.width / 2f, size.height / 2f)
                val u = size.width / 200f; val outer = 90f * u; val lift = 3.dp.toPx() * focus
                for (i in 0 until TickCount) {
                    val a = Math.toRadians(i * 360.0 / TickCount - 90.0)
                    val dx = Math.cos(a).toFloat(); val dy = Math.sin(a).toFloat()
                    val alpha = ((clock.value - i * 18f) / 400f).coerceIn(0f, 1f)
                    if (alpha <= 0f) continue
                    val owner = owners[i]
                    val base = owner?.let { colours[i]?.let { argb -> Color(argb) } ?: muted } ?: off
                    val inner = tickInner(owner != null && winning[owner]) * u
                    val here = owner != null && owner == shown
                    val dim = if (here) 1f else 1f - 0.7f * focus
                    val k = if (here) lift else 0f
                    drawLine(
                        base.copy(alpha = alpha * dim), Offset(mid.x + (inner + k) * dx, mid.y + (inner + k) * dy), Offset(mid.x + (outer + k) * dx, mid.y + (outer + k) * dy),
                        strokeWidth = 5f * u, cap = StrokeCap.Round,
                    )
                }
            }
            // At rest the score alone; on a pick the kind's name over its percentage, one fading into the other.
            if (score != null) Row(Modifier.graphicsLayer { alpha = 1f - focus }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(countUp(score, clock.value, total).toString(), fontSize = 28.sp, lineHeight = 28.sp, fontWeight = FontWeight.Light, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), color = onInk, modifier = Modifier.alignByBaseline())
                Text("/10", fontSize = 10.sp, color = onInk.copy(alpha = 0.6f), modifier = Modifier.alignByBaseline())
            }
            shown?.let { rows.getOrNull(it) }?.let { row ->
                val (name, pct) = pickedLines(row)
                Column(Modifier.widthIn(max = ring * 0.6f).graphicsLayer { alpha = focus }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, fontSize = 11.sp, lineHeight = 13.sp, color = onInk, textAlign = TextAlign.Center, maxLines = 2)
                    Text(pct, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Light, color = onInk)
                }
            }
        }
    }
}

/** The sentence under the ring (16 sp, 500, white, right-aligned); its key word sits on a gold marker (4 dp radius, 8 dp side padding). */
@Composable
private fun RingSentence(sentence: String, onInk: Color) {
    val split = remember(sentence) { splitKeyWord(sentence) }
    val style = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, color = onInk, textAlign = TextAlign.End)
    if (split == null) { Text(sentence, style = style, modifier = Modifier.widthIn(max = 170.dp)); return }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyW = with(density) { (measurer.measure(split.key, style.copy(color = Color.Unspecified)).size.width.toDp() + 16.dp).toSp() }
    val text = androidx.compose.ui.text.buildAnnotatedString {
        append(split.before); appendInlineContent("key", split.key); append(split.after)
    }
    Text(
        text, style = style, modifier = Modifier.widthIn(max = 170.dp),
        inlineContent = mapOf("key" to androidx.compose.foundation.text.InlineTextContent(
            androidx.compose.ui.text.Placeholder(keyW, 24.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
        ) { w ->
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(CounselGold), contentAlignment = Alignment.Center) {
                Text(w, style = style.copy(color = Color(0xFF141414), lineHeight = 16.sp))
            }
        }),
    )
}

@Composable
private fun HomeTile(title: String, number: String, unit: String, line: String, modifier: Modifier, onClick: (() -> Unit)?, gold: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    // REQ-119 A1: on the dark panel, dark grey with white text or yellow with black text.
    val fill = if (gold) CounselGold else Color(0xFF2E2E32)
    val onInk = if (gold) Color(0xFF09090B) else Color(0xFFFAFAFA)
    Column(
        modifier.clip(shape).background(fill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 14.sp, lineHeight = 20.sp, color = if (gold) onInk else onInk.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
            // The corner arrow: gold on the grey tile, ink on the yellow one.
            if (onClick != null) Box(Modifier.size(28.dp).clip(CircleShape).background(if (gold) PanelInk else CounselGold), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Open $title", tint = if (gold) CounselGold else Color(0xFF09090B), modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(number, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, color = onInk)
            Text(unit, fontSize = 12.sp, lineHeight = 16.sp, color = if (gold) onInk else onInk.copy(alpha = 0.75f), modifier = Modifier.padding(bottom = 6.dp))
        }
        // one line: step the font down to 11sp until it fits, never an ellipsis
        var size by remember(line) { mutableStateOf(12f) }
        Text(line, fontSize = size.sp, lineHeight = 16.sp, color = if (gold) onInk else onInk.copy(alpha = 0.7f), maxLines = 1, softWrap = false,
            onTextLayout = { if (it.hasVisualOverflow && size > 11f) size = maxOf(11f, size - 0.5f) })
    }
}
