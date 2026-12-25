package com.legumlex.client.feature.board

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.consultations.apiError
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.delay

// Waiting on the court (owner, 20 Dec 2026, from the mock-up's eCourts fetch): while a search or a CNR lookup waits, a calm note when the court's
// site is slow and, later, a way to stop waiting; when it fails for want of a connection or an answer, a screen that says what happened and
// what to do. Refusals the server words itself (a 402, a wrong number, an expired lookup) are left as they were.

/** Seconds of waiting before the slow note shows, and before Stop Waiting is offered. */
internal const val SLOW_AFTER_S = 8
internal const val STOP_AFTER_S = 20

/** Why a court read failed, when the app can tell: no connection, one that broke on the way, no answer in time, or the server's own failure. */
enum class CourtFail { NoConnection, ConnectionBroke, NoAnswer, ServerDown, Stopped }

/**
 * True only when the request surely never left the phone: no network, the host not found, the connection refused. OkHttp may send a request
 * again by itself after a connection breaks and then report only the last failure; the earlier ones are in its suppressed list.
 */
internal fun Throwable.neverSent(): Boolean =
    (this is java.net.UnknownHostException || this is java.net.ConnectException || this is java.net.NoRouteToHostException) && suppressed.all { it.neverSent() }

/** The kind of failure, or null for a refusal the server worded (it keeps its own handling). */
internal fun courtFail(t: Throwable): CourtFail? = when {
    t is java.net.SocketTimeoutException || t is java.io.InterruptedIOException && t !is java.net.SocketException -> CourtFail.NoAnswer
    t.neverSent() -> CourtFail.NoConnection
    t.isOffline() -> CourtFail.ConnectionBroke
    (t.apiError().http ?: 0) >= 500 -> CourtFail.ServerDown
    else -> null
}

/** The failure screen's heading and sentence. The server's own words are used where it sent some (5xx). */
internal fun courtFailText(f: CourtFail, serverWords: String?): Pair<String, String> = when (f) {
    CourtFail.NoConnection -> "No Connection" to "This needs a connection to reach the court. Check your connection and try again."
    CourtFail.ConnectionBroke -> "The Connection Broke" to
        "The court may still have answered, and credits may have been taken. Trying again soon won't charge you twice for the same case. Check your credit balance."
    CourtFail.NoAnswer -> "The Court Did Not Answer In Time" to
        "No answer came back in time. If the court answers later, nothing is added until you confirm it. Check your credit balance before you try again."
    CourtFail.ServerDown -> "The Court's Site Did Not Answer" to (serverWords ?: "The court's site could not be read just now. Try again in a few minutes.")
    CourtFail.Stopped -> "You Stopped Waiting" to
        "The court may still answer, but nothing is added until you confirm it. Check your credit balance before you try again."
}

/** The small chip under a failure: only where the app knows it (no request reached the server). */
internal fun courtFailChip(f: CourtFail): String? = if (f == CourtFail.NoConnection) "Nothing Charged" else null

/**
 * Shown under a waiting panel: after [SLOW_AFTER_S] seconds "The Court's Site Is Slow Just Now"; after [STOP_AFTER_S] it changes to "Still
 * Waiting On The Court" and offers Stop Waiting. [key] restarts the count (a new try).
 */
@Composable
internal fun CourtWaitNote(key: Any, onStop: (() -> Unit)?) {
    var secs by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key) { while (true) { delay(1000); secs++ } }
    AnimatedVisibility(secs >= SLOW_AFTER_S, enter = fadeIn(tween(260)) + expandVertically(tween(260))) {
        val still = secs >= STOP_AFTER_S
        Column(Modifier.fillMaxWidth().padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Lex.colors.muted).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.HourglassTop, null, tint = Lex.colors.secondaryForeground, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (still) "Still Waiting On The Court" else "The Court's Site Is Slow Just Now", color = Lex.colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (still) "You can stop waiting and try again later. Nothing is added until you confirm it."
                        else "This is common on busy mornings. We are still waiting.",
                        color = Lex.colors.secondaryForeground, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                }
            }
            if (still && onStop != null) LegumSecondaryButton("Stop Waiting", onStop)
        }
    }
}

/** A failed court read: an icon disc that pops, the heading, what happened, a chip where it is known, and Try Again with Back. */
@Composable
internal fun CourtFailPanel(f: CourtFail, serverWords: String?, onRetry: () -> Unit, onBack: () -> Unit) {
    val (title, line) = courtFailText(f, serverWords)
    val still = rememberReducedMotion()
    val pop = remember { Animatable(if (still) 1f else 0.6f) }
    LaunchedEffect(Unit) { if (!still) pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 400f)) }
    val warn = f != CourtFail.Stopped
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }, horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(84.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape)
                .background(if (warn) Lex.colors.danger.softBg else Lex.colors.muted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when (f) { CourtFail.NoConnection, CourtFail.ConnectionBroke -> Icons.Outlined.WifiOff; CourtFail.Stopped -> Icons.Outlined.PauseCircle; else -> Icons.Outlined.PriorityHigh },
                null, tint = if (warn) Lex.colors.danger.solid else Lex.colors.secondaryForeground, modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        WizardHeading(title, "")
        Text(line, color = Lex.colors.secondaryForeground, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        courtFailChip(f)?.let {
            Text(it, color = Lex.colors.secondaryForeground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(4.dp)).background(Lex.colors.muted).padding(horizontal = 8.dp, vertical = 3.dp))
        }
        Spacer(Modifier.height(24.dp))
        LegumPrimaryButton("Try Again", onRetry, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        LegumSecondaryButton("Back", onBack, Modifier.fillMaxWidth())
    }
}
