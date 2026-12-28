package com.legumlex.client.feature.reports

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.board.rememberReducedMotion
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.theme.Lex

/** REQ-152: the report on its way to support ([ticket] null), then the tick that draws itself. Still under reduced motion. */
@Composable
internal fun ReportFlight(ticket: String?, message: String, onMyReports: () -> Unit, onDone: () -> Unit) {
    val still = rememberReducedMotion()
    Column(
        Modifier.fillMaxSize().background(Lex.colors.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val fg = Lex.colors.foreground
        if (ticket == null) {
            val t = if (still) null else rememberInfiniteTransition(label = "flight")
                .animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "flightAt")
            Box(Modifier.width(220.dp).height(96.dp)) {
                Icon(
                    Icons.Outlined.BugReport, null, tint = fg,
                    modifier = Modifier.align(Alignment.BottomStart).size(36.dp).graphicsLayer {
                        val p = t?.value ?: 0f
                        translationX = p * 184.dp.toPx()
                        translationY = -4f * p * (1f - p) * 56.dp.toPx() // an arc up and over
                        scaleX = 1f - 0.5f * p; scaleY = 1f - 0.5f * p
                    },
                )
                Icon(Icons.Outlined.SupportAgent, null, tint = fg, modifier = Modifier.align(Alignment.BottomEnd).size(44.dp))
            }
        } else {
            val drawn = remember { Animatable(if (still) 1f else 0f) }
            LaunchedEffect(Unit) { if (!still) drawn.animateTo(1f, tween(700, easing = LinearEasing)) }
            Canvas(Modifier.size(96.dp)) {
                val w = size.width
                val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                drawArc(fg, -90f, 360f * (drawn.value / 0.6f).coerceAtMost(1f), false, style = stroke)
                val tick = Path().apply { moveTo(w * 0.28f, w * 0.52f); lineTo(w * 0.44f, w * 0.68f); lineTo(w * 0.73f, w * 0.36f) }
                val part = Path()
                val m = PathMeasure().apply { setPath(tick, false) }
                m.getSegment(0f, m.length * ((drawn.value - 0.6f) / 0.4f).coerceIn(0f, 1f), part, true)
                if (drawn.value > 0.6f) drawPath(part, fg, style = stroke)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            if (ticket == null) "Sending To Support" else "Sent To Support", color = fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (ticket != null) {
            Spacer(Modifier.height(8.dp))
            if (ticket.isNotBlank()) Text("Report #$ticket", color = fg, fontSize = 16.sp)
            if (message.isNotBlank()) Text(message, color = Lex.colors.secondaryForeground, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(28.dp))
            LegumSecondaryButton("My Reports", onMyReports, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            LegumSecondaryButton("Done", onDone, modifier = Modifier.fillMaxWidth())
        }
    }
}
