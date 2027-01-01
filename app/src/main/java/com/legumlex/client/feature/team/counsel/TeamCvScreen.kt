package com.legumlex.client.feature.team.counsel

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.data.team.teamError
import com.legumlex.client.feature.board.pdfPageSizes
import com.legumlex.client.feature.board.renderPdfPageAt
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.theme.Zinc500
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** An applicant's or associate's CV, read in the app (screen 6). */
@Composable
fun TeamCvScreen(person: Int, vm: TeamViewModel = viewModel()) {
    var file by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(person) {
        vm.cv(person).mapCatching { f -> f to withContext(Dispatchers.IO) { pdfPageSizes(f) } }
            .onSuccess { (f, s) -> file = f; pages = s }
            .onFailure { error = teamError(it).say }
    }
    // A CV is on the device only while its page is open.
    DisposableEffect(person) { onDispose { file?.delete() } }
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    Box(Modifier.fillMaxSize().background(Zinc500), contentAlignment = Alignment.Center) {
        val f = file
        when {
            error != null -> Text(error.orEmpty(), Modifier.padding(24.dp), color = androidx.compose.ui.graphics.Color.White)
            f == null -> CircularProgressIndicator(color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(pages.size) { i ->
                    val bmp by produceState<Bitmap?>(null, f, i) { value = withContext(Dispatchers.IO) { runCatching { renderPdfPageAt(f, i, widthPx) }.getOrNull() } }
                    val m = Modifier.fillMaxWidth().aspectRatio(pages[i].first.toFloat() / pages[i].second.coerceAtLeast(1))
                    bmp?.let { Image(it.asImageBitmap(), "Page ${i + 1}", m, contentScale = ContentScale.FillWidth) } ?: Box(m.background(androidx.compose.ui.graphics.Color.White))
                }
            }
        }
    }
}
