package com.legumlex.client.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.board.FirstRunArt
import com.legumlex.client.feature.board.FirstRunArtKind
import com.legumlex.client.feature.board.SealYellow
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch

/** One card: its scene, its title and its one line. */
private data class FirstCard(val art: FirstRunArtKind, val title: String, val line: String)

private val CARDS = listOf(
    FirstCard(FirstRunArtKind.Matters, "Your Matters, Tracked", "Every hearing, order and notice in one place, and a word before each date."),
    FirstCard(FirstRunArtKind.Counsel, "A Workspace For Counsel", "A daily board of your cases, checked against the court every morning."),
    FirstCard(FirstRunArtKind.Ask, "Ask An Advocate", "Write to us, sit down on video, or book a time. We answer in plain words."),
)

/**
 * The first run: three swipeable cards (Skip, Continue), then the chat "Who is this for?" with four one-tap answers. The flag is set when
 * Skip is pressed or an answer is taken; [onAnswer] hands the answer to the sign-in screen (the same routes as the orb's petals).
 */
@Composable
fun FirstRunScreen(onAnswer: (FirstRunAnswer) -> Unit) {
    val context = LocalContext.current
    val flag = remember { SharedFirstRunFlag(context) }
    var chat by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Lex.colors.background)) {
        if (!chat) Cards(onSkip = { flag.markSeen(); chat = true }, onContinue = { chat = true })
        else Chat { a -> flag.markSeen(); onAnswer(a) }
    }
}

@Composable
private fun Cards(onSkip: () -> Unit, onContinue: () -> Unit) {
    val pager = rememberPagerState { CARDS.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onSkip) { Text("Skip", color = Lex.colors.mutedForeground) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val c = CARDS[i]
            Column(Modifier.fillMaxSize().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF141414)).padding(18.dp)) {
                    FirstRunArt(c.art, Modifier.fillMaxWidth(), height = 190.dp)
                }
                Text(c.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Text(c.line, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            CARDS.indices.forEach { i ->
                val on = pager.currentPage == i
                Box(Modifier.padding(horizontal = 3.dp).size(width = if (on) 20.dp else 7.dp, height = 7.dp).clip(RoundedCornerShape(50))
                    .background(if (on) Lex.colors.foreground else Lex.colors.input))
            }
        }
        // Continue moves on through the cards, then into the chat.
        LegumPrimaryButton(if (pager.currentPage < CARDS.lastIndex) "Continue" else "Continue", {
            if (pager.currentPage < CARDS.lastIndex) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else onContinue()
        })
    }
}

@Composable
private fun Chat(onAnswer: (FirstRunAnswer) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(SealYellow).border(4.dp, Lex.colors.input, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = Color(0xFF15130F), modifier = Modifier.size(14.dp))
            }
            Column {
                Text("Lex Intelligence", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                Text("Legum Lex", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
        }
        Spacer(Modifier.height(18.dp))
        val bubble = RoundedCornerShape(12.dp)
        Text("Who is this for?", style = MaterialTheme.typography.titleLarge, color = Lex.colors.foreground,
            modifier = Modifier.clip(bubble).background(Lex.colors.card).border(1.dp, Lex.colors.border, bubble).padding(horizontal = 16.dp, vertical = 14.dp))
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FirstRunAnswer.values().forEach { a -> AnswerRow(a.label) { onAnswer(a) } }
        }
    }
}

/** One answer: a single line that starts at 15 sp, steps down to 13 sp to fit, and only then ends in an ellipsis. */
@Composable
private fun AnswerRow(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    var size by remember(text) { mutableStateOf(15) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(Lex.colors.card).border(1.dp, Lex.colors.border, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, Modifier.weight(1f), fontSize = size.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, color = Lex.colors.foreground,
            fontWeight = FontWeight.Medium, onTextLayout = { r -> if (r.hasVisualOverflow && size > 13) size = 13 })
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Lex.colors.mutedForeground, modifier = Modifier.size(18.dp))
    }
}
