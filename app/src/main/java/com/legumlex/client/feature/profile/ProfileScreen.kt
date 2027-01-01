package com.legumlex.client.feature.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LegumTextField
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.components.PageHeader
import com.legumlex.client.ui.components.StatusBadge
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.theme.StatusPalette
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ============================================================================
 *  Your Profile — the Mylex profile on a phone: what we hold for you, as we
 *  hold it (name, email and phone are read-only, because they appear on
 *  filings), your verified mobile, and the account facts that answer "is this
 *  really my login".
 * ========================================================================== */

@Composable
fun ProfileScreen(onSwitchWorkspace: (com.legumlex.client.feature.workspace.Mode) -> Unit = {}, onAddCounsel: () -> Unit = {}, onCounselRemoved: (String) -> Unit = {}, onTeams: () -> Unit = {}, onUpgrade: () -> Unit = {}) {
    val vm: ProfileViewModel = viewModel()
    val state by vm.state.collectAsState()
    val verify by vm.verify.collectAsState()
    val note by vm.note.collectAsState()
    val stateEdit by vm.stateEdit.collectAsState()
    val deleteFlow by vm.deleteFlow.collectAsState()

    when (val s = state) {
        ProfileState.Loading -> Box(Modifier.fillMaxSize().background(Lex.colors.background), Alignment.Center) {
            CircularProgressIndicator(color = Lex.colors.foreground, strokeWidth = 2.dp)
        }
        is ProfileState.Failed -> Column(
            Modifier.fillMaxSize().background(Lex.colors.background).padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LexEmpty("Your Profile Could Not Be Loaded", s.message.ifBlank { "Please try again." })
            TextButton(onClick = vm::load) { Text("Try Again", color = Lex.colors.foreground) }
            com.legumlex.client.feature.reports.ReportThis()
        }
        is ProfileState.Ready -> {
            ProfileBody(s.profile, verify, note, vm, onSwitchWorkspace, onAddCounsel, onCounselRemoved, onTeams, onUpgrade)
            if (stateEdit.open) com.legumlex.client.ui.components.WizardDialog(onDismiss = vm::closeState) { StateStep(s.profile.state, stateEdit, vm) }
            if (deleteFlow.open) com.legumlex.client.ui.components.WizardDialog(onDismiss = vm::closeDelete) { DeleteSteps(deleteFlow, vm) }
        }
    }
}

@Composable
private fun ProfileBody(p: Profile, verify: VerifyFlow, note: String?, vm: ProfileViewModel, onSwitchWorkspace: (com.legumlex.client.feature.workspace.Mode) -> Unit, onAddCounsel: () -> Unit, onCounselRemoved: (String) -> Unit, onTeams: () -> Unit, onUpgrade: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Lex.colors.background).verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeader(eyebrow = "Your Account", title = "Your Profile")
        // REQ-177: the counsel's own photo, as those who apply see it.
        val counsel = com.legumlex.client.feature.board.isCounsel(com.legumlex.client.feature.board.BoardHub.access.collectAsState().value)
        if (counsel) {
            com.legumlex.client.feature.team.counsel.MyPhoto(p, onChanged = vm::load)
            com.legumlex.client.feature.team.counsel.ProfileRows(onTeams, onUpgrade)
        }
        com.legumlex.client.push.NotificationsOffRow()
        com.legumlex.client.push.PushNotSetUpNote()
        com.legumlex.client.tour.TakeATourRow()
        // REQ-151: the counsel workspace has no More tab; these rows are its way in.
        com.legumlex.client.feature.reports.ReportRows()

        // The long description sits behind an (i) on the heading row (owner's rule: a long description becomes an information icon).
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Held As On Record", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
            com.legumlex.client.feature.board.InfoTip(HELD_AS_ON_RECORD, label = "About Held As On Record")
        }

        LexCard(title = "Your Details") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Photo", style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Lex.colors.muted)
                        .border(1.dp, Lex.colors.border, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(p.initials, style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground)
                    p.avatarUrl?.let {
                        coil.compose.AsyncImage(model = it, contentDescription = "Your photo",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape))
                    }
                }
            }
            HorizontalDivider(color = Lex.colors.border)
            KeyValueRow("Full Name", p.name.ifBlank { "Not Recorded" }, trailing = { Locked() })
            HorizontalDivider(color = Lex.colors.border)
            KeyValueRow("Email Address", p.email ?: "Not Recorded", trailing = {
                if (p.emailVerified) VerifiedMark() else Locked()
            })
            HorizontalDivider(color = Lex.colors.border)
            KeyValueRow("State", p.state ?: "Not Recorded", trailing = { TextButton(onClick = vm::openState) { Text(if (p.state == null) "Add" else "Change", color = Lex.colors.foreground) } })
            p.position?.let {
                HorizontalDivider(color = Lex.colors.border)
                KeyValueRow("Position", it)
            }
        }

        MobileCard(p.mobile, verify, note, vm)

        // Appearance: the portal's Dark Mode switch, with the phone's own setting as the default.
        LexCard(title = "Appearance") {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val choice by com.legumlex.client.ui.theme.ThemePrefs.choice.collectAsState()
            Column(Modifier.padding(16.dp)) {
                com.legumlex.client.ui.components.SegmentedToggle(
                    options = com.legumlex.client.ui.theme.ThemeChoice.entries.map { it to it.label },
                    selected = choice,
                    onSelect = { com.legumlex.client.ui.theme.ThemePrefs.set(ctx, it) },
                )
                Spacer(Modifier.height(8.dp))
                Text("Kept on this phone.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
        }

        com.legumlex.client.feature.workspace.WorkspaceCard(onSwitch = onSwitchWorkspace, onAdd = onAddCounsel, onRemoved = onCounselRemoved)

        LexCard(title = "Account") {
            val rows = listOfNotNull(
                p.company?.let { "Client Account" to it },
                "Your Role" to p.role,
                "Client Since" to stamp(p.clientSince),
                "You Joined" to stamp(p.joined),
                "Last Sign-In" to (p.lastLogin?.let { stamp(it, true) } ?: "Not recorded yet"),
                p.passwordChanged?.let { "Password Last Changed" to stamp(it) },
            )
            rows.forEachIndexed { i, (k, v) ->
                if (i > 0) HorizontalDivider(color = Lex.colors.border)
                KeyValueRow(k, v)
            }
        }

        if (p.permissions.isNotEmpty()) {
            LexCard(title = "What You Can Reach") {
                Column(Modifier.padding(16.dp)) {
                    Text("The parts of the portal and this app your account includes.",
                        style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    Spacer(Modifier.height(10.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.permissions.forEach { StatusBadge(it, Lex.colors.neutral) }
                    }
                }
            }
        }
        DeleteAccountRow(vm)
        Spacer(Modifier.height(4.dp))
    }
}

/** REQ-123.6: a quiet row at the bottom; once a request is open, its date and Cancel Request. */
@Composable
private fun DeleteAccountRow(vm: ProfileViewModel) {
    val req by vm.deletion.collectAsState()
    val r = req
    if (r == null) {
        TextButton(onClick = vm::openDelete, modifier = Modifier.fillMaxWidth()) { Text("Delete Account", color = Lex.colors.mutedForeground) }
    } else {
        LexCard(title = "Delete Account") {
            KeyValueRow("Status", deletionLine(r))
            Column(Modifier.padding(16.dp)) {
                Text(if (r.canCancel) "A person reviews the request. Nothing is deleted until then." else "The request is being handled and can no longer be cancelled.",
                    style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                if (r.canCancel) TextButton(onClick = vm::cancelDeletion) { Text("Cancel Request", color = Lex.colors.foreground) }
            }
        }
    }
}

@Composable
private fun DeleteSteps(f: DeletionFlow, vm: ProfileViewModel) {
    var step by remember { mutableStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    val days by vm.slaDays.collectAsState()
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    com.legumlex.client.ui.components.WizardFrame(
        title = "Delete Account", steps = listOf("What Happens", "Confirm"), step = step,
        ready = step == 0 || deleteConfirmed(typed), saving = f.busy,
        saveLabel = "Request Deletion", savingLabel = "Requesting…", error = f.error,
        onClose = vm::closeDelete, onStep = { step = it }, onSave = { vm.requestDeletion(reason) },
    ) {
        if (step == 0) {
            com.legumlex.client.ui.components.WizardHeading("What happens to your account",
                "We delete your account and the personal data we hold for you. The law makes us keep your invoices and tax records, so those stay.")
            Text("A person reviews your request within $days days. Nothing is deleted until then, and you can cancel the request before it is approved.",
                style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground)
            TextButton(onClick = { uri.openUri(DELETION_HELP_URL) }) { Text("How Deletion Works", color = Lex.colors.foreground) }
        } else {
            com.legumlex.client.ui.components.WizardHeading("Confirm your request", "Type DELETE to confirm. A reason is optional.")
            com.legumlex.client.ui.components.WizardTextField("Type DELETE", typed, { typed = it }, enabled = !f.busy)
            Spacer(Modifier.height(8.dp))
            com.legumlex.client.ui.components.WizardTextField("Reason (Optional)", reason, { reason = it.take(1000) }, enabled = !f.busy, lines = 3)
        }
    }
}

/**
 * The one mobile number on record: what sign-in codes and case updates go to
 * once verified. Verifying is the contact's own act — a code to the number
 * proves it is theirs — and a different number verified replaces the record.
 */
@Composable
private fun MobileCard(m: Mobile, v: VerifyFlow, note: String?, vm: ProfileViewModel) {
    // Removing the number ends sign-in by code: a contact who signs in no
    // other way would be locked out, so it is confirmed first.
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove This Number?") },
            text = {
                Text("You will no longer be able to sign in with a code to ${m.number.orEmpty().ifBlank { "this number" }}, " +
                    "and case updates on WhatsApp and SMS will stop. The number remains on your record. Make sure you can sign in with Google or a password first.")
            },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; vm.removeNumber() }) {
                    Text("Remove Number", color = Lex.colors.danger.softText)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("Keep It", color = Lex.colors.foreground) }
            },
            containerColor = Lex.colors.card,
        )
    }
    // Linked to the person's other account: its number serves this one too, and is not verified here.
    if (m.sharedWith != null) {
        LexCard(title = "Mobile Number", trailing = { StatusBadge("Shared With Your Other Account", Lex.colors.info) }) {
            m.number?.let {
                KeyValueRow("Number", it)
                HorizontalDivider(color = Lex.colors.border)
            }
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Your case updates for this account come to the mobile number of your account ${m.sharedWith}." +
                        if (m.number != null) " A sign-in code to it opens that account." else " They start once that number is verified.",
                    style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground,
                )
                Spacer(Modifier.height(8.dp))
                Text("To use a different number for this account, please ask the firm.",
                    style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
        }
        return
    }
    LexCard(title = "Mobile Number", trailing = {
        if (m.verified) VerifiedMark() else StatusBadge("Not Verified", Lex.colors.neutral)
    }) {
        note?.let {
            val isError by vm.noteIsError.collectAsState()
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { Notice(null, it, if (isError) Lex.colors.danger else Lex.colors.success) }
        }
        if (!v.open) {
            if (m.verified) {
                KeyValueRow("Number", m.number.orEmpty())
                HorizontalDivider(color = Lex.colors.border)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Case Updates On WhatsApp", style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
                        Text("Hearing dates, orders and notices, by WhatsApp or SMS.",
                            style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    }
                    Switch(
                        checked = m.updates, onCheckedChange = vm::setUpdates,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Lex.colors.primaryForeground, checkedTrackColor = Lex.colors.primary,
                            uncheckedThumbColor = Lex.colors.faint, uncheckedTrackColor = Lex.colors.muted,
                            uncheckedBorderColor = Lex.colors.input,
                        ),
                    )
                }
                HorizontalDivider(color = Lex.colors.border)
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    if (m.available) TextButton(onClick = vm::openVerify) { Text("Change Number", color = Lex.colors.foreground) }
                    TextButton(onClick = { confirmRemove = true }) { Text("Remove", color = Lex.colors.danger.softText) }
                }
            } else {
                m.number?.let {
                    KeyValueRow("Number", it)
                    HorizontalDivider(color = Lex.colors.border)
                }
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (m.number != null) "The number on your record. Verify it to sign in with a code instead of a password and to receive case updates on WhatsApp."
                        else "A verified number lets you sign in with a code instead of a password, and brings case updates on WhatsApp.",
                        style = MaterialTheme.typography.bodyMedium, color = Lex.colors.secondaryForeground,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (m.available) {
                        LegumPrimaryButton(text = if (m.number != null) "Verify Number" else "Verify A Number", onClick = vm::openVerify, leadingIcon = Icons.Outlined.Smartphone)
                    } else {
                        Text(mobileUnavailableLine(m),
                            style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    }
                }
            }
        }

        // Verifying a number: the app's wizard, full screen (owner, 2026-10-24).
        if (v.open) com.legumlex.client.ui.components.WizardDialog(onDismiss = vm::closeVerify) { VerifySteps(v, vm) }
    }
}

@Composable
private fun VerifySteps(v: VerifyFlow, vm: ProfileViewModel) {
    var code by remember(v.ref) { mutableStateOf("") }
    val step = if (v.ref == null) 0 else 1
    com.legumlex.client.ui.components.WizardFrame(
        title = "Verify Mobile",
        steps = listOf("Number", "Code"),
        step = step,
        ready = if (step == 0) v.number.isNotBlank() else code.length == 6,
        saving = v.busy,
        saveLabel = "Verify",
        savingLabel = if (step == 0) "Sending…" else "Verifying…",
        nextLabel = "Send Code",
        error = v.error,
        onClose = vm::closeVerify,
        onStep = { if (it == 0) vm.changeNumber() },
        onSave = { vm.submitCode(code) },
        onNext = if (step == 0) vm::sendCode else null,
    ) {
        v.info?.let { Notice(null, it, Lex.colors.success); Spacer(Modifier.height(16.dp)) }
        if (step == 0) {
            com.legumlex.client.ui.components.WizardHeading("Your mobile number",
                "A different number replaces the one on your record once verified. The code comes on WhatsApp, or by SMS.")
            com.legumlex.client.ui.components.WizardTextField(
                "Mobile Number", v.number, vm::onNumber, enabled = !v.busy,
                keyboardType = KeyboardType.Phone, placeholder = "10-digit mobile number",
            )
        } else {
            com.legumlex.client.ui.components.WizardHeading("The code", "A code has been sent by WhatsApp to ${v.sentTo}. Please enter the 6 digits.")
            com.legumlex.client.ui.components.WizardTextField(
                "6-Digit Code", code,
                {
                    code = it.filter(Char::isDigit).take(6)
                    if (code.length == 6 && !v.busy) vm.submitCode(code)
                },
                enabled = !v.busy, keyboardType = KeyboardType.NumberPassword,
            )
            Spacer(Modifier.height(8.dp))
            if (v.canSms) TextButton(onClick = vm::sendBySms) { Text("Send By SMS Instead", color = Lex.colors.foreground) }
            TextButton(onClick = vm::sendCode, enabled = v.resendIn == 0 && !v.busy) {
                Text(
                    if (v.resendIn > 0) "Send A New Code In %d:%02d".format(v.resendIn / 60, v.resendIn % 60) else "Send A New Code",
                    color = if (v.resendIn == 0) Lex.colors.foreground else Lex.colors.faint,
                )
            }
        }
    }
}

/** kt-alert, light: a tinted box with an icon, an optional bold lead, the text. */
@Composable
private fun Notice(title: String?, body: String, palette: StatusPalette) {
    Surface(color = palette.softBg, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, null, tint = palette.softText, modifier = Modifier.size(18.dp).padding(top = 1.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                title?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = palette.softText) }
                Text(body, style = MaterialTheme.typography.bodySmall, color = palette.softText)
            }
        }
    }
}

@Composable
private fun Locked() = Icon(Icons.Outlined.Lock, "Held as on record", tint = Lex.colors.faint, modifier = Modifier.size(16.dp))

private fun stamp(raw: String?, withTime: Boolean = false): String {
    raw ?: return "Not Recorded"
    return runCatching {
        val t = LocalDateTime.parse(raw.replace(' ', 'T'))
        t.format(DateTimeFormatter.ofPattern(if (withTime) "d MMM yyyy, h:mm a" else "d MMM yyyy", Locale.ENGLISH))
    }.getOrDefault(raw)
}

/** What the Held As On Record (i) says. */
internal const val HELD_AS_ON_RECORD = "Your name and email address appear on filings and on service of notice, so they are held as we have them. To correct one, write to us and we will update the record for you. Your mobile number is changed by verifying a new one below."

/** Verified is a green check mark and nothing else; screen readers still hear "Verified". */
@Composable
internal fun VerifiedMark(modifier: Modifier = Modifier) {
    Icon(
        androidx.compose.material.icons.Icons.Filled.CheckCircle, contentDescription = "Verified", tint = Lex.colors.success.solid,
        modifier = modifier.size(22.dp),
    )
}

@Composable
private fun StateStep(current: String?, e: StateFlow2, vm: ProfileViewModel) {
    var pick by remember { mutableStateOf(current.orEmpty()) }
    com.legumlex.client.ui.components.WizardFrame(
        title = "Your State", steps = listOf("State"), step = 0, ready = pick.isNotBlank(), saving = e.busy,
        saveLabel = "Save", error = e.error, onClose = vm::closeState, onStep = {}, onSave = { vm.saveState(pick) },
    ) {
        com.legumlex.client.ui.components.WizardHeading("Where you are based", "Your State decides the GST on your invoice.")
        com.legumlex.client.ui.components.WizardDropdown("State", INDIAN_STATES.map { it to it }, pick, placeholder = "Select your State") { pick = it }
    }
}
