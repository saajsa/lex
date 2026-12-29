package com.legumlex.client.feature.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.TextUnit
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.feature.scanner.rememberDocumentScannerLauncher

// REQ-158: the pieces of a sign up step, shared by the counsel (step B) and client (step C) sign ups.

/** Line boxes exactly as tall as the mockup's: the line height is not trimmed at the first and last line. */
internal val Tight = TextStyle(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

/**
 * Cormorant in a line box as tall as the mockup's: Compose keeps the font's own height (1.211em) when the line is shorter
 * than it, so the surplus is taken off, half above and half below. Ink may sit outside the box, as on the web.
 */
internal fun Modifier.cssLine(fontSize: TextUnit, lineHeight: TextUnit) = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val extra = (fontSize.toPx() * 1.211f - lineHeight.toPx()).roundToInt().coerceAtLeast(0)
    layout(p.width, p.height - extra) { p.place(0, -extra / 2) }
}

private val SlipShape = RoundedCornerShape(16.dp)

@Composable
internal fun Said(text: String, color: Color, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = entryBody.copy(color = color))

/**
 * One step: its title, a middle that scrolls, its small links centred just above the foot, and the foot.
 * With the keyboard up on a short screen only the middle is left, so the field shows.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.Step(
    title: String, sub: String, next: String, enabled: Boolean, busy: Boolean, onBack: () -> Unit, onNext: () -> Unit,
    error: String, note: String = "", links: (@Composable ColumnScope.() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    // In landscape the links scroll with the step, so the fields keep the room.
    val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(title, Modifier.semantics { heading() }.cssLine(33.sp, 35.64.sp), color = Entry.Paper, fontFamily = Cormorant, fontWeight = FontWeight.Medium,
            fontSize = 33.sp, lineHeight = 35.64.sp, style = Tight)
        if (sub.isNotBlank()) Text(sub, Modifier.padding(top = 8.dp), color = Entry.Mute, fontFamily = Inter, fontSize = 14.sp, lineHeight = 21.sp, style = Tight)
        Column(Modifier.fillMaxWidth().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            body()
            if (note.isNotBlank()) Said(note, Entry.Gold)
            // The newest refusal is brought into view.
            if (error.isNotBlank()) {
                val show = remember { BringIntoViewRequester() }
                LaunchedEffect(error) { runCatching { show.bringIntoView() } }
                Said(error, Entry.Error, Modifier.bringIntoViewRequester(show))
            }
            if (short && links != null) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = links)
        }
    }
    val keyboard = WindowInsets.isImeVisible
    val above = heightAboveKeyboard()
    if (keyboard && above < FOOT_ROOM_DP) return
    val linked = links != null && !short && !(keyboard && above < KEYBOARD_ROOM_DP)
    if (linked) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = links!!)
    EntryFoot(if (busy) "Please wait" else next, enabled && !busy, onBack, onNext, Modifier.padding(top = if (linked) 4.dp else 20.dp))
}

/** A labelled box; TalkBack calls the box by its label. */
@Composable
internal fun Labelled(
    label: String, value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    type: KeyboardType = KeyboardType.Text, capitals: Boolean = false, readOnly: Boolean = false, ime: ImeAction = ImeAction.Next, focus: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.clearAndSetSemantics {}, color = Entry.Dim, fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp, style = Tight)
        DarkField(value, onValue, hint, true, null, type, ime, {}, focus = focus, name = label, capitals = capitals, readOnly = readOnly)
    }
}

@Composable
internal fun Pick(label: String, value: String, options: List<String>, hint: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.clearAndSetSemantics {}, color = Entry.Dim, fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp, style = Tight)
        Box {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(FieldShape).background(Entry.Room).border(1.dp, Entry.Edge, FieldShape)
                    .clickable(role = Role.DropdownList) { open = true }.semantics(mergeDescendants = true) { contentDescription = label }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { Text(value.ifBlank { hint }, color = if (value.isBlank()) Entry.Dim else Entry.Paper, fontFamily = Inter, fontSize = 15.sp) }
            DropdownMenu(open, { open = false }) { options.forEach { o -> DropdownMenuItem({ Text(o) }, { open = false; onPick(o) }) } }
        }
    }
}

@Composable
internal fun Slip(rows: List<Pair<String, String>>) {
    Column(Modifier.fillMaxWidth().clip(SlipShape).background(Entry.Room).border(1.dp, Entry.Line, SlipShape).padding(horizontal = 16.dp, vertical = 8.dp)) {
        rows.forEach { (a, b) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(a, color = Entry.Dim, fontFamily = Inter, fontSize = 13.sp)
                Text(b, Modifier.weight(1f), color = Entry.Paper, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, textAlign = TextAlign.End)
            }
        }
    }
}

/** The one box a step is sent with: what is agreed to, in the server's (or the web's) words. */
@Composable
internal fun Tick(text: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val box = RoundedCornerShape(7.dp)
    Box(Modifier.size(22.dp).clip(box).background(if (checked) Entry.Gold else Color.Transparent).border(1.dp, if (checked) Entry.Gold else CardRule, box), Alignment.Center) {
        if (checked) Image(Lines.check(Entry.Ink), null, Modifier.size(15.dp))
    }
    Text(text, Modifier.weight(1f), style = entryBody)
}

/** The code screen's two ways to get another code; the countdown is the server's. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CodeLinks(smsIn: Int, resendIn: Int, busy: Boolean, onSms: () -> Unit, onNew: () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
        if (smsIn == 0) Link("Send by SMS instead", !busy, onClick = onSms)
        Link(if (resendIn > 0) "Send a new code in %d:%02d".format(resendIn / 60, resendIn % 60) else "Send a new code", resendIn == 0 && !busy, onClick = onNew)
    }

/** The gold ring and tick of a finished step. */
@Composable
internal fun Seal() = Canvas(Modifier.size(96.dp).clearAndSetSemantics {}) {
    val k = size.width / 104f
    drawCircle(Entry.Gold, 49f * k, style = Stroke(2.5f * k))
    drawPath(Path().apply { moveTo(33f * k, 53.5f * k); lineTo(46f * k, 66.5f * k); lineTo(71f * k, 39.5f * k) }, Entry.Gold,
        style = Stroke(4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
internal fun ColumnScope.DoneScreen(title: String, sub: String, action: String, onAction: () -> Unit, later: String? = null, onLater: () -> Unit = {}) {
    // As the mockup draws it: from the step's top, to the left.
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        // Landscape has no room for the seal: the words and the button come first.
        val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
        if (!short) Seal()
        Text(title, Modifier.padding(top = if (short) 0.dp else 28.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite }, color = Entry.Paper, fontFamily = Cormorant,
            fontWeight = FontWeight.Medium, fontSize = 33.sp, lineHeight = 35.64.sp, style = Tight)
        Text(sub, Modifier.padding(top = 8.dp), color = Entry.Mute, fontFamily = Inter, fontSize = 14.sp, lineHeight = 21.sp, style = Tight)
        Box(Modifier.padding(top = 20.dp)) { BigButton(action, true, google = false, onClick = onAction) }
        if (later != null) Box(Modifier.fillMaxWidth(), Alignment.Center) { Link(later, onClick = onLater) }
    }
}

/** The strip's left while signing up: the question in the window's serif, the way under it. */
@Composable
internal fun StripLink(lead: String, action: String, onClick: () -> Unit) = Column(
    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(top = 3.dp),
) {
    Text(lead, color = Entry.Ink, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 16.1.sp, style = Tight, maxLines = 1)
    Text(action, Modifier.padding(top = 2.dp), color = Entry.Ink, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.5.sp,
        lineHeight = 18.75.sp, style = Tight, textDecoration = TextDecoration.Underline, maxLines = 1)
}

/** What a document card shows; the caller decides it from the server's answer. */
internal data class DocState(
    /** The line under the title. */
    val line: String,
    /** Read or saved: a solid card with a gold line and a remove button. */
    val done: Boolean = false,
    /** The line is a problem with the file. */
    val bad: Boolean = false,
    /** Uploading and being read: 0 to 1. */
    val progress: Float? = null,
)

private val CardRule = Color(0xFF4A4841)

/** One document: the whole card opens the sheet (camera, photo, file); once read it has a remove button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DocCard(title: String, state: DocState, enabled: Boolean, onPicked: (Uri) -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier,
    /** Three or more documents: the rows are drawn closer. */
    tight: Boolean = false) {
    var sheet by remember { mutableStateOf(false) }
    // Registered here, not in the sheet: the answer arrives after the sheet has gone.
    val scan = rememberDocumentScannerLauncher { uri -> if (uri != null) onPicked(uri) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onPicked(uri) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onPicked(uri) }
    val canPick = enabled && !state.done && state.progress == null
    Row(
        modifier.fillMaxWidth().heightIn(min = if (tight) 68.dp else 80.dp).clip(SlipShape).background(if (state.done) Entry.Room else Color.Transparent)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(if (state.done) Entry.Line else CardRule, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(16.dp.toPx()),
                    style = Stroke(w, pathEffect = if (state.done) null else PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                state.progress?.let { drawRect(Entry.Gold, Offset(0f, size.height - 3.dp.toPx()), Size(size.width * it.coerceIn(0f, 1f), 3.dp.toPx())) }
            }
            .clickable(enabled = canPick, role = Role.Button, onClickLabel = "Add") { sheet = true }.padding(start = 21.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Image(Duo.idCard(Entry.Paper, Entry.Ink, Entry.Gold), null, Modifier.size(32.dp))
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(title, color = Entry.Paper, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, lineHeight = 18.85.sp, style = Tight)
            Text(state.line, color = if (state.bad) Entry.Error else if (state.done) Entry.Gold else Entry.Dim, fontFamily = Inter, fontSize = 12.5.sp,
                lineHeight = 18.75.sp, style = Tight)
        }
        if (state.done) Box(
            Modifier.size(48.dp).clip(FieldShape).clickable(enabled = enabled, role = Role.Button, onClick = onRemove).semantics { contentDescription = "Remove $title" },
            contentAlignment = Alignment.Center,
        ) { Image(Lines.close(Entry.Dim), null, Modifier.size(16.dp)) }
    }
    if (sheet) ModalBottomSheet(
        onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Entry.Paper, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 18.dp).size(36.dp, 4.dp).background(Color(0xFFC9C6BD), RoundedCornerShape(2.dp))) },
    ) {
        DocSheetRows(title) { w ->
            sheet = false
            when (w) {
                0 -> scan()
                1 -> photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                else -> file.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
            }
        }
    }
}

@Composable
private fun DocSheetRows(title: String, onPick: (Int) -> Unit) = Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
    Text("Add $title", Modifier.semantics { heading() }, color = Entry.Ink, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 29.sp)
    Text("A clear copy, up to 10 MB.", Modifier.padding(top = 4.dp, bottom = 14.dp), color = Color(0xFF6D6A63), fontFamily = Inter, fontSize = 13.sp)
    val rows: List<Triple<ImageVector, String, String>> = listOf(
        Triple(Duo.camera(Entry.Ink, Entry.Paper, Entry.Gold), "Scan with the camera", "Finds the edges for you"),
        Triple(Duo.picture(Entry.Ink, Entry.Paper, Entry.Gold), "Choose a photo", "From your gallery"),
        Triple(Duo.page(Entry.Ink, Entry.Gold), "Choose a file", "PDF, JPG or PNG"),
    )
    rows.forEachIndexed { i, (icon, head, line) ->
        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Entry.Rule))
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { onPick(i) }, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Image(icon, null, Modifier.size(30.dp))
            Column {
                Text(head, color = Entry.Ink, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                Text(line, color = Color(0xFF6D6A63), fontFamily = Inter, fontSize = 12.5.sp)
            }
        }
    }
}
