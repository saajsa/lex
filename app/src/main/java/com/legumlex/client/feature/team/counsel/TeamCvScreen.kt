package com.legumlex.client.feature.team.counsel

import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.legumlex.client.data.team.teamError
import com.legumlex.client.feature.board.PdfViewer
import com.legumlex.client.feature.board.ViewerState
import com.legumlex.client.feature.board.downloadName
import com.legumlex.client.feature.board.pdfPageSizes
import com.legumlex.client.feature.board.shareSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

/** What a CV that arrived but cannot be drawn says; the platform's renderer refuses a locked PDF with a SecurityException. */
internal fun cvFault(e: Throwable): String =
    if (e is SecurityException) "This CV is locked with a password, so it cannot be shown here."
    else "This CV cannot be read. The file may be damaged."

internal fun cvTitle(name: String): String = if (name.isBlank()) "CV" else "CV, $name"

/**
 * A CV, in the order viewer (REQ-184), a page of its own like an order. A private paper: the working copy goes when the page
 * closes, and what a killed process left goes at the next start or the next CV. Share alone leaves a second copy, which the
 * receiving app reads after we may have gone: it goes when a CV is next opened, at a start a day later, or at sign-out.
 */
@Composable
internal fun CvScreen(person: Int, name: String, fetch: suspend () -> ResponseBody, onClose: () -> Unit) {
    val context = LocalContext.current
    val title = cvTitle(name)
    val fileName = downloadName(title)
    var state by remember { mutableStateOf<ViewerState>(ViewerState.Loading) }
    var tick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    // A folder for each opening: a closed page's late clean-up cannot take the file of the next.
    val file = remember(person) { newCvFile(context.cacheDir, fileName) }

    LaunchedEffect(person, tick) {
        state = ViewerState.Loading
        runCatching {
            withContext(Dispatchers.IO) {
                clearForCv(context.cacheDir)
                file.parentFile?.mkdirs()
                fetch().use { body -> file.outputStream().use { body.byteStream().copyTo(it) } }
                coroutineContext.ensureActive()   // closed while it downloaded: nothing stays
            }
        }.onFailure { file.parentFile?.deleteRecursively(); state = ViewerState.Error(teamError(it).say) }
            .onSuccess {
                runCatching { withContext(Dispatchers.IO) { pdfPageSizes(file) } }
                    .onSuccess { state = if (it.isEmpty()) ViewerState.Error("This CV has no pages.") else ViewerState.Ready(file, it) }
                    .onFailure { state = ViewerState.Error(cvFault(it)) }
            }
    }
    DisposableEffect(person) { onDispose { file.parentFile?.deleteRecursively() } }

    PdfViewer(state, title, "", onClose, onRetry = { tick++ }, share = { f ->
        scope.launch {
            runCatching {
                val copy = withContext(Dispatchers.IO) {
                    File(shareDir(context.cacheDir).apply { mkdirs() }, fileName).also { f.copyTo(it, overwrite = true) }
                }
                shareSheet(context, copy, title, subject = title, chooser = "Share CV")
            }.onFailure { Toast.makeText(context, "The CV could not be shared.", Toast.LENGTH_SHORT).show() }
        }
    })
}

private fun workDir(cacheDir: File) = File(cacheDir, "board/cv")
private fun shareDir(cacheDir: File) = File(cacheDir, "board/cvshare")

internal fun newCvFile(cacheDir: File, fileName: String) = File(workDir(cacheDir), "${UUID.randomUUID()}/$fileName")

/** As a CV is opened: every earlier copy goes. */
internal fun clearForCv(cacheDir: File) {
    workDir(cacheDir).deleteRecursively()
    shareDir(cacheDir).deleteRecursively()
}

/**
 * At process start: working copies go at once. The shared copy only once it is a day old, for a receiving app's read can itself
 * be what started the process.
 */
internal fun clearCvLeftovers(cacheDir: File, now: Long = System.currentTimeMillis()) {
    workDir(cacheDir).deleteRecursively()
    // The working copy of builds before this viewer, left behind the same way.
    File(cacheDir, "board").listFiles()?.filter { it.name.startsWith("team_cv_") && it.name.endsWith(".pdf") }?.forEach { it.delete() }
    shareDir(cacheDir).listFiles()?.filter { now - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
}
