package com.legumlex.client.feature.auth

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.foundation.background
import com.legumlex.client.data.auth.DoorChoice
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.AuthRepository
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.feature.workspace.WorkspaceSession
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import com.legumlex.client.ui.components.BarIcons
import com.legumlex.client.ui.components.ChoicePage
import com.legumlex.client.ui.components.doorCards
import com.legumlex.client.ui.components.offerCards
import com.legumlex.client.ui.components.officeCard
import com.legumlex.client.feature.associate.joinKey
import com.legumlex.client.feature.board.Cormorant

// REQ-177 D1: what the one sign-in door shows beside signing in: the two choices for an account with no workspace on the Counsel side,
// a join link, and the choice of somebody the server cannot place by the door alone.

@Composable
private fun Room(title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text(title, Modifier.semantics { heading() }, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 38.sp, color = Entry.Paper, textAlign = TextAlign.Center)
    content()
}

/** REQ-184: no workspace to enter: open one's own, or join a counsel. A signed-in client ([signedIn]) leaves only by signing out. */
@Composable
internal fun OfferPage(
    openOwn: (() -> Unit)?, join: (() -> Unit)?, signedIn: Boolean, busy: Boolean = false, notes: List<String> = emptyList(), leave: () -> Unit,
) = ChoicePage(
    title = "No workspace yet.", say = "Open your own, or join the office of a counsel.",
    cards = offerCards(openOwn != null, join != null),
    onPress = { if (it.key == "open") openOwn?.invoke() else join?.invoke() },
    onClose = leave, links = listOf((if (signedIn) "Sign Out" else "Back") to leave), busy = busy, edge = true, notes = notes,
)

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

/** Somebody the server asks: a card for each choice. The names and the roles are the server's. */
@Composable
internal fun DoorChoiceScreen(choices: List<DoorChoice>, door: String?, byEmail: Boolean, busy: Boolean, error: String?, pick: (String) -> Unit, back: () -> Unit) {
    // While the chosen side is signing in, Back does nothing: the sign-in would complete all the same.
    BackHandler { if (!busy) back() }
    val two = choices.map { it.person }.filter { it.isNotBlank() }.distinct().size > 1
    ChoicePage(
        title = if (two) "Who is signing in?" else "Choose a workspace.",
        say = if (two) (if (byEmail) "Two people use this email address." else "Two people use this mobile number.") else "Your own practice, and the offices where you assist.",
        cards = doorCards(choices, door), onPress = { pick(it.key) }, onClose = back, links = listOf("Back" to back),
        notes = listOfNotNull(error), busy = busy, edge = true,
    )
}

/**
 * REQ-184: signed in at the Counsel door with no workspace: the only page of that sign-in. Open Your Own Workspace and Join go on top
 * of it and come back to it; Close, Back and Sign Out sign out. A workspace got meanwhile opens ([entered]).
 */
@Composable
internal fun NoWorkspaceScreen(openOwn: () -> Unit, join: (String) -> Unit, office: (Int) -> Unit, workspaces: () -> Unit, entered: () -> Unit, signedOut: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var team by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var joining by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var offices by remember { mutableStateOf<List<com.legumlex.client.data.team.Workspace>>(emptyList()) }
    val ws by WorkspaceSession.workspaces.collectAsState()
    val notes = listOfNotNull(WorkspaceSession.noneNote.takeIf { it.isNotBlank() })
    var tick by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }
    // Both are read again on every return and on Try Again: what was read stays when the server cannot be reached.
    LaunchedEffect(tick) {
        val config = runCatching { ApiClient.get(context).googleConfig() }.getOrNull()
        if (config != null) team = teamOpen(config)
        failed = config == null
        WorkspaceSession.open(ApiClient.get(context), TokenStore(context.applicationContext))
        // Offices they assist in stay open to them.
        com.legumlex.client.data.team.teamCall { ApiClient.team(context).me() }.onSuccess { offices = com.legumlex.client.data.team.parseMe(it).workspaces }
        if (!WorkspaceSession.noneYet) entered()
        else if (WorkspaceSession.workspaces.value == null) failed = true
    }
    fun leave() {
        if (leaving) return
        leaving = true
        scope.launch {
            AuthRepository(ApiClient.get(context), TokenStore(context.applicationContext), context.cacheDir).signOut()
            signedOut()
        }
    }
    BackHandler { if (joining) joining = false else leave() }
    if (failed && !joining) {
        // The app's usual page for a server that cannot be reached, with the one way out.
        Column(Modifier.fillMaxSize().background(com.legumlex.client.ui.theme.Lex.colors.background).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f)) { com.legumlex.client.feature.home.HomeError("The server could not be reached. Check your connection.", denied = false) { failed = false; tick++ } }
            androidx.compose.material3.TextButton(::leave, enabled = !leaving) { Text("Sign Out", color = com.legumlex.client.ui.theme.Lex.colors.foreground) }
            BarIcons(dark = !com.legumlex.client.ui.theme.Lex.colors.isDark)
            Spacer(Modifier.height(16.dp))
        }
    } else if (joining) Box(Modifier.fillMaxSize().background(Entry.Ink).statusBarsPadding().navigationBarsPadding()) {
        BarIcons(dark = false)
        EntryJoin(join, { joining = false }, Modifier.fillMaxSize())
    } else if (offices.isNotEmpty()) ChoicePage(
        title = "Choose an office.", say = "The counsel you work with.",
        cards = offices.map { officeCard(it) } + offerCards(canOpen = ws?.counsel?.canAdd == true, canJoin = false),
        onPress = { card -> if (card.key == "open") openOwn() else offices.firstOrNull { "office:${it.member}" == card.key }?.let { office(it.clientId) } },
        onClose = ::leave, links = listOf("Sign Out" to ::leave), onLink = { workspaces() }, busy = leaving, edge = true, notes = notes,
    ) else OfferPage(openOwn.takeIf { ws?.counsel?.canAdd == true }, { joining = true }.takeIf { team }, signedIn = true, busy = leaving, notes = notes,
        leave = ::leave)
}
