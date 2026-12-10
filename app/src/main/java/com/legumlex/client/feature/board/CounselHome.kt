package com.legumlex.client.feature.board

import android.app.Application
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
                .onSuccess { _state.value = HomeState.Ready(it) }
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
fun CounselHomeScreen(onOpenCalendar: () -> Unit, onOpenCases: () -> Unit, onOpenCredits: () -> Unit = {}) {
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
        is HomeState.Ready -> HomePage(s.home, onOpenCalendar, onOpenCases, onOpenCredits, vm::load)
    }
}

@Composable
private fun HomePage(h: CounselHome, onOpenCalendar: () -> Unit, onOpenCases: () -> Unit, onOpenCredits: () -> Unit, onReload: () -> Unit) {
    var picked by remember { mutableStateOf<Int?>(null) }
    Column(
        Modifier.fillMaxSize().background(Lex.colors.background).pointerInput(Unit) { detectTapGestures { picked = null } }.verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val steps = h.firstSteps
        ProfileCard(h.profile, onReload)
        if (steps != null) FirstStepsBlock(steps, onRefresh = onReload, onCredits = onOpenCredits) else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeTile("Diary", h.tiles.ongoing.toString(), "ongoing", diaryLine(h.tiles), Modifier.weight(1f).fillMaxHeight(), onOpenCases)
                HomeTile("This Month", h.tiles.hearings.toString(), if (h.tiles.hearings == 1) "hearing" else "hearings", busiestLine(h.tiles), Modifier.weight(1f).fillMaxHeight(), onOpenCalendar)
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeTile("Dates Caught", h.tiles.datesCaught.toString(), if (h.tiles.datesCaught == 1) "change" else "changes", "eCourts moved them; you knew first", Modifier.weight(1f).fillMaxHeight(), null)
                HomeTile("Disposed", h.tiles.disposedThisYear.toString(), "this year", oldestLine(h.tiles), Modifier.weight(1f).fillMaxHeight(), null)
            }
            TraitCard(h.specialty, picked, { picked = it }, onOpenCases)
        }
    }
}

/** A tiny press scale (no ripple, no colour change); off under reduced motion. */
@Composable
private fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val still = rememberReducedMotion()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !still) 0.97f else 1f, tween(100), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }.clickable(source, null, onClick = onClick)
}

// ---- the profile card (7f) -------------------------------------------------------------------

@Composable
private fun ProfileCard(p: HomeProfile, onChambersSaved: () -> Unit) {
    val context = LocalContext.current
    var editChambers by rememberSaveable { mutableStateOf(false) }
    if (editChambers) ChambersWizard(onClose = { editChambers = false }, onSaved = { editChambers = false; onChambersSaved() })
    var open by remember { mutableStateOf(detailsPrefs(context).getBoolean("details_open", true)) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lex.colors.card).border(1.dp, Lex.colors.border, shape).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF1D1D1B)), contentAlignment = Alignment.Center) {
                Text(p.initials.ifBlank { "AD" }, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = CounselGold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.displayName.ifBlank { p.name }, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 22.sp, color = Lex.colors.foreground)
                barLine(p).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground) }
            }
            p.yearsAtBar?.let { y ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics { contentDescription = "$y years at the Bar" }) {
                    Text(y.toString(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 24.sp, color = Lex.colors.foreground)
                    Text("YRS", fontSize = 9.5.sp, letterSpacing = 1.sp, color = Lex.colors.mutedForeground)
                }
            }
            // A small chevron, no box: the touch area is the usual 48 dp around it (Compose widens a small target).
            Icon(
                if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = if (open) "Hide Details" else "Show Details", tint = Lex.colors.secondaryForeground,
                modifier = Modifier.size(20.dp).clickable { open = !open; detailsPrefs(context).edit().putBoolean("details_open", open).apply() },
            )
        }
        enrolmentLine(p)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, modifier = Modifier.padding(top = 10.dp)) }
        if (open) Column(
            Modifier.padding(top = 12.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            androidx.compose.material3.HorizontalDivider(color = Lex.colors.border)
            DetailRow(Icons.Outlined.Home, p.chambers, "Chambers") {
                Icon(
                    Icons.Outlined.Edit, contentDescription = "Edit Chambers", tint = Lex.colors.secondaryForeground,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp).clickable { editChambers = true },
                )
            }
            DetailRow(Icons.Outlined.Email, p.email, "Email")
            DetailRow(Icons.Outlined.Phone, p.mobile, "Mobile")
            DetailRow(Icons.Outlined.LocationOn, courtsLine(p), "Courts And Districts")
        }
    }
}

@Composable
private fun DetailRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, name: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "$name: ${text.ifBlank { "Not given" }}" }, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = Lex.colors.secondaryForeground, modifier = Modifier.size(20.dp))
        Text(text.ifBlank { "Not given" }, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground, modifier = Modifier.weight(1f, fill = trailing == null))
        trailing?.invoke()
    }
}


// ---- Specialty Trait: the ring of the practice mix (REQ-091) ----------------------------------------

@Composable
private fun TraitCard(s: HomeSpecialty, picked: Int?, onPick: (Int?) -> Unit, onOpenCases: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lex.colors.card).border(1.dp, Lex.colors.border, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Specialty Trait", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(34.dp).clip(CircleShape).border(1.dp, Lex.colors.border, CircleShape).pressable(onOpenCases),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Open Your Cases", tint = Lex.colors.foreground, modifier = Modifier.size(16.dp)) }
        }
        TraitRing(s, picked, onPick)
    }
}

@Composable
private fun TraitRing(s: HomeSpecialty, picked: Int?, onPick: (Int?) -> Unit) {
    val c = Lex.colors
    val still = rememberReducedMotion()
    val rows = remember(s.mix) { ringRows(s.mix) }
    val owners = remember(rows) { tickOwners(rows.map { it.share }) }
    // Each tick's colour: its row's side and rank, 'both' alternating ink and gold by the tick's place in its row.
    val colours = remember(owners, rows, c.isDark) {
        val rank = HashMap<TraitSide, Int>()
        val rowRank = rows.map { r -> val side = traitSide(r.side); val n = rank.getOrDefault(side, 0); rank[side] = n + 1; n }
        val seen = IntArray(rows.size)
        owners.map { o -> o?.let { tickColour(traitSide(rows[it].side), rowRank[it], seen[it]++, c.isDark) } }
    }
    // Ticks appear 18 ms apart, each fading in over 400 ms; one clock in milliseconds drives them all.
    val total = (TickCount - 1) * 18f + 400f
    val clock = remember { Animatable(if (still) total else 0f) }
    LaunchedEffect(still) { if (!still) clock.animateTo(total, tween(total.toInt(), easing = LinearEasing)) }
    val off = c.input
    val muted = c.mutedForeground
    val description = ringDescription(s.lean)
    Box(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = description
            customActions = rows.mapIndexed { i, r -> CustomAccessibilityAction("Show ${r.label}") { onPick(i); true } }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(RingBox), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(owners) {
                    detectTapGestures { o -> onPick(hitTick(o.x, o.y, size.width / 2f, size.height / 2f, 62.dp.toPx(), 98.dp.toPx(), owners)) }
                },
            ) {
                val mid = Offset(size.width / 2f, size.height / 2f)
                val inner = 70.dp.toPx(); val outer = 90.dp.toPx()
                for (i in 0 until TickCount) {
                    val a = Math.toRadians(i * 360.0 / TickCount - 90.0)
                    val dx = Math.cos(a).toFloat(); val dy = Math.sin(a).toFloat()
                    val alpha = ((clock.value - i * 18f) / 400f).coerceIn(0f, 1f)
                    if (alpha <= 0f) continue
                    val owner = owners[i]
                    val base = owner?.let { colours[i]?.let { argb -> Color(argb) } ?: muted } ?: off
                    val dim = if (picked != null && owner != picked) 0.3f else 1f
                    drawLine(
                        base.copy(alpha = alpha * dim), Offset(mid.x + inner * dx, mid.y + inner * dy), Offset(mid.x + outer * dx, mid.y + outer * dy),
                        strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
            }
            val title = centreTitle(s.lean, picked?.let { rows.getOrNull(it) })
            if (title != null) Box(Modifier.widthIn(max = HoleWidth)) {
                // Two words stack at the space; each word is far shorter than the hole.
                Text(titleLines(title).joinToString("\n"), fontWeight = FontWeight.Medium, fontSize = 16.sp, color = c.foreground, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private val RingBox = 200.dp
/** The ring's hole is 140 dp across; the centre text keeps inside it. */
private val HoleWidth = 132.dp

@Composable
private fun HomeTile(title: String, number: String, unit: String, line: String, modifier: Modifier, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).background(Lex.colors.card).border(1.dp, Lex.colors.border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground, modifier = Modifier.weight(1f))
            if (onClick != null) Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Open $title", tint = Lex.colors.secondaryForeground, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(number, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 34.sp, color = Lex.colors.foreground)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(line, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, minLines = 2)
    }
}
