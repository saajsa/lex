package com.legumlex.client.feature.consultations

import com.legumlex.client.ui.components.uniqueItems

import androidx.compose.material.icons.outlined.Schedule
import com.legumlex.client.ui.components.TimelineEntry
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.components.SegmentedToggle
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.StatusBadge
import com.legumlex.client.ui.components.StatusChip
import com.legumlex.client.ui.components.StatCard
import com.legumlex.client.ui.components.PageHeader
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.ahc.theme.LlColor
import com.legumlex.client.ahc.theme.LlDimen
import com.legumlex.client.ahc.theme.LlShape
import com.legumlex.client.ahc.theme.Inter
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// -----------------------------------------------------------------------------
// "Client Consultations List.html" (Plot Design). The hub the client lands on
// from the Cases tab — every consultation across all five kinds, grouped into
// action-ordered smart-section bands (Awaiting you · Active · Scheduled · Done)
// so the thing that needs them always sits on top. The app-wide centred-logo
// header and bottom nav are provided by MainActivity; the in-body intro scrolls
// away and the filter bar pins under the header.
// -----------------------------------------------------------------------------

// LlColor.ClaretSoft / ClaretMid are broken placeholders (white / black); use
// the design's real claret tints (--claret-s / --claret-m) locally.
private val ClaretSoftFix: Color @androidx.compose.runtime.Composable get() = LlColor.Paper1
private val ClaretMidFix: Color @androidx.compose.runtime.Composable get() = LlColor.Ink   // was the claret accent; red is kept for urgency

// Awaiting You is not among them: it is its own pill, last (AwaitingPill).
private val visibleFilters = listOf(
    ConsultationFilter.ALL,
    ConsultationFilter.ACTIVE,
    ConsultationFilter.DONE,
)

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ConsultationsScreen(
    onOpenConsultation: (String) -> Unit,
    onNewConsultation: () -> Unit,
) {
    val vm: ConsultationsViewModel = viewModel()
    val state by vm.state.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()

    // Back on the list (from a detail, a payment in the browser): refresh
    // quietly so unread marks and statuses are current.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        var first = true
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (first) first = false else vm.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // Opens on Active (owner, 2026-10-20).
    var filter by rememberSaveable { mutableStateOf(ConsultationFilter.ACTIVE) }

    Scaffold(
        containerColor = LlColor.Paper,
        // The app-wide header already consumes the status-bar inset; without this
        // the nested Scaffold re-adds it as a fixed empty band under the header.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (val s = state) {
                is SessionsUiState.Loading -> ConsultationsSkeleton()
                is SessionsUiState.Error   -> ConsultationsError(s.message, vm::retry)
                is SessionsUiState.NoAccess -> com.legumlex.client.ui.components.LexEmpty(
                    "Consultations Unavailable", CONSULTATIONS_NO_ACCESS, modifier = Modifier.fillMaxSize().padding(24.dp),
                )
                is SessionsUiState.Ready   -> PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh    = vm::refresh,
                    modifier     = Modifier.fillMaxSize(),
                ) {
                    ConsultationsReady(
                        sections   = s.sections,
                        filter     = filter,
                        onFilter   = { filter = it },
                        onOpen     = onOpenConsultation,
                        onStartNew = onNewConsultation,
                    )
                }
            }
        }
    }
}

// =============================================================================
// Section bands
// =============================================================================

private enum class RowMode { AWAIT, LIVE, NORMAL, DONE }

private data class Band(
    val name: String,
    val await: Boolean,
    val items: List<Consultation>,
)

private fun bandsFor(sections: SmartSections, filter: ConsultationFilter): List<Band> {
    val done = sections.converted + sections.closed
    val all = when (filter) {
        ConsultationFilter.ALL -> listOf(
            Band("Awaiting You", true, sections.needsAction),
            Band("Active", false, sections.active),
            Band("Scheduled", false, sections.scheduled),
            Band("Done", false, done),
        )
        // What awaits the client shows under its own pill, not here.
        ConsultationFilter.ACTIVE -> listOf(
            Band("Active", false, sections.active),
            Band("Scheduled", false, sections.scheduled),
        )
        ConsultationFilter.AWAITING_YOU -> listOf(Band("Awaiting You", true, sections.needsAction))
        ConsultationFilter.DONE, ConsultationFilter.CONVERTED -> listOf(Band("Done", false, done))
    }
    return all.filter { it.items.isNotEmpty() }
}

private fun rowMode(c: Consultation, band: Band): RowMode = when {
    c.status == ConsultationStatus.LIVE_NOW -> RowMode.LIVE
    band.await -> RowMode.AWAIT
    band.name == "Done" -> RowMode.DONE
    else -> RowMode.NORMAL
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConsultationsReady(
    sections: SmartSections,
    filter: ConsultationFilter,
    onFilter: (ConsultationFilter) -> Unit,
    onOpen: (String) -> Unit,
    onStartNew: () -> Unit,
) {
    val bands = remember(sections, filter) { bandsFor(sections, filter) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Lex.colors.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("intro") { PageIntro(sections, onStartNew) }
        // Brand-new client: no figures or filters, just a warm invitation.
        if (sections.isEmpty) {
            item("first-run") { FirstRunEmpty(onStartNew) }
            return@LazyColumn
        }
        item("filters") { FilterBar(sections = sections, selected = filter, onSelect = onFilter) }

        if (bands.isEmpty()) {
            item("empty") { FilteredEmpty(filter, onFilter) }
        } else {
            bands.forEachIndexed { bi, band ->
                item("head-${band.name}") { SectionHeader(band.name, band.items.size, band.await, first = bi == 0) }
                // A timeline: each card on its date, the gap to the next on the rail.
                val rows = band.items
                uniqueItems(rows.indices.toList(), { rows[it].id }) { i ->
                    val c = rows[i]
                    ConsultationTimelineRow(c, rowMode(c, band), next = rows.getOrNull(i + 1)) { onOpen(c.id) }
                }
            }
            if (filter == ConsultationFilter.AWAITING_YOU) {
                item("caught-up") { AllCaughtUpNote() }
            }
        }
    }
}

// =============================================================================
// Page intro (scrolls away)
// =============================================================================

/** Mylex's consultations header: the title with Ask, then the four figures. */
@Composable
private fun PageIntro(sections: SmartSections, onStartNew: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeader(eyebrow = "Your Work With Us", title = "Consultations", actions = {
            Surface(onClick = onStartNew, shape = MaterialTheme.shapes.medium, color = Lex.colors.primary) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Forum, null, tint = Lex.colors.primaryForeground, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ask", style = MaterialTheme.typography.labelLarge, color = Lex.colors.primaryForeground)
                }
            }
        })
        if (!sections.isEmpty) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Consultations", "${sections.total}", "Every session you have raised with us", Modifier.weight(1f).fillMaxHeight())
                StatCard("Awaiting You", "${sections.needsAction.size}", "Sessions waiting on something from you",
                    Modifier.weight(1f).fillMaxHeight(),
                    valueColor = if (sections.needsAction.isNotEmpty()) Lex.colors.danger.solid else Lex.colors.foreground,
                    chip = { if (sections.needsAction.isEmpty()) StatusChip("Nothing Owed", Lex.colors.success) })
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Active", "${sections.open}", "Sessions still open with the firm", Modifier.weight(1f).fillMaxHeight())
                StatCard("Resolved", "${sections.resolved}", "Sessions closed after an answer", Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

// =============================================================================
// Sticky filter bar
// =============================================================================

@Composable
private fun FilterBar(
    sections: SmartSections,
    selected: ConsultationFilter,
    onSelect: (ConsultationFilter) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        SegmentedToggle(
            options = visibleFilters.map { f -> f to title(f.label) },
            selected = selected, onSelect = onSelect,
        )
        Spacer(Modifier.width(8.dp))
        AwaitingPill(
            count = sections.needsAction.size,
            selected = selected == ConsultationFilter.AWAITING_YOU,
            onClick = { onSelect(ConsultationFilter.AWAITING_YOU) },
        )
    }
}

/**
 * Awaiting You, last and apart. With something waiting it is red, and a red
 * dot pulses in it; with nothing it is a plain pill like the others.
 */
@Composable
private fun AwaitingPill(count: Int, selected: Boolean, onClick: () -> Unit) {
    val live = count > 0
    val red = Lex.colors.danger
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(
                when {
                    live && selected -> red.solid
                    live -> red.softBg
                    selected -> Lex.colors.muted
                    else -> Lex.colors.card
                }
            )
            .border(1.dp, if (live) red.solid else Lex.colors.input, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live) {
            PulseDot(if (selected) Lex.colors.primaryForeground else red.solid)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            if (live) "Awaiting You · $count" else "Awaiting You",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected || live) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                live && selected -> Lex.colors.primaryForeground
                live -> red.softText
                selected -> Lex.colors.foreground
                else -> Lex.colors.secondaryForeground
            },
        )
    }
}

/** A dot with a ring that swells and fades from it, over and over. */
@Composable
private fun PulseDot(color: androidx.compose.ui.graphics.Color) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "pulse-p",
    )
    Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension / 2
            drawCircle(color.copy(alpha = (1f - p) * 0.55f), radius = r * (0.4f + 0.6f * p))
            drawCircle(color, radius = r * 0.36f)
        }
    }
}


// =============================================================================
// Section header
// =============================================================================

@Composable
private fun SectionHeader(name: String, count: Int, await: Boolean, first: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = if (first) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(name, color = if (await) Lex.colors.danger.solid else Lex.colors.mutedForeground)
        Spacer(Modifier.width(8.dp))
        StatusBadge("$count", if (await) Lex.colors.danger else Lex.colors.neutral)
    }
}

// =============================================================================
// Row card
// =============================================================================

private val railDay = java.time.format.DateTimeFormatter.ofPattern("d MMM")
private val railTime = java.time.format.DateTimeFormatter.ofPattern("h:mm a")

// When it sits on the rail: a video session at its time; anything else when it
// was raised, which is the order the list is in.
private fun Consultation.when_(): LocalDateTime? =
    (if (kind == ConsultationKind.DIGITAL_OFFICE) scheduledAt() else null) ?: createdAt ?: lastUpdatedAt

/**
 * A consultation on the timeline. Each card says each thing once: the rail
 * has the date; the card the status, what it is about (the client's own words
 * when the tag only names the type), the type, and the next step. No photo,
 * and no advocate name — the same on every card; the detail page has them.
 */
@Composable
private fun ConsultationTimelineRow(c: Consultation, mode: RowMode, next: Consultation?, onClick: () -> Unit) {
    val at = c.when_()
    val done = mode == RowMode.DONE
    val (statusLabel, statusColor) = when {
        c.heldBooking() -> (c.directClient!!.label.ifBlank { "Awaiting Payment" }) to Lex.colors.warning.solid
        c.directClient != null && c.directClient.label.isNotBlank() -> c.directClient.label to c.status.palette.solid
        c.awaitingPayment() -> "Awaiting Payment" to Lex.colors.warning.solid
        // An enquiry says where it is in its intake, in the server's words.
        c.intakeLabel() != null && !c.funnelNeedsYou() -> c.intakeLabel()!! to c.status.palette.solid
        c.funnelNeedsYou() && c.funnelCopy() != null -> c.funnelCopy()!!.label to Lex.colors.warning.solid
        else -> title(c.status.label) to c.status.palette.solid
    }
    val kind = when (c.kind) {
        ConsultationKind.GENERAL -> "General"
        ConsultationKind.LEGAL_ENQUIRY -> "Legal Enquiry"
        ConsultationKind.AHC -> "Agreement Check"
        ConsultationKind.LEGAL_NOTICE -> "Legal Notice"
        ConsultationKind.DOC_REQUEST -> "Documents"
        ConsultationKind.DIGITAL_OFFICE -> "Video Session"
    }
    // A tag that only names the type says nothing the subtitle does not.
    val genericTags = setOf(kind.lowercase(), "agreement health check", "legal enquiry", "general", "agreement check", "consultation")
    val tag = c.tag?.trim()?.takeIf { it.isNotBlank() && it.lowercase().trimEnd('.') !in genericTags }
    val words = c.note?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotBlank() }
        ?.let { if (it.length > 90) it.take(88).trimEnd() + "…" else it }
    val heading = tag ?: words ?: kind
    val updatedOtherDay = c.lastUpdatedAt != null && c.createdAt != null &&
        c.lastUpdatedAt.toLocalDate() != c.createdAt.toLocalDate()
    val meta = when {
        mode == RowMode.LIVE -> "Your session is in progress. Tap to join."
        // A booked Direct Consultation says so, with its due time (or Overdue).
        c.directLine() != null -> c.directLine()
        mode == RowMode.AWAIT -> c.nextActionLabel() ?: "Open to continue"
        c.kind == ConsultationKind.DIGITAL_OFFICE && c.scheduledAt() != null -> scheduledGlance(c)
        updatedOtherDay -> relativeAge(c.lastUpdatedAt)?.replaceFirstChar { it.uppercase() }
        else -> null
    }
    TimelineEntry(
        rail = at?.format(railDay) ?: "—",
        railSub = at?.format(railTime)?.lowercase(),
        isLast = next == null,
        title = heading,
        subtitle = kind.takeIf { it != heading },
        status = statusLabel to statusColor,
        meta = meta,
        metaIcon = when {
            mode == RowMode.LIVE -> Icons.Outlined.Videocam
            mode == RowMode.AWAIT && c.hasUnreadReplies -> Icons.Outlined.MarkChatUnread
            mode == RowMode.AWAIT -> Icons.Outlined.ChevronRight
            else -> Icons.Outlined.Schedule
        },
        muted = done,
        stripe = when (mode) { RowMode.AWAIT -> Lex.colors.danger.solid; RowMode.LIVE -> Lex.colors.success.solid; else -> null },
        onClick = onClick,
        // Only what the status line does not already say: a released risk
        // level, or how many requested documents are in.
        extra = {
            if (c.kind == ConsultationKind.DOC_REQUEST || (c.kind == ConsultationKind.AHC && c.riskLevel != null)) Glance(c, mode)
        },
    )
}


/** The advocate — their photo, or initials — and how long ago it moved. */
@Composable
private fun Subline(c: Consultation) {
    val adv = c.advocateName()
    val age = relativeAge(c.lastUpdatedAt ?: c.createdAt)
    if (adv == null && age == null && !c.isUrgent && !c.hasUnreadReplies) return
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (adv != null) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Lex.colors.muted), contentAlignment = Alignment.Center) {
                Text(adv.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(),
                    style = MaterialTheme.typography.labelSmall, color = Lex.colors.foreground)
                c.assignedToAvatarUrl?.let {
                    AsyncImage(model = it, contentDescription = adv, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(24.dp).clip(CircleShape))
                }
            }
            Text(adv, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, maxLines = 1)
        }
        if (adv != null && age != null) Text("·", style = MaterialTheme.typography.bodySmall, color = Lex.colors.faint)
        if (age != null) Text(age, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, maxLines = 1)
        if (c.hasUnreadReplies) StatusBadge("New Reply", Lex.colors.danger)
        else if (c.isUrgent) StatusBadge("Marked Urgent", Lex.colors.danger)
    }
}

@Composable
private fun Glance(c: Consultation, mode: RowMode) {
    when {
        mode == RowMode.LIVE -> Row(
            Modifier.padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PulseDot(LlColor.VerdantMid, 7.dp)
            Text("${advShort(c.assignedTo)} is in the room", fontFamily = Inter, fontWeight = FontWeight.Bold,
                fontSize = 11.sp, color = LlColor.Verdant)
        }

        c.kind == ConsultationKind.DOC_REQUEST && c.totalDocCount > 0 -> {
            val ready = (c.totalDocCount - c.pendingDocCount).coerceAtLeast(0)
            val frac = ready.toFloat() / c.totalDocCount.toFloat()
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.width(62.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(LlColor.Paper2)) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(LlColor.Violet))
                }
                Row {
                    Text("$ready of ${c.totalDocCount} ", fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, color = LlColor.Ink)
                    Text("ready", fontFamily = Inter, fontSize = 10.5.sp, color = LlColor.InkMuted)
                }
            }
        }

        c.kind == ConsultationKind.AHC -> {
            val lvl = c.riskLevel?.name?.lowercase()
            val (dot, label) = when {
                lvl?.contains("high") == true -> ClaretMidFix to "High risk"
                lvl?.contains("med") == true -> LlColor.AmberMid to "Medium risk"
                lvl != null -> LlColor.Verdant to "Low risk"
                c.status == ConsultationStatus.PENDING_REVIEW -> LlColor.AmberMid to "Risk pending review"
                else -> return
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(dot))
                Text(label, fontFamily = Inter, fontSize = 10.5.sp, color = LlColor.InkMuted)
            }
        }

        c.kind == ConsultationKind.DIGITAL_OFFICE && c.scheduledAt() != null -> {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Outlined.Event, null, tint = LlColor.Verdant, modifier = Modifier.size(14.dp))
                Text(scheduledGlance(c), fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, color = LlColor.Ink)
            }
        }
    }
}

@Composable
private fun NextActionLine(c: Consultation, mode: RowMode) {
    val live = mode == RowMode.LIVE
    val icon = when {
        live -> Icons.Outlined.Videocam
        c.hasUnreadReplies -> Icons.Outlined.MarkChatUnread
        c.kind == ConsultationKind.DOC_REQUEST && c.pendingDocCount > 0 -> Icons.Outlined.UploadFile
        else -> Icons.Outlined.ChevronRight
    }
    val text = if (live) "Your session is in progress. Tap to join."
        else c.nextActionLabel() ?: "Open to continue"
    val tint = if (live) LlColor.Verdant else ClaretMidFix
    Column(Modifier.padding(top = 11.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(LlColor.Paper2))
        Row(
            Modifier.padding(top = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
            Text(text, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = tint)
        }
    }
}

@Composable
private fun KindBadge(kind: ConsultationKind) {
    val (palette, icon, label) = when (kind) {
        ConsultationKind.GENERAL -> Triple(Lex.colors.neutral, Icons.Outlined.Forum, "General")
        ConsultationKind.LEGAL_ENQUIRY -> Triple(Lex.colors.neutral, Icons.Outlined.Forum, "Legal Enquiry")
        ConsultationKind.AHC -> Triple(Lex.colors.neutral, Icons.Outlined.Description, "Agreement Check")
        ConsultationKind.LEGAL_NOTICE -> Triple(Lex.colors.neutral, Icons.Outlined.Gavel, "Legal Notice")
        ConsultationKind.DOC_REQUEST -> Triple(Lex.colors.neutral, Icons.Outlined.FolderOpen, "Documents")
        ConsultationKind.DIGITAL_OFFICE -> Triple(Lex.colors.neutral, Icons.Outlined.Videocam, "Video Session")
    }
    StatusChip(label, palette, icon)
}

@Composable
private fun StatusPill(status: ConsultationStatus) = StatusBadge(title(status.label), status.palette)

@Composable
private fun PulseDot(color: Color, size: androidx.compose.ui.unit.Dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(
        initialValue = 1f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulseAlpha",
    )
    Box(Modifier.size(size).alpha(a).clip(RoundedCornerShape(50)).background(color))
}

// =============================================================================
// Empty / first-run / caught-up
// =============================================================================

@Composable
private fun AllCaughtUpNote() {
    Box(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LlColor.VerdantSoft)
                .border(LlDimen.HairlineWidth, LlColor.VerdantBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(Icons.Outlined.TaskAlt, null, tint = LlColor.Verdant, modifier = Modifier.size(20.dp))
            Text(
                buildAnnotatedNote(),
                fontFamily = Inter, fontSize = 12.sp, lineHeight = 17.sp, color = LlColor.InkMuted,
            )
        }
    }
}

@Composable
private fun buildAnnotatedNote(): String = "Once these are attended to, nothing else requires your attention."

@Composable
private fun FilteredEmpty(filter: ConsultationFilter, onFilter: (ConsultationFilter) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 46.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(LlColor.VerdantSoft)
                .border(LlDimen.HairlineWidth, LlColor.VerdantBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.CheckCircle, null, tint = LlColor.Verdant, modifier = Modifier.size(31.dp)) }
        Spacer(Modifier.height(18.dp))
        Text(
            if (filter == ConsultationFilter.AWAITING_YOU) "Nothing Needs Your Attention" else "Nothing In This View",
            fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
            letterSpacing = (-0.02).em, color = LlColor.Ink, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(9.dp))
        Text(
            when (filter) {
                ConsultationFilter.AWAITING_YOU -> "Nothing requires your attention. Your advocate is attending to every open matter, and you will be notified when your input is needed."
                ConsultationFilter.DONE, ConsultationFilter.CONVERTED -> "No completed or converted matters yet."
                else -> "No consultations match this view."
            },
            fontFamily = Inter, fontSize = 13.sp, lineHeight = 21.sp, color = LlColor.InkMuted,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp),
        )
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(LlColor.Surface)
                .border(LlDimen.HairlineWidth, LlColor.Border, RoundedCornerShape(12.dp))
                .clickable { onFilter(ConsultationFilter.ALL) }
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Visibility, null, tint = LlColor.Ink, modifier = Modifier.size(18.dp))
            Text("VIEW ALL CONSULTATIONS", fontFamily = Inter, fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp, letterSpacing = 0.05.em, color = LlColor.Ink)
        }
    }
}

@Composable
private fun FirstRunEmpty(onStartNew: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp, top = 36.dp, bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(ClaretSoftFix)
                .border(LlDimen.HairlineWidth, LlColor.ClaretBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Forum, null, tint = LlColor.Claret, modifier = Modifier.size(31.dp)) }
        Spacer(Modifier.height(18.dp))
        Text("Your chamber is ready when you are", fontFamily = Inter, fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp, letterSpacing = (-0.02).em, color = LlColor.Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(9.dp))
        Text(
            "You have not raised a consultation yet. You may ask a question, request an agreement check or book a call.",
            fontFamily = Inter, fontSize = 13.sp, lineHeight = 21.sp, color = LlColor.InkMuted,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp),
        )
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(LlColor.Ink).clickable(onClick = onStartNew)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Add, null, tint = LlColor.Paper, modifier = Modifier.size(18.dp))
            Text("START A CONSULTATION", fontFamily = Inter, fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp, letterSpacing = 0.05.em, color = LlColor.Paper)
        }
    }
}

// =============================================================================
// Skeleton + error
// =============================================================================

@Composable
private fun ConsultationsSkeleton() {
    Column(Modifier.fillMaxSize().background(LlColor.Paper)) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp)) {
            Sk(96.dp, 11.dp); Spacer(Modifier.height(11.dp))
            Sk(188.dp, 28.dp, 7.dp); Spacer(Modifier.height(11.dp))
            Sk(240.dp, 13.dp)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(74, 92, 124, 78).forEach { Sk(it.dp, 34.dp, 999.dp) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LlColor.Border))
        Spacer(Modifier.height(16.dp))
        repeat(4) { i ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp)
                    .clip(LlShape.Card).background(LlColor.Surface)
                    .border(LlDimen.HairlineWidth, LlColor.Border, LlShape.Card).padding(13.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Sk(96.dp, 18.dp); Sk(104.dp, 18.dp, 7.dp)
                }
                Spacer(Modifier.height(12.dp)); Sk(modifier = Modifier.fillMaxWidth(0.78f), height = 17.dp)
                Spacer(Modifier.height(9.dp)); Sk(modifier = Modifier.fillMaxWidth(0.54f), height = 11.dp)
                if (i == 0) { Spacer(Modifier.height(11.dp)); Sk(120.dp, 12.dp) }
            }
        }
    }
}

@Composable
private fun Sk(width: androidx.compose.ui.unit.Dp? = null, height: androidx.compose.ui.unit.Dp = 14.dp, radius: androidx.compose.ui.unit.Dp = 6.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .height(height).clip(RoundedCornerShape(radius)).background(LlColor.Paper2),
    )
}

@Composable
private fun ConsultationsError(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LlColor.Paper).padding(horizontal = 30.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(LlColor.Paper1)
                .border(LlDimen.HairlineWidth, LlColor.Border, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.CloudOff, null, tint = LlColor.InkMuted, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(18.dp))
        Text("Could Not Be Loaded", fontFamily = Inter, fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp, letterSpacing = (-0.02).em, color = LlColor.Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(9.dp))
        Text(message, fontFamily = Inter, fontSize = 13.sp, lineHeight = 21.sp, color = LlColor.InkMuted,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp))
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(LlColor.Ink).clickable(onClick = onRetry)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Refresh, null, tint = LlColor.Paper, modifier = Modifier.size(18.dp))
            Text("Try Again", fontFamily = Inter, fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp, letterSpacing = 0.05.em, color = LlColor.Paper)
        }
        com.legumlex.client.feature.reports.ReportThis()
    }
}

// =============================================================================
// Helpers
// =============================================================================

private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
private val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

private fun relativeAge(at: LocalDateTime?): String? {
    if (at == null) return null
    val d = Duration.between(at, LocalDateTime.now(com.legumlex.client.feature.board.BoardDates.IST))
    val hours = d.toHours(); val days = d.toDays()
    return when {
        hours < 1 -> "updated just now"
        hours < 24 -> "updated ${hours}h ago"
        days < 7 -> "updated ${days}d ago"
        days < 30 -> "updated ${days / 7}w ago"
        else -> "updated ${at.toLocalDate().format(dayFmt)}"
    }
}

private fun scheduledGlance(c: Consultation): String {
    val d = c.scheduledAt() ?: return ""
    val date = d.toLocalDate(); val today = LocalDate.now(com.legumlex.client.feature.board.BoardDates.IST)
    val day = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> date.format(dayFmt)
    }
    return "$day, ${d.format(timeFmt)} IST"
}

private fun advShort(name: String?): String {
    val n = name?.trim()?.takeIf { it.isNotBlank() } ?: return "Your advocate"
    return n   // as recorded, as the portal shows it
}

private fun title(s: String) = s.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } }
