package com.legumlex.client.feature.associate

import com.legumlex.client.ui.components.DigitBoxes
import com.legumlex.client.data.team.Code
import kotlinx.coroutines.delay
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.data.team.TeamError
import com.legumlex.client.data.team.teamError
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody

val Gold = Color(0xFFF5C518)
private val Ink = Color(0xFF1A1A1C)

/** One call at a time: [busy] while it runs, [error] the server's sentence when it is refused. */
class Runner(private val scope: kotlinx.coroutines.CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    fun run(call: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { call() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = teamError(e).say } finally { busy = false }
        }
    }
}

@Composable
fun rememberRunner(): Runner { val scope = rememberCoroutineScope(); return remember { Runner(scope) } }

/** Throws the [TeamError] of a failed [com.legumlex.client.data.team.teamCall], for a [Runner] to say. */
fun <T> Result<T>.orSay(): T = getOrThrow()

// --- Photos: in memory only, gone with the process and at sign-out ---

object Photos {
    private val cache = android.util.LruCache<String, Bitmap>(24)
    fun clear() = cache.evictAll()
    suspend fun load(key: String, fetch: suspend () -> ResponseBody): Bitmap? = cache.get(key) ?: withContext(Dispatchers.IO) {
        runCatching { fetch().use { it.bytes() }.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()?.also { cache.put(key, it) }
    }
}

@Composable
fun rememberPhoto(key: String?, fetch: suspend () -> ResponseBody): Bitmap? =
    produceState<Bitmap?>(null, key) { value = key?.let { Photos.load(it, fetch) } }.value

@Composable
fun Avatar(photo: Bitmap?, name: String, size: Dp, ring: Color? = null) {
    val shape = CircleShape
    Box(
        Modifier.size(size).clip(shape).background(Lex.colors.muted).then(if (ring != null) Modifier.border(2.dp, ring, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }, fontSize = (size.value / 3).sp, fontWeight = FontWeight.SemiBold, color = Lex.colors.secondaryForeground)
    }
}

/** The mock's head: back, a photo, two lines, and one button at the end. */
@Composable
fun TopHead(small: String, big: String, photo: Bitmap? = null, showPhoto: Boolean = true, onBack: (() -> Unit)? = null, office: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    // REQ-184 B: an office's head is the chrome's grey, as the counsel's header is.
    Row(Modifier.fillMaxWidth().then(if (office) Modifier.background(Lex.colors.chrome) else Modifier).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onBack != null) IconButton(onBack, Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Lex.colors.foreground) }
        if (showPhoto) Avatar(photo, big.removePrefix("Team Of "), 40.dp)
        Column(Modifier.weight(1f)) {
            // REQ-184: inside an office, "Office Of" in italic over the senior's name.
            if (office) {
                val serif = com.legumlex.client.feature.board.Cormorant
                Text(small, fontFamily = serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 19.sp, color = Lex.colors.foreground)
                Text(big, fontFamily = serif, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 27.sp, color = Lex.colors.foreground)
            } else {
                if (small.isNotBlank()) Text(small, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
                Text(big, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
            }
        }
        trailing?.invoke()
    }
}

/** A scrolling page with its head fixed above. */
@Composable
fun Page(head: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Lex.colors.background).imePadding()) {
        head?.invoke()
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
        )
    }
}

/** The heavy condensed capitals of a page's title, with the line above it. */
@Composable
fun Title(title: String, above: String = "", centred: Boolean = false) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start) {
        if (above.isNotBlank()) Text(above, style = MaterialTheme.typography.labelMedium, color = Lex.colors.mutedForeground)
        Text(title.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 30.sp, color = Lex.colors.foreground,
            textAlign = if (centred) TextAlign.Center else TextAlign.Start)
    }
}

@Composable
fun Says(text: String, centred: Boolean = false, modifier: Modifier = Modifier) {
    if (text.isNotBlank()) Text(text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground, textAlign = if (centred) TextAlign.Center else TextAlign.Start)
}

@Composable
fun Refusal(text: String?) {
    text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.danger.softText) }
}

@Composable
fun Section(text: String, count: Int? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
        if (count != null) Text("$count", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clip(CircleShape).background(Ink).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** A short card of the mock: a bold line and a sentence; [gold] for what asks attention. */
@Composable
fun Note(title: String, body: String, gold: Boolean = false, onClick: (() -> Unit)? = null) {
    LexCard(container = if (gold) Gold else Lex.colors.card, borderColor = if (gold) Gold else Lex.colors.border, onClick = onClick) {
        Column(Modifier.padding(12.dp)) {
            if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (gold) Color.Black else Lex.colors.foreground)
            if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodySmall, color = if (gold) Color.Black else Lex.colors.secondaryForeground)
        }
    }
}

/** A row with a black symbol, two lines and a chevron ("Take A Photo"). */
@Composable
fun PickRow(icon: ImageVector, title: String, sub: String = "", enabled: Boolean = true, onClick: () -> Unit) {
    LexCard(onClick = onClick.takeIf { enabled }) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Ink), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Lex.colors.mutedForeground)
        }
    }
}

/** The dark card with a person on the right (owner, mock 4): the words on the left. */
@Composable
fun PersonCard(eyebrow: String, name: String, role: String, city: String, photo: Bitmap?, button: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ink).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(eyebrow, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Gold)
            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            if (role.isNotBlank()) Text(role, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD6D4CF))
            if (city.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(com.legumlex.client.feature.team.counsel.TeamGreen))
                Spacer(Modifier.width(6.dp))
                Text(city, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD6D4CF))
            }
            button?.let { Spacer(Modifier.height(6.dp)); it() }
        }
        Avatar(photo, name, 92.dp, ring = Gold)
    }
}

/** "Step 4 Of 10" as the mock's dashes. */
@Composable
fun Dashes(step: Int, of: Int) {
    if (of > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(of) { Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (it < step) Lex.colors.foreground else Lex.colors.border)) }
    }
}

@Composable
fun Link(text: String, strong: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
        Text("$text ", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
        Text(strong, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Lex.colors.foreground)
    }
}

@Composable
fun Spinner() {
    Box(Modifier.fillMaxSize().background(Lex.colors.background), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
    }
}

// --- Mock 6's controls, one of each for all of these screens ---

/** The main button: yellow with black words, grey when it cannot be pressed. */
@Composable
fun AssocPrimary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    com.legumlex.client.feature.team.counsel.TeamButton(text, modifier, primary = true, enabled = enabled, onClick = onClick)

/** The second choice: outlined. */
@Composable
fun AssocSecondary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    com.legumlex.client.feature.team.counsel.TeamButton(text, modifier, enabled = enabled, onClick = onClick)

/** One box with its small label inside above the value; [hint] stands inside, under it. [onClick] makes it a field that is picked (a date). */
@Composable
fun AssocField(
    label: String, value: String, onChange: (String) -> Unit = {}, hint: String = "", keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    lines: Int = 1, locked: Boolean = false, prefix: String = "", placeholder: String = "", onClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val style = androidx.compose.ui.text.TextStyle(color = if (locked) Lex.colors.mutedForeground else Lex.colors.foreground, fontFamily = com.legumlex.client.ahc.theme.Inter, fontSize = 15.sp, lineHeight = 21.sp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lex.colors.card).border(1.dp, if (focused) Lex.colors.foreground else Lex.colors.input, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 11.5.sp, color = Lex.colors.mutedForeground)
        if (onClick != null) Text(value.ifBlank { placeholder }, style = style)
        else Row {
            if (prefix.isNotBlank()) Text("$prefix ", style = style)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotBlank()) Text(placeholder, style = style.copy(color = Lex.colors.mutedForeground))
                androidx.compose.foundation.text.BasicTextField(
                    value, onChange, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
                    readOnly = locked, singleLine = lines == 1, minLines = lines, textStyle = style,
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Lex.colors.foreground),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
                )
            }
        }
        if (hint.isNotBlank()) Text(hint, fontSize = 11.5.sp, color = Lex.colors.mutedForeground)
    }
}

/** The yellow pill with the camera: "Your Photo", "Change Photo" (as screen 16). */
@Composable
fun PhotoPill(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    androidx.compose.material3.Surface(onClick = onClick, enabled = enabled, color = if (enabled) Gold else Lex.colors.muted, shape = CircleShape) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(16.dp), tint = Color.Black)
            Spacer(Modifier.width(6.dp))
            Text(text, color = Color.Black, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Ten digits in two halves, as the mock-up writes a number. */
fun groupedMobile(number: String): String = com.legumlex.client.feature.team.counsel.mobileLine(number, true)

/** Mock 29: the two stages of an application, Sent and Accepted; [accepted] fills the second. */
@Composable
fun SentStages(accepted: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.Top) {
        Stage("Sent", "1", done = true)
        Box(Modifier.weight(1f).padding(top = 15.dp, start = 8.dp, end = 8.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Lex.colors.border))
        Stage("Accepted", "2", done = accepted)
    }
}

@Composable
private fun Stage(label: String, number: String, done: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (done) com.legumlex.client.feature.team.counsel.TeamGreen else Lex.colors.border), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = Color.White) else Text(number, color = Lex.colors.foreground, fontWeight = FontWeight.Bold)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
    }
}

/** Seconds counted down from [start]; null stays null. Restarts when [key] changes. */
@Composable
fun rememberCountdown(start: Int?, key: Any?): Int? {
    var left by remember(key) { mutableStateOf(start) }
    LaunchedEffect(key) { while ((left ?: 0) > 0) { delay(1000); left = (left ?: 1) - 1 } }
    return left
}

/** The code's boxes, the SMS after its wait, a new code, and the server's sentences. */
@Composable
fun CodeEntry(said: String, code: Code?, sent: Int, typed: String, onTyped: (String) -> Unit, run: Runner, onVerify: () -> Unit, onSms: () -> Unit, onNew: () -> Unit, onBack: () -> Unit, withoutIt: (() -> Unit)? = null) {
    val wait = rememberCountdown(code?.smsIn, sent)
    Says(said)
    DigitBoxes(typed, 6, onTyped, enabled = !run.busy)
    Refusal(run.error)
    AssocPrimary("Continue", onVerify, enabled = !run.busy && typed.length == 6)
    if (wait != null) AssocSecondary(if (wait > 0) "Send It By SMS, In $wait Seconds" else "Send It By SMS", onSms, enabled = !run.busy && wait == 0)
    AssocSecondary("Send A New Code", onNew, enabled = !run.busy)
    withoutIt?.let { AssocSecondary("Continue Without It", it, enabled = !run.busy) }
    AssocSecondary("Back", onBack)
}
