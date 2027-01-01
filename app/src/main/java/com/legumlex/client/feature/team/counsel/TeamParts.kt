package com.legumlex.client.feature.team.counsel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex

internal val TeamGold = Color(0xFFF5C518)
internal val TeamInk = Color(0xFF18181A)
internal val TeamGreen = Color(0xFF55785D)
internal val TeamGrey = Color(0xFFA2A29F)

/** The face, or initials until (or unless) there is a photo. */
@Composable
internal fun Face(name: String, load: suspend () -> ImageBitmap?, size: Dp, modifier: Modifier = Modifier, key: Any = name, ring: Color? = null) {
    val photo by produceState<ImageBitmap?>(null, key) { value = load() }
    Box(
        modifier.size(size).clip(CircleShape).background(Lex.colors.muted)
            .then(if (ring != null) Modifier.border(2.dp, ring, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val p = photo
        if (p != null) Image(p, "Photo of $name", Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        else Text(initials(name), style = MaterialTheme.typography.titleSmall, color = Lex.colors.mutedForeground)
    }
}

internal fun initials(name: String) = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

/** Yellow on black type (the screen's one answer), or the outlined second choice. */
@Composable
internal fun TeamButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (!primary) Color.Transparent else if (enabled) TeamGold else Lex.colors.muted,
        border = if (primary) null else BorderStroke(1.dp, Lex.colors.input),
    ) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                color = if (!enabled) Lex.colors.mutedForeground else if (primary) Color(0xFF111111) else Lex.colors.foreground)
        }
    }
}

@Composable
internal fun Section(text: String, count: Int? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(text, Modifier.weight(1f))
        if (count != null) Text("$count", color = Color.White, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(CircleShape).background(TeamInk).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** A row with a coloured left edge: one person who waits, or one state. */
@Composable
internal fun EdgeRow(edge: Color, title: String, line: String, lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Surface(
        shape = MaterialTheme.shapes.medium, color = Lex.colors.card, border = BorderStroke(1.dp, Lex.colors.border),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(edge))
            Row(Modifier.weight(1f).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                lead?.invoke()
                Column(Modifier.weight(1f)) {
                    if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                    if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                }
                if (trail != null) trail()
                else if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Lex.colors.foreground)
            }
        }
    }
}

/** A filled note; [gold] for what needs attention. */
@Composable
internal fun Banner(title: String?, text: String, gold: Boolean = true) {
    val ink = if (gold) Color(0xFF111111) else Lex.colors.foreground
    Surface(
        shape = MaterialTheme.shapes.medium, color = if (gold) TeamGold else Lex.colors.card,
        border = if (gold) null else BorderStroke(1.dp, Lex.colors.border), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleSmall, color = ink)
            if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodySmall, color = ink)
        }
    }
}

/** The dark profile card of a person: words on the left, a round photo on the right. */
@Composable
internal fun Hero(eyebrow: String, name: String, role: String, detail: String, photo: @Composable () -> Unit, onCv: (() -> Unit)?, dot: Color = TeamGreen) {
    Surface(color = TeamInk, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(eyebrow, color = TeamGold, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(4.dp))
                Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(role, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                if (detail.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(6.dp))
                    Text(detail, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                }
                if (onCv != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(onClick = onCv, color = TeamGold, shape = CircleShape) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Description, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Read CV", color = Color.Black, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            photo()
        }
    }
}

@Composable
internal fun Heading(text: String) = Text(text.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp, color = Lex.colors.foreground)

@Composable
internal fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, modifier = Modifier.padding(vertical = 8.dp))

/** The join link as a QR code, black on white in either theme so that it scans. */
@Composable
internal fun QrCode(text: String, size: Dp) {
    val m = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0) }
    Canvas(Modifier.size(size).background(Color.White).padding(8.dp).semantics { contentDescription = "QR code of the join link" }) {
        val cell = this.size.width / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y])
            drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

/** A hearing as the mock draws it: the cause and its number, the day at the right. */
@Composable
internal fun HearingCard(title: String, sub: String, date: String?, onClick: (() -> Unit)? = null) {
    val d = com.legumlex.client.feature.board.BoardDates.parse(date)
    val en = java.util.Locale.ENGLISH
    EdgeRow(TeamInk, title, sub, onClick = onClick, trail = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(d?.dayOfWeek?.getDisplayName(java.time.format.TextStyle.SHORT, en).orEmpty(), style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
            Text(d?.dayOfMonth?.toString()?.padStart(2, '0') ?: "", style = MaterialTheme.typography.titleLarge, color = Lex.colors.foreground)
            Text(d?.month?.getDisplayName(java.time.format.TextStyle.SHORT, en)?.uppercase().orEmpty(), style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground)
        }
    })
}
