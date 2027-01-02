package com.legumlex.client.feature.associate

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.Me
import com.legumlex.client.data.team.Workspace
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.ui.components.ChoicePage
import com.legumlex.client.ui.components.WorkCard
import com.legumlex.client.ui.components.choiceWords
import com.legumlex.client.ui.components.offerCards
import com.legumlex.client.ui.components.officeCard
import com.legumlex.client.ui.components.personalCard
import com.legumlex.client.ui.theme.Lex

/** REQ-184: the offices, as cards. A counsel who assists ([own] set) has their own workspace first. */
@Composable
fun AssocWorkspaces(
    counsel: Boolean,
    own: (() -> Unit)?,
    said: String,
    enter: (Workspace) -> Unit,
    profile: () -> Unit,
    askMobile: () -> Unit,
    signOut: (() -> Unit)?,
    register: () -> Unit,
    join: () -> Unit,
) {
    val context = LocalContext.current
    // A junior or clerk has no other screen that asks for the notification permission.
    com.legumlex.client.push.AskNotificationsOnce(active = signOut != null && !counsel)
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    var me by remember { mutableStateOf<Me?>(null) }
    var applied by remember { mutableStateOf<Workspace?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var asked by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    fun load() = run.run { me = parseMe(teamCall { api.me() }.orSay()) }
    // Read on arriving and on every return to the app: a counsel may have closed or opened a workspace meanwhile.
    var note by remember { mutableStateOf(said) }
    var returns by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (returns++ > 0) note = ""
        load()
        onPauseOrDispose {}
    }
    val m = me
    // `ask_mobile`: asked once on arriving.
    LaunchedEffect(m) { if (m?.person?.askMobile == true && !asked) { asked = true; askMobile() } }

    val mine = m?.own?.takeIf { own != null }?.let { personalCard(it.name, it.listedToday, it.cases) }
    // A junior or clerk in no office is offered both ways in.
    val none = m != null && !counsel && m.workspaces.isEmpty()
    // Signing up with their own Google address only signs them in here again.
    val cards = if (none) offerCards(canOpen = true, canJoin = true, openNote = "Sign up with a different Google address") else listOfNotNull(mine) + m?.workspaces.orEmpty().map { officeCard(it) }
    val page = choiceWords(own = mine != null, none = none)
    fun of(card: WorkCard) = m?.workspaces?.firstOrNull { "office:${it.member}" == card.key }
    val back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    ChoicePage(
        title = page.first,
        say = page.second,
        cards = cards,
        onPress = { card ->
            val w = of(card)
            when {
                card.key == "open" -> register()
                card.key == "join" -> join()
                card.key == "own" -> own?.invoke()
                w == null -> Unit
                // `ask_mobile`: no workspace opens before the mobile is confirmed.
                w.open && m?.person?.askMobile == true -> askMobile()
                w.open -> enter(w)
            }
        },
        onClose = { back?.onBackPressed() },
        links = listOfNotNull(
            ("Try Again" to { load(); Unit }).takeIf { run.error != null },
            ("My Profile" to profile).takeIf { m?.person != null },
            signOut?.let { "Sign Out" to { if (counsel) leaving = true else it() } },
        ),
        onLink = { applied = of(it) },
        notes = listOfNotNull(
            // Not said twice: the card of the workspace carries the same sentence.
            note.takeIf { n -> m?.workspaces?.none { it.say == n } != false },
            m?.say, run.error,
            "You serve in no team at the moment.".takeIf { m != null && counsel && m.workspaces.isEmpty() && m.say.isBlank() },
            "…".takeIf { m == null && run.error == null },
        ),
    )
    applied?.let { w ->
        AlertDialog(
            onDismissRequest = { applied = null },
            title = { Text(w.counsel) },
            text = { Text(w.say.ifBlank { workspaceLine(w) }) },
            confirmButton = {
                if (w.canWithdraw) TextButton({ applied = null; run.run { me = parseMe(teamCall { api.withdraw(w.member) }.orSay()) } }) { Text("Withdraw Application", color = Lex.colors.foreground) }
            },
            dismissButton = { TextButton({ applied = null }) { Text("Close", color = Lex.colors.foreground) } },
            containerColor = Lex.colors.card,
        )
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Sign Out?") },
        confirmButton = { TextButton({ leaving = false; signOut?.invoke() }) { Text("Sign Out", color = Lex.colors.foreground) } },
        dismissButton = { TextButton({ leaving = false }) { Text("Cancel", color = Lex.colors.foreground) } },
        containerColor = Lex.colors.card,
    )
}
