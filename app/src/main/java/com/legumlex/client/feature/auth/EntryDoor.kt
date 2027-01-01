package com.legumlex.client.feature.auth

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.data.auth.DoorChoice
import com.legumlex.client.feature.associate.joinKey
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.ui.brand.LegumMark

// REQ-177 D1: what the one sign-in door shows beside signing in: the two choices for an account nobody knows on the Counsel side,
// a join link, and the choice of somebody who is both a client and a junior or clerk.

@Composable
private fun Room(title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text(title, Modifier.semantics { heading() }, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 38.sp, color = Entry.Paper, textAlign = TextAlign.Center)
    content()
}

@Composable
internal fun EntryOffer(openOwn: (() -> Unit)?, join: (() -> Unit)?, back: () -> Unit, clientArea: (() -> Unit)?, modifier: Modifier = Modifier) =
    Room(if (clientArea != null) "No Counsel Workspace Yet" else "Next Step", modifier) {
    // REQ-183: a signed-in client with no workspace gets the Client Area beside the two.
    if (openOwn != null) BigButton("Open Your Own Workspace", true, google = false, onClick = openOwn)
    if (join != null) BigButton("Join A Counsel", true, google = false, onClick = join)
    if (clientArea != null) BigButton("Client Area", true, google = false, onClick = clientArea) else Link("Back", onClick = back)
}

/** The same two, quietly, under the server's sentence for a mobile number with no sign-in. */
@Composable
internal fun OfferLinks(openOwn: () -> Unit, join: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Link("Open Your Own Workspace", onClick = openOwn)
    Link("Join A Counsel", onClick = join)
}

/** A join link, pasted or scanned. */
@Composable
internal fun EntryJoin(open: (String) -> Unit, back: () -> Unit, modifier: Modifier = Modifier) = Room("Join A Counsel", modifier) {
    val context = LocalContext.current
    var link by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    fun take(text: String?) { val key = joinKey(text); wrong = key == null; if (key != null) open(key) }
    Text("Ask the counsel you work with for the join link.", style = entryBody, textAlign = TextAlign.Center)
    DarkField(link, { link = it; wrong = false }, "Paste The Join Link", true, null, KeyboardType.Uri, ImeAction.Done, { take(link) }, name = "Join Link")
    if (wrong) Text("That is not a join link.", style = entryBody.copy(color = Entry.Error))
    BigButton("Continue", link.isNotBlank(), google = false) { take(link) }
    BigButton("Scan Join Link", true, google = false) { scanLink(context, ::take) }
    Link("Back", onClick = back)
}

private fun scanLink(context: Context, found: (String?) -> Unit) {
    GmsBarcodeScanning.getClient(context, GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()).startScan()
        .addOnSuccessListener { found(it.rawValue) }
}

private val Ink = Color(0xFF151513)
private val Paper = Color(0xFFF4F3EF)
private val Mute = Color(0xFF6B6A65)
private val Rule = Color(0xFFDCD9D2)

/** In the look of the workspace chooser: the workspace is the dark card, the client area the white one. The words are the server's. */
@Composable
internal fun DoorChoiceScreen(choices: List<DoorChoice>, busy: Boolean, error: String?, pick: (String) -> Unit, back: () -> Unit) {
    // While the chosen side is signing in, Back does nothing: the sign-in would complete all the same.
    BackHandler { if (!busy) back() }
    Box(Modifier.fillMaxSize().background(Paper).clickable(interactionSource = null, indication = null) {}) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LegumMark(28.dp, fillColor = Ink)
            Text("Where To Today?", Modifier.padding(top = 16.dp, bottom = 16.dp).semantics { heading() }, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 34.sp, color = Ink)
            choices.forEach { c ->
                val dark = c.to == "workspace"
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape).background(if (dark) Ink else Color.White)
                        .then(if (dark) Modifier else Modifier.border(1.dp, Rule, shape))
                        .clickable(enabled = !busy, role = Role.Button) { pick(c.to) }.padding(horizontal = 20.dp, vertical = 22.dp),
                ) {
                    Text(c.name, fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Light, color = if (dark) Paper else Ink)
                    val who = listOf(c.person, c.role).filter { it.isNotBlank() }.joinToString(", ")
                    if (who.isNotEmpty()) Text(who, Modifier.padding(top = 4.dp), fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (dark) Paper else Ink)
                    Text(c.say, Modifier.padding(top = 6.dp), fontFamily = Inter, fontSize = 13.sp, color = if (dark) Rule else Mute)
                }
            }
            if (error != null) Text(error, fontFamily = Inter, fontSize = 13.sp, color = Mute)
            Text("Back", Modifier.clickable(enabled = !busy, role = Role.Button, onClick = back).padding(vertical = 14.dp), fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink)
        }
    }
}
