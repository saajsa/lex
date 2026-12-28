package com.legumlex.client.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.legumlex.client.ui.theme.Lex

/** The card's colouring by status: yellow In Progress, black Finished, the surface for the rest. */
internal enum class CardTone { Active, Finished, Plain }

internal fun cardTone(status: ProjectStatus): CardTone = when (status) {
    ProjectStatus.InProgress -> CardTone.Active
    ProjectStatus.Finished -> CardTone.Finished
    else -> CardTone.Plain
}

private val Sun = Color(0xFFFFC21A)
private val Ink = Color(0xFF111111)

/** [note] is the body's second line; red when [alarm] (the deadline has passed). */
@Composable
internal fun FolderCard(p: ProjectSummary, note: String?, alarm: Boolean, onClick: () -> Unit, avatars: @Composable () -> Unit) {
    val colors = Lex.colors
    val tone = cardTone(p.status)
    val (fill, on) = when (tone) {
        CardTone.Active -> Sun to Ink
        CardTone.Finished -> Ink to Color.White
        CardTone.Plain -> colors.card to colors.foreground
    }
    // A cancelled project's percentage means nothing: a dash, as before.
    val cancelled = p.status == ProjectStatus.Cancelled
    Folder(
        fill, colors.border.takeIf { tone == CardTone.Plain || (tone == CardTone.Finished && colors.isDark) }, onClick, "Open Project",
        tab = { Text(p.status.label, color = on, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1) },
        beside = {
            if (p.team.isNotEmpty()) {
                val names = "Team: " + p.team.joinToString { it.name }
                Box(Modifier.clearAndSetSemantics { contentDescription = names }) { avatars() }
                Spacer(Modifier.width(10.dp))
            }
            val said = if (cancelled) "No progress, cancelled" else "Progress ${p.progress} percent"
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(4.dp)).background(colors.secondary)) {
                    Box(Modifier.fillMaxWidth(if (cancelled) 0f else p.progress.coerceIn(0, 100) / 100f).fillMaxHeight()
                        .background(if (colors.isDark) Sun else colors.foreground))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (cancelled) "—" else "${p.progress}%", style = MaterialTheme.typography.labelMedium, color = colors.foreground)
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(38.dp).rotate(45f).clip(RoundedCornerShape(8.dp)).background(on))
                Icon(Icons.Outlined.Checklist, null, tint = fill, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, color = on)
                note?.let {
                    val red = if (tone == CardTone.Active) Color(0xFFB3261E) else colors.danger.solid
                    Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = if (alarm) FontWeight.SemiBold else null,
                        color = when { alarm -> red; tone == CardTone.Plain -> colors.secondaryForeground; else -> on })
                }
            }
        }
    }
}

/**
 * The folder card (REQ-155): the status in a tab that curves into the body;
 * beside the tab, on the page, the team and the progress.
 */
@Composable
private fun Folder(
    fill: Color, line: Color?, onClick: () -> Unit, openLabel: String,
    tab: @Composable () -> Unit, beside: @Composable () -> Unit, body: @Composable () -> Unit,
) {
    var tabWidth by remember { mutableIntStateOf(0) }
    val tabHeight = 40.dp
    val radius = 12.dp
    Column(
        Modifier.fillMaxWidth().drawBehind {
            val r = radius.toPx()
            val t = tabHeight.toPx()
            val tw = tabWidth.toFloat()
            val c = 26.dp.toPx()
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(tw - c, 0f)
                cubicTo(tw - c * 0.4f, 0f, tw - c * 0.6f, t, tw, t)
                lineTo(w - r, t)
                quadraticTo(w, t, w, t + r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                close()
            }
            drawPath(path, fill)
            if (line != null) drawPath(path, line, style = Stroke(1.dp.toPx()))
        },
    ) {
        Row(Modifier.height(tabHeight), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.fillMaxHeight().onSizeChanged { tabWidth = it.width }
                    .pointerInput(onClick) { detectTapGestures { onClick() } }
                    .padding(start = 16.dp, end = 34.dp),
                contentAlignment = Alignment.CenterStart,
            ) { tab() }
            Spacer(Modifier.width(8.dp))
            beside()
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = radius, bottomEnd = radius, topEnd = radius))
                .clickable(onClickLabel = openLabel, onClick = onClick).heightIn(min = 88.dp).padding(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) { body() }
    }
}
