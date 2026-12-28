package com.legumlex.client.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import com.legumlex.client.ui.brand.bandsMonogram
import com.legumlex.client.ui.brand.rememberBands

/*
 * The splash (REQ-156): the advocate's bands fold into the monogram, white on black, edge to edge. No wordmark, no version.
 * The system launch screen before it is the same black with no icon. A tap skips. It plays once per process.
 */
private var played = false

@Composable
fun SplashScreen(onTimeout: () -> Unit) {
    var skip by remember { mutableStateOf(false) }
    val play = remember { !played.also { played = true } }
    // A still mark (animations off, or played already) holds as the splash did before.
    val progress = rememberBands(play = play, skip = skip, stillHold = 1350, duration = 3120, hold = 480, onDone = onTimeout)

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { skip = true } },
        contentAlignment = Alignment.Center,
    ) {
        // The finished LL is the size of the still mark it replaced (82dp LegumMark): the 60-unit view in 111.8dp.
        Box(Modifier.size(111.8.dp).bandsMonogram(Color.White, { w, _ -> w / 60f }, progress))
    }
}
