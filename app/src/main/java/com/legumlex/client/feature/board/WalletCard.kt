package com.legumlex.client.feature.board

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.feature.auth.OffWhite
import com.legumlex.client.feature.finance.formatMoney
import com.legumlex.client.ui.brand.LegumMark
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.grain

// REQ-106: the credits card (web wallet_card.php and wallet_quick.php). Flat dark card with the app's grain; DeskYellow is its only accent.
private val CardInk = Color(0xFF141415)
private val CardMuted = Color(0xFFA8A9AD)

/** "About 1,240 Credits By 31 Dec": the forecast as the web words it. */
internal fun forecastLine(f: Forecast): String {
    val on = BoardDates.parse(f.monthEnd)?.let { "${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)}" } ?: f.monthEnd
    return "About ${creditsText(f.expected)} Credits By $on"
}

/** A chip's price line: whole rupees when there are no paise ("₹59"). */
internal fun quickPrice(q: QuickLoad): String = formatMoney(q.price, "₹").removeSuffix(".00")

/** A chip's second line: "+50 Matched" while the first load is matched, else none. */
internal fun quickMatched(q: QuickLoad): String? = if (q.matched > 0) matchedLine(q.matched) else null

/** One caption line that shrinks (down to 8 sp) rather than wrap or clip, so four chips fit at 360 dp. */
@Composable
private fun ChipLine(text: String, color: Color, weight: FontWeight = FontWeight.Normal) {
    var size by remember(text) { mutableStateOf(11f) }
    Text(
        text, style = MaterialTheme.typography.labelSmall.copy(fontSize = size.sp, fontWeight = weight), color = color, maxLines = 1, softWrap = false,
        onTextLayout = { r -> if (r.hasVisualOverflow && size > 8f) size -= 1f },
    )
}

/** A spend as the list shows it: the credits with a minus sign. */
internal fun spendText(credits: Int) = "-${creditsText(credits)}"

@Composable
fun WalletCard(balance: Int, card: WalletCard?, low: Boolean, modifier: Modifier = Modifier) {
    val shown by animateIntAsState(balance, tween(600, easing = WallEase), label = "balance")
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.fillMaxWidth().heightIn(min = 196.dp).clip(shape).background(CardInk).border(1.dp, Color.White.copy(alpha = 0.08f), shape).grain().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegumMark(size = 24.dp, fillColor = DeskYellow)
            Spacer(Modifier.width(10.dp))
            Text("LEGUM LEX", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.1.sp, color = OffWhite, maxLines = 1)
        }
        Column {
            Text("Credit Balance", style = MaterialTheme.typography.labelMedium, color = CardMuted)
            Text(creditsText(shown), fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 44.sp, lineHeight = 48.sp, color = if (low) DeskYellow else OffWhite, maxLines = 1)
        }
        if (card != null) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (card.enrolment.isNotBlank()) Text(card.enrolment, style = MaterialTheme.typography.bodyMedium, letterSpacing = 1.4.sp, color = OffWhite, maxLines = 1)
            if (card.name.isNotBlank()) Text(card.name.uppercase(), style = MaterialTheme.typography.bodySmall, letterSpacing = 0.6.sp, color = CardMuted, maxLines = 1)
        }
    }
}

/** The forecast line, and "Load N More" (pre-fills Custom Amount) when the balance falls short. */
@Composable
fun ForecastLine(f: Forecast, look: CustomLoadLook, enabled: Boolean, onLoad: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(forecastLine(f), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = look.text)
        if (f.shortBy > 0) {
            val shape = RoundedCornerShape(8.dp)
            Box1(Modifier.heightIn(min = 40.dp).clip(shape).border(1.dp, look.line, shape).clickable(enabled = enabled) { onLoad(f.shortBy) }.padding(horizontal = 14.dp)) {
                FitText("Load ${creditsText(f.shortBy)} More", look.text, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Box1(modifier: Modifier, content: @Composable () -> Unit) =
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = Alignment.Center) { content() }

/** Quick Load: round chips; a tap only fills Custom Amount (nothing is paid). */
@Composable
fun QuickLoadChips(chips: List<QuickLoad>, look: CustomLoadLook, enabled: Boolean, onPick: (Int) -> Unit) {
    if (chips.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Quick Load", style = MaterialTheme.typography.titleSmall, color = look.text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { q ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, look.line), RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled) { onPick(q.credits) }.padding(vertical = 10.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box1(Modifier.size(48.dp).clip(CircleShape).background(look.button)) {
                        Text(creditsText(q.credits), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = look.buttonText, maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.height(6.dp))
                    ChipLine(quickPrice(q), look.muted)
                    // line 2 is always reserved, so chips stay one height
                    Box1(Modifier.height(16.dp)) { quickMatched(q)?.let { ChipLine(it, DeskYellow, FontWeight.Medium) } }
                }
            }
        }
    }
}
