package com.legumlex.client.feature.hearings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.theme.LocalSpacing
import com.legumlex.client.ui.theme.PrimaryText
import com.legumlex.client.ui.theme.SecondaryText
import com.legumlex.client.ui.theme.StatusDanger

/*
 * A hearing has no screen of its own (owner, REQ-067 amendment, 5 Dec 2026):
 * it is a row of its case's Hearings tab, opened in place, as on the web's
 * Hearing Timeline. A link to a hearing (a push, legumlex://hearing/{id}) is
 * read for its case and handed on to that case, opened at the hearing.
 */

/** Reads the hearing for its case, then [onResolved] (case id, hearing id); its error, with Try Again, if it cannot. */
@Composable
fun HearingLinkScreen(hearingId: String, onBack: () -> Unit, onResolved: (caseId: String, hearingId: String) -> Unit) {
    val app = LocalContext.current.applicationContext as android.app.Application
    val vm: HearingDetailViewModel = viewModel(
        key = "hearing-$hearingId",
        factory = viewModelFactory { initializer { HearingDetailViewModel(app = app, hearingId = hearingId) } },
    )
    val state by vm.state.collectAsState()
    val ready = state as? HearingDetailUiState.Ready
    LaunchedEffect(ready) { ready?.hearing?.let { h -> if (h.caseId.isNotBlank()) onResolved(h.caseId, h.id.ifBlank { hearingId }) } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val s = state) {
            is HearingDetailUiState.Error -> LinkError(s.message, onBack, vm::load)
            is HearingDetailUiState.Ready -> if (s.hearing.caseId.isBlank()) LinkError("This hearing is no longer available.", onBack, vm::load)
                else CircularProgressIndicator(color = PrimaryText)
            else -> CircularProgressIndicator(color = PrimaryText)
        }
    }
}

@Composable
private fun LinkError(message: String, onBack: () -> Unit, onRetry: () -> Unit) {
    val spacing = LocalSpacing.current
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = spacing.s5),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(StatusDanger.softBg), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StatusDanger.solid, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(spacing.s4))
        Text("Hearing Unavailable", style = MaterialTheme.typography.headlineSmall, color = PrimaryText, textAlign = TextAlign.Center)
        Spacer(Modifier.height(spacing.s2))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = SecondaryText, textAlign = TextAlign.Center)
        Spacer(Modifier.height(spacing.s5))
        // Another client's hearing, or one that is gone, is the server's answer: Back; Try Again for a dropped connection.
        com.legumlex.client.ui.components.LegumPrimaryButton(text = "Back", onClick = onBack, modifier = Modifier.widthIn(max = 280.dp))
        Spacer(Modifier.height(spacing.s2))
        LegumSecondaryButton(text = "Try Again", leadingIcon = Icons.Outlined.Refresh, onClick = onRetry, modifier = Modifier.widthIn(max = 280.dp))
        com.legumlex.client.feature.reports.ReportThis()
    }
}

private val IST: java.time.ZoneId = java.time.ZoneId.of("Asia/Kolkata")

/** The phone's calendar, with the hearing filled in (court time is Indian time, whatever zone the phone is in). */
internal fun addToCalendar(context: android.content.Context, h: Hearing) {
    val date = h.date ?: return
    val zone = IST
    val start = date.atTime(h.time ?: java.time.LocalTime.of(10, 0))
    val intent = android.content.Intent(android.content.Intent.ACTION_INSERT).apply {
        data = android.provider.CalendarContract.Events.CONTENT_URI
        putExtra(android.provider.CalendarContract.Events.TITLE, "Hearing · ${h.caseTitle}")
        putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, listOfNotNull(h.courtName, h.courtNumber?.let { "Court $it" }).joinToString(", "))
        putExtra(android.provider.CalendarContract.Events.DESCRIPTION, h.purpose ?: "Hearing in ${h.caseNumber.ifBlank { h.caseTitle }}")
        putExtra(android.provider.CalendarContract.Events.EVENT_TIMEZONE, zone.id)
        if (h.time == null) {
            // All-day events are UTC midnight-to-midnight by the calendar provider's rule.
            val utc = java.time.ZoneOffset.UTC
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, date.atStartOfDay(utc).toInstant().toEpochMilli())
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, date.plusDays(1).atStartOfDay(utc).toInstant().toEpochMilli())
        } else {
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.atZone(zone).toInstant().toEpochMilli())
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, start.plusHours(1).atZone(zone).toInstant().toEpochMilli())
        }
        putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, h.time == null)
    }
    try { context.startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No calendar app is installed.", android.widget.Toast.LENGTH_SHORT).show()
    }
}
