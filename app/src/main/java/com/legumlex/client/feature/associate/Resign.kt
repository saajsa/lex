package com.legumlex.client.feature.associate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.LeaveHearing
import com.legumlex.client.data.team.LeaveState
import com.legumlex.client.data.team.parseLeave
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.teamCall
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Mocks 35 to 38: what it means, the last day and a few words, check and give; then how it stands. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssocResign(member: Int, exit: () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    var l by remember { mutableStateOf<LeaveState?>(null) }
    var step by rememberSaveable { mutableStateOf(1) }
    var day by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var hearings by remember { mutableStateOf<List<LeaveHearing>>(emptyList()) }
    // The leave answer names the counsel only; their photo is found by the membership.
    var counselId by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { teamCall { api.me() }.onSuccess { d -> counselId = parseMe(d).workspaces.firstOrNull { it.member == member && it.photo }?.clientId } }
    val photo = rememberPhoto(counselId?.let { "counsel:$it" }) { api.counselPhoto(counselId!!) }
    fun load() = run.run { l = parseLeave(teamCall { api.leave(member) }.orSay()) }
    LaunchedEffect(Unit) { load() }
    fun act(s: String, fields: Map<String, String>) = run.run {
        l = parseLeave(teamCall { if (s == "take_back") api.takeBack(member) else api.leaveStep(member, s, fields) }.orSay())
        step = 1
    }
    val x = l
    val standing = x != null && x.state != "none"
    val back: () -> Unit = { if (!standing && step > 1) step-- else exit() }
    BackHandler(onBack = back)
    val counsel = x?.counsel.orEmpty()
    Page(head = { TopHead(if (standing) "Your Resignation" else "Resign From Team", counsel, photo, onBack = back) }) {
        if (x == null) { Refusal(run.error); if (run.error != null) AssocSecondary("Try Again", { load() }); return@Page }
        if (standing) {
            x.lastDay?.let { Title(shortDay(it), "Last Day") }
            // The server's sentence says it all (and the time in words; `hidden_until` is a raw stamp): no title of ours over it.
            Note("", x.say, gold = x.state == "later_asked")
            Refusal(run.error)
            if (x.canAnswer) {
                AssocPrimary("Agree To ${dayWords(x.laterDay)}", { act("agree", mapOf("last_day" to x.lastDay.orEmpty(), "later_day" to x.laterDay.orEmpty())) }, enabled = !run.busy)
                AssocSecondary("Keep ${dayWords(x.lastDay)}", { act("keep", mapOf("last_day" to x.lastDay.orEmpty(), "later_day" to x.laterDay.orEmpty())) }, enabled = !run.busy)
            }
            if (x.canTakeBack) AssocSecondary("Take Back My Resignation", { act("take_back", emptyMap()) }, enabled = !run.busy)
            return@Page
        }
        if (!x.canGive) { Says(x.say); Refusal(run.error); return@Page }
        Dashes(step, 3)
        when (step) {
            1 -> {
                Title("Resign From The Team")
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Avatar(photo, counsel, 88.dp); Text(counsel, color = com.legumlex.client.ui.theme.Lex.colors.foreground)
                }
                Says("You name your last day, and $counsel is asked to accept. Until that day your work goes on as before.")
                Note("24 Hours To Think It Over", "Only you see your resignation for 24 hours, and you can take it back.")
                Says("What you saw in the workspace stays confidential, always.")
                AssocPrimary("Continue", { if (day.isEmpty()) day = x.firstDay.orEmpty(); step = 2 })
                AssocSecondary("Back", exit)
            }
            2 -> {
                Title("Your Last Day")
                Says("Leave time to hand over what you work on.")
                AssocField("Last Day", if (day.isBlank()) "" else shortDay(day), placeholder = "Choose The Day", onClick = { picking = true })
                AssocField("A Few Words, If You Wish", note, { note = it.take(500) }, lines = 4)
                Refusal(run.error)
                AssocPrimary("Continue", { run.run { hearings = parseLeave(teamCall { api.leave(member, day) }.orSay()).hearings.orEmpty(); step = 3 } }, enabled = !run.busy && day.isNotBlank())
                AssocSecondary("Back", back)
            }
            else -> {
                Title(shortDay(day), "Last Day")
                if (note.isNotBlank()) com.legumlex.client.feature.team.counsel.EdgeRow(com.legumlex.client.feature.team.counsel.TeamGold, "", note)
                Section("Hearings Until Then", hearings.size)
                hearings.forEach { h -> com.legumlex.client.feature.team.counsel.HearingCard(h.title, listOf(h.caseNo, h.court).filter { it.isNotBlank() }.joinToString(" · "), h.date) }
                Says("What you saw in the workspace stays confidential.")
                Refusal(run.error)
                AssocPrimary("Give My Resignation", { act("give", mapOf("day" to day, "note" to note)) }, enabled = !run.busy)
                AssocSecondary("Back", back)
            }
        }
    }
    if (picking && x != null) {
        fun ms(s: String?) = s?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() }
        val first = ms(x.firstDay)
        val last = ms(x.latestDay)
        val ps = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = ms(day) ?: first,
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = (first == null || utcTimeMillis >= first) && (last == null || utcTimeMillis <= last)
            },
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton({ ps.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }; picking = false }) { Text("Choose") } },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } },
        ) { androidx.compose.material3.DatePicker(state = ps) }
    }
}
