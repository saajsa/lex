package com.legumlex.client.feature.board

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.theme.Lex
import java.time.LocalDate

/** The connected cases the case page shows: none for a held case or one whose names are hidden, and never the case itself. */
internal fun connectedShown(hc: HighCourtCase?, caseId: Int): List<HcLink> =
    if (hc == null || hc.held || hc.namesHidden) emptyList() else hc.connected.filter { it.caseId != caseId }

internal fun linkTitle(l: HcLink): String = listOfNotNull(l.number?.toString(), l.year?.toString()).joinToString(" of ").takeIf { l.number != null } ?: l.cnr

internal fun linkLine(l: HcLink, today: LocalDate): String = listOfNotNull(
    "In Your Diary".takeIf { l.caseId != null },
    BoardDates.show(l.lastOn, today).takeIf { it.isNotBlank() }?.let { "Last order $it" },
).joinToString(" · ")

/** The drawer: Cases (open the counsel's own, or add one, its cost said first) and Applications (no action). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectedSheet(links: List<HcLink>, today: LocalDate, onClose: () -> Unit, onOpen: (Int) -> Unit, onAdd: (HcLink) -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lex.colors.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Connected Cases", style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground)
            val (apps, cases) = links.partition { it.application }
            listOf("Cases" to cases, "Applications" to apps).filter { it.second.isNotEmpty() }.forEach { (name, group) ->
                Eyebrow(name, Modifier.padding(top = 4.dp))
                group.forEach { LinkCard(it, today, onOpen, onAdd) }
            }
        }
    }
}

@Composable
private fun LinkCard(l: HcLink, today: LocalDate, onOpen: (Int) -> Unit, onAdd: (HcLink) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lex.colors.card).heightIn(min = 56.dp).padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = 40.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).background(Lex.colors.muted).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center) {
            Text(l.type, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lex.colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(linkTitle(l), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
            linkLine(l, today).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground) }
        }
        val id = l.caseId
        val addable = l.number != null && l.year != null
        if (!l.application && (id != null || addable)) Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { if (id != null) onOpen(id) else onAdd(l) }
                .semantics { contentDescription = if (id != null) "Open Case ${linkTitle(l)}" else "Add ${l.type} ${linkTitle(l)} To Your Diary" },
            contentAlignment = Alignment.Center,
        ) { Icon(if (id != null) Icons.AutoMirrored.Filled.ArrowForward else Icons.Outlined.Add, null, tint = Lex.colors.foreground, modifier = Modifier.size(20.dp)) }
    }
}
