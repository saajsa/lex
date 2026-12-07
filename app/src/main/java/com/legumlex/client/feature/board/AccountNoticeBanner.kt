package com.legumlex.client.feature.board

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.legumlex.client.ui.components.StepEnterMs
import com.legumlex.client.ui.components.WizardEase
import com.legumlex.client.ui.theme.Lex

/**
 * The web's notice on every counsel page while the firm has suspended paid actions (board/views/partials/account_notice.php),
 * in the server's words and not dismissible (REQ-085 A7, web parity). Compact: one line with the title and Details; a tap opens
 * the full message in place and another closes it (200 ms, the one easing; at once under reduced motion).
 */
@Composable
fun AccountNoticeBanner() {
    val n by BoardHub.notice.collectAsState()
    val shown = shownNotice(n) ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    val reduced = rememberReducedMotion()
    val ms = if (reduced) 0 else StepEnterMs
    val shape = RoundedCornerShape(8.dp)
    val hasMore = shown.message.isNotBlank()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).background(Lex.colors.muted, shape).border(1.dp, Lex.colors.border, shape)
            .then(if (hasMore) Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Hide Details" else "Show Details") { open = !open } else Modifier)
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(Lex.colors.danger.solid, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(shown.title.ifBlank { "Paid Actions Are Suspended" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = Lex.colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (hasMore) Text(if (open) "Hide" else "Details", style = MaterialTheme.typography.labelMedium, color = Lex.colors.mutedForeground,
                modifier = Modifier.padding(start = 8.dp))
        }
        AnimatedVisibility(
            visible = open && hasMore,
            enter = expandVertically(tween(ms, easing = WizardEase)) + fadeIn(tween(ms, easing = WizardEase)),
            exit = shrinkVertically(tween(ms, easing = WizardEase)) + fadeOut(tween(ms, easing = WizardEase)),
        ) {
            Text(shown.message, style = MaterialTheme.typography.bodySmall, color = Lex.colors.foreground,
                modifier = Modifier.padding(start = 18.dp, top = 6.dp))
        }
    }
}
