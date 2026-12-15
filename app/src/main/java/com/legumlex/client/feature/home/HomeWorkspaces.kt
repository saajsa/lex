package com.legumlex.client.feature.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.StatCard
import com.legumlex.client.ui.components.StatusChip
import com.legumlex.client.ui.components.Workspace
import com.legumlex.client.ui.components.WorkspaceTile
import com.legumlex.client.ui.theme.Lex

/* ============================================================================
 *  The top of Home, as Mylex's home has it (mylex/views/client/index.php):
 *  the date and the greeting with the two ways to start something, the three
 *  workspace entrances (swiped, not stacked), and the consultations' four figures.
 * ========================================================================== */

/**
 * As the owner's reference heads a day: the weekday large, in the page
 * titles' heavy condensed capitals, and beneath it one quiet line with the
 * date and the greeting — "TUESDAY" over "20 October 2026 · Hello, Saaj".
 */
@Composable
internal fun HomeHeader(dateLabel: String, greeting: String, trailing: (@Composable () -> Unit)? = null) {
    val today = java.time.LocalDate.now(com.legumlex.client.feature.board.BoardDates.IST)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        // REQ-048: the Digital Office button on the day's row, top right.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE")).uppercase(),
                fontFamily = com.legumlex.client.ui.theme.Display, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = 0.3.sp, color = Lex.colors.foreground, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        Text("${today.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy"))} · $greeting",
            style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The entrances: Consult (the desk), Litigation (dark), Projects (violet), Registry (teal),
 * swiped through one at a time rather than stacked, with the next card's edge
 * showing so it is plain there is more, and dots under them.
 */
@Composable
internal fun WorkspaceEntrances(
    ws: Workspaces,
    onLitigation: () -> Unit,
    onProjects: () -> Unit,
    onRegistry: () -> Unit,
    onWall: (String) -> Unit = {},
) {
    // REQ-103: an inactive card with a wall opens the wall (Litigation's too, Amendment 1); "Request Sent" once the client has asked.
    fun wallOf(key: String): (() -> Unit)? = if (entranceState(key, ws.offered, ws.available, ws.walls) is EntranceState.Wall) ({ onWall(key) }) else null
    fun label(key: String) = if (ws.walls[key]?.requested == true) "Request Sent" else "Not Yet Opened"
    val tiles = listOf(
        Entrance(Workspace.Litigation, "Litigation", "Your matter, your cases with us",
            "Your matters before a court: hearings, orders and notices.", if (entranceActive("litigation", ws.offered, ws.available)) onLitigation else null, closed = label("litigation"), onWall = wallOf("litigation")),
        Entrance(Workspace.Projects, "Projects", "Your work with us",
            "Work we run for you, and its tasks.", if (entranceActive("projects", ws.offered, ws.available)) onProjects else null, closed = label("projects"), onWall = wallOf("projects")),
        Entrance(Workspace.Registry, "Registry", "Your agreements with us",
            "Your agreements and their deadlines.", if (entranceActive("registry", ws.offered, ws.available)) onRegistry else null, closed = label("registry"), onWall = wallOf("registry")),
    )  // REQ-100 A4: all three always show; one the platform has switched off, or not offered to this client, is inactive
    val pager = rememberPagerState { tiles.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pager,
            // A card and most of the next, as the owner's reference shows them.
            contentPadding = PaddingValues(start = 16.dp, end = 130.dp),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.CenterVertically,
        ) { i ->
            val t = tiles[i]
            // The card in front is full size and dark; those beside it shrink a little and go light.
            val off = kotlin.math.abs((pager.currentPage - i) + pager.currentPageOffsetFraction)
            val focus = (1f - off).coerceIn(0f, 1f)
            EntranceCard(t, focus, Modifier.graphicsLayer {
                val k = 0.9f + 0.1f * focus
                scaleX = k; scaleY = k
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
            })
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            tiles.forEachIndexed { i, t ->
                val on = pager.currentPage == i
                val w by animateDpAsState(if (on) 18.dp else 6.dp, label = "dot")
                Box(
                    Modifier.padding(horizontal = 3.dp).size(width = w, height = 6.dp).clip(RoundedCornerShape(50))
                        .background(if (on) Lex.colors.foreground else Lex.colors.input)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .semantics { contentDescription = t.title },
                )
            }
        }
    }
}

/**
 * An entrance as the owner's reference draws a card: tall and round, its mark
 * in a circle, the name, a line on what is inside, and a round arrow in. The
 * card in front ([focus] 1) is dark, the others light; a workspace not yet
 * opened for this client says so and has no arrow.
 */
@Composable
private fun EntranceCard(t: Entrance, focus: Float, modifier: Modifier = Modifier) {
    // The background picture (res/drawable-nodpi, owner's images, 2026-10-20):
    // the court for Litigation, the desk for Projects, the shelves for Registry.
    val picture = when (t.workspace) {
        Workspace.Litigation -> com.legumlex.client.R.drawable.crd_1
        Workspace.Projects   -> com.legumlex.client.R.drawable.crd_3
        Workspace.Registry   -> com.legumlex.client.R.drawable.crd_2
        Workspace.Consult    -> 0
    }
    val front = focus > 0.5f
    val bg = androidx.compose.ui.graphics.lerp(Lex.colors.muted, Lex.colors.primary, focus)
    // On a picture the words are white, over a flat dark veil (no gradient);
    // the cards beside the front one sit under a deeper veil.
    val onPicture = picture != 0
    val ink = if (onPicture) Color.White else if (front) Lex.colors.primaryForeground else Lex.colors.foreground
    val sub = ink.copy(alpha = 0.78f)
    // The circles take the card's opposite tone (white on a picture).
    val chip = when { onPicture -> Color.White; front -> Lex.colors.primaryForeground; else -> Lex.colors.primary }
    val chipInk = when { onPicture -> Color.Black; front -> Lex.colors.primary; else -> Lex.colors.primaryForeground }
    val offered = t.onEnter != null
    Box(
        modifier
            .fillMaxWidth()
            .height(248.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(bg)
            .then(if (offered) Modifier.clickable(onClick = t.onEnter!!) else if (t.onWall != null) Modifier.clickable(onClick = t.onWall) else Modifier),
    ) {
        if (onPicture) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(picture), null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.30f + 0.25f * (1f - focus))))
            // A darker tint down the left, the words inside it, clear of the
            // picture's subject. Its edge fades into the picture rather than
            // stopping on a line (owner, 2026-10-20: the one place a gradient is asked for).
            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.45f),
                (TextPanel - 0.14f) to Color.Black.copy(alpha = 0.45f),
                (TextPanel + 0.16f) to Color.Transparent,
            )))
        }
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(chip), contentAlignment = Alignment.Center) {
                Icon(entranceIcon(t.workspace), null, tint = chipInk, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(16.dp))
            // The name in the day's own type (TUESDAY on Home): heavy condensed capitals.
            // The title is one line that fits the tile: it starts at 28 sp and shrinks (to 20 sp at least) until the whole word shows.
            var titleSp by remember(t.title) { mutableStateOf(TITLE_MAX_SP) }
            Text(t.title.uppercase(), modifier = if (onPicture) Modifier.fillMaxWidth(TextPanel * 0.88f) else Modifier, fontFamily = com.legumlex.client.ui.theme.Display, fontWeight = FontWeight.Bold,
                fontSize = titleSp.sp, lineHeight = (titleSp * 30f / 28f).sp, letterSpacing = 0.3.sp, color = ink, maxLines = 1, softWrap = false,
                onTextLayout = { r ->
                    val next = fitTitleSize(titleSp, r.getLineRight(0) - r.getLineLeft(0), r.size.width.toFloat(), TITLE_MIN_SP)
                    if (next < titleSp) titleSp = next
                })
            Spacer(Modifier.height(6.dp))
            Text(t.description, fontSize = 13.sp, lineHeight = 18.sp, color = sub, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = if (onPicture) Modifier.fillMaxWidth(TextPanel * 0.88f) else Modifier)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!offered) Text(t.closed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = sub, modifier = Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                if (offered) Box(
                    Modifier.requiredSize(38.dp).clip(androidx.compose.foundation.shape.CircleShape).background(chip),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Enter " + t.title, tint = chipInk, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** How much of a picture card's width the darker text panel covers. */
private const val TextPanel = 0.64f

private fun entranceIcon(w: Workspace) = when (w) {
    Workspace.Consult    -> Icons.Outlined.Forum
    Workspace.Litigation -> Icons.Outlined.Gavel
    Workspace.Projects   -> Icons.Outlined.FolderOpen
    Workspace.Registry   -> Icons.Outlined.Description
}

private data class Entrance(
    val workspace: Workspace, val title: String, val eyebrow: String, val description: String, val onEnter: (() -> Unit)?, val cta: String = "Enter",
    /** What an inactive card says ("Not Yet Opened", or "Request Sent"), and what a tap on it opens (its wall), if it has one. */
    val closed: String = "Not Yet Opened", val onWall: (() -> Unit)? = null,
)

/** Consultations · Active · Resolved · Written Reports. */
@Composable
internal fun ConsultationFigures(ws: Workspaces, onOpenConsultations: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Consultations", "${ws.consultations}", "Every session you have raised with us",
                Modifier.weight(1f).fillMaxHeight(), onClick = onOpenConsultations)
            // The portal's figure counts every consultation not yet resolved,
            // including one waiting on the client; the Consultations screen
            // calls the same set Active.
            StatCard(
                "Active", "${ws.awaiting}", "Sessions still open with the firm",
                Modifier.weight(1f).fillMaxHeight(),
                onClick = onOpenConsultations,
            )
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Resolved", "${ws.resolved}", "Sessions closed after an answer",
                Modifier.weight(1f).fillMaxHeight(), onClick = onOpenConsultations)
            StatCard("Written Reports", "${ws.reports}", "Sessions that produced a written analysis",
                Modifier.weight(1f).fillMaxHeight(), onClick = onOpenConsultations)
        }
    }
}

const val TITLE_MAX_SP = 28f
const val TITLE_MIN_SP = 20f

/**
 * The sizing rule for a tile's title: keep the size when the whole word fits the width given to it; otherwise scale it down in
 * proportion to how much too wide it is (a hair less, so it settles), never below [min].
 */
fun fitTitleSize(current: Float, textWidth: Float, available: Float, min: Float): Float {
    if (textWidth <= 0f || available <= 0f || textWidth <= available) return current
    return maxOf(min, current * available / textWidth * 0.995f)
}

/** REQ-100 A4: a card is tappable only when the workspace is offered to this client AND on (`available` null, an older server, lets offered decide). */
fun entranceActive(key: String, offered: Collection<String>, available: Set<String>?): Boolean =
    key in offered && com.legumlex.client.feature.workspace.WorkspaceSwitches.on(key, available)

/** What a card is: tappable into its workspace, closed with a wall to open, or closed and inert (REQ-103). */
sealed interface EntranceState {
    data object Active : EntranceState
    data object Wall : EntranceState
    data object Inactive : EntranceState
}

/** Active when offered and on; otherwise a Wall when the server sent one for it (old server without walls: Inactive, as before). */
fun entranceState(key: String, offered: Collection<String>, available: Set<String>?, walls: Map<String, WorkspaceWall>): EntranceState = when {
    entranceActive(key, offered, available) -> EntranceState.Active
    key in walls -> EntranceState.Wall
    else -> EntranceState.Inactive
}
