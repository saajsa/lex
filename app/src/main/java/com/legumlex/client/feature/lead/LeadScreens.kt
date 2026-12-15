package com.legumlex.client.feature.lead

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.legumlex.client.BuildConfig
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.AuthRepository
import com.legumlex.client.data.auth.SessionRole
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.feature.consultations.Reply
import com.legumlex.client.feature.consultations.detail.ThreadDaySeparator
import com.legumlex.client.feature.consultations.detail.ThreadComposer
import com.legumlex.client.feature.consultations.detail.ThreadMessage
import com.legumlex.client.feature.consultations.relativeAgo
import com.legumlex.client.feature.more.MenuRow
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.PageHeader
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch
import java.time.LocalDate

/*
 * The app for a lead (owner, 2026-10-20): someone signed in with Google whom
 * the firm has no open account for. The desk, the Agreement Check, their
 * enquiries, and the way to become a client; the client app opens by itself
 * once the firm approves them.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeadHomeScreen(
    onAsk: () -> Unit,
    onAgreementCheck: () -> Unit,
    onEnquiries: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenForm: () -> Unit,
    onBecameClient: () -> Unit,
    /** Advocate? Register As Counsel (REQ-010): its own door, apart from becoming a client. */
    onRegisterCounsel: () -> Unit = {},
) {
    val context = LocalContext.current
    val name by SessionRole.name.collectAsState()
    val status by SessionRole.status.collectAsState()
    val note by SessionRole.reviewNote.collectAsState()
    // The desk opens accounts (Option A): its conversation, with the form beneath; otherwise the form.
    val accountDesk by SessionRole.accountDesk.collectAsState()
    val canRegister by SessionRole.canRegister.collectAsState()
    val openAccount = if (accountDesk) onOpenAccount else onOpenForm
    val first = name.trim().substringBefore(' ')
    val repo = remember(context) { LeadRepository(context) }
    val auth = remember(context) {
        AuthRepository(ApiClient.get(context), TokenStore(context.applicationContext), context.cacheDir)
    }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var enquiries by remember { mutableStateOf<List<LeadEnquiry>?>(null) }

    // Where they stand with the firm, asked on arrival, on every return to the
    // app and on a pull: approved, the client app opens by itself.
    suspend fun refresh() {
        if (auth.leadStanding() == "client") { onBecameClient(); return }
        enquiries = repo.enquiries().getOrNull() ?: enquiries
    }
    LaunchedEffect(Unit) { refresh() }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var firstResume = true
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (firstResume) firstResume = false else scope.launch { refresh() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { scope.launch { refreshing = true; refresh(); refreshing = false } },
        modifier = Modifier.fillMaxSize(),
    ) {
    Column(
        Modifier.fillMaxSize().background(Lex.colors.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeader(eyebrow = "Welcome", title = if (first.isNotBlank()) "Hello, $first" else "Welcome")
        Text(
            "Ask the firm's advocates a question, or have an agreement read. Your enquiries and their replies are kept here.",
            style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground,
        )
        when (status) {
            "awaiting_approval" -> LexCard(title = "We're Checking Your Documents") {
                Text(
                    "Your registration is with the firm. We will write to you when your account opens, and the app will then open it for you. Pull down to check now.",
                    style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground, modifier = Modifier.padding(16.dp),
                )
            }
            "rejected" -> LexCard(title = "Your Registration Needs Changes") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("The firm checked your registration and asks you to correct it:",
                        style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground)
                    if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodyLarge, color = Lex.colors.foreground)
                    Text("Your documents on file are kept; replace only what the firm asks for.",
                        style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    com.legumlex.client.feature.healthchecks.funnel.FunnelPrimaryButton("Fix And Resubmit",
                        modifier = Modifier.fillMaxWidth(), onClick = openAccount)
                    if (accountDesk) TextButton(onClick = onOpenForm, modifier = Modifier.fillMaxWidth()) {
                        Text("Or Use The Form", color = Lex.colors.foreground)
                    }
                }
            }
        }
        // Becoming a client leads the page (owner, 2026-10-24): what it takes,
        // then the one button; the form stays beneath when the desk does it.
        if (status != "awaiting_approval" && status != "rejected" && canRegister) {
            LexCard(title = "Become A Client") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (accountDesk) "Lex Intelligence asks for your documents one at a time and checks them as you go."
                        else "A short form, step by step, with your identity documents.",
                        style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground,
                    )
                    OnboardNeed(Icons.Outlined.CreditCard, "Your PAN Card")
                    OnboardNeed(Icons.Outlined.Badge, "Your Aadhaar, or your passport if you live abroad")
                    OnboardNeed(Icons.Outlined.PhoneAndroid, "Your mobile, for a one-time code")
                    Text("The firm approves every new account; this app then opens as your client app.",
                        style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    com.legumlex.client.feature.healthchecks.funnel.FunnelPrimaryButton("Onboard Now",
                        modifier = Modifier.fillMaxWidth(), onClick = openAccount)
                    if (accountDesk) TextButton(onClick = onOpenForm, modifier = Modifier.fillMaxWidth()) {
                        Text("Or Use The Form", color = Lex.colors.foreground)
                    }
                }
            }
        }
        if (status != "awaiting_approval") TextButton(onClick = onRegisterCounsel, modifier = Modifier.fillMaxWidth()) {
            Text("Advocate? Register As Counsel", color = Lex.colors.foreground)
        }
        Spacer(Modifier.height(4.dp))
        Eyebrow("Ask", modifier = Modifier.padding(start = 4.dp))
        LexCard {
            MenuRow(Icons.Outlined.QuestionAnswer, "Ask The Advocates", "Write your question; the firm's advocates reply here.", onAsk)
            HorizontalDivider(color = Lex.colors.border)
            MenuRow(Icons.Outlined.TaskAlt, "Agreement Check", "Have an agreement read before you sign it.", onAgreementCheck)
        }
        Eyebrow("Yours", modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        LexCard {
            val n = enquiries?.size ?: 0
            MenuRow(Icons.Outlined.Forum, "My Enquiries",
                when (n) { 0 -> "The questions you ask, and the advocates' replies."; 1 -> "One enquiry, and the advocates' replies."; else -> "$n enquiries, and the advocates' replies." },
                onEnquiries)
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}

/** One thing onboarding asks for, on the Become A Client card. */
@Composable
private fun OnboardNeed(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Lex.colors.muted), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Lex.colors.foreground, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
    }
}

@Composable
fun LeadEnquiriesScreen(onOpen: (String) -> Unit, onAsk: () -> Unit) {
    val context = LocalContext.current
    val repo = remember(context) { LeadRepository(context) }
    var list by remember { mutableStateOf<List<LeadEnquiry>?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        repo.enquiries().onSuccess { list = it }.onFailure { error = it.message.orEmpty() }
    }
    Column(Modifier.fillMaxSize().background(Lex.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeader(eyebrow = "Yours", title = "My Enquiries")
        when {
            list == null && error.isBlank() -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
            }
            error.isNotBlank() -> Text(error, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.danger.softText)
            list.orEmpty().isEmpty() -> LexCard {
                Column(Modifier.padding(16.dp)) {
                    Text("No Enquiries Yet", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                    Spacer(Modifier.height(4.dp))
                    Text("A question you ask the advocates is kept here, with their replies.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onAsk) { Text("Ask The Advocates") }
                }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(list.orEmpty(), key = { it.sessionHash }) { e -> EnquiryCard(e, onPay = { com.legumlex.client.feature.finance.PayActivity.open(context, repo.payUrl(e.sessionHash)) }) { onOpen(e.sessionHash) } }
            }
        }
    }
}

@Composable
private fun EnquiryCard(e: LeadEnquiry, onPay: () -> Unit, onClick: () -> Unit) {
    LexCard(onClick = onClick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(if (e.kind != "enquiry") "Agreement Check" else "Enquiry", modifier = Modifier.weight(1f))
                if (e.unread > 0) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Lex.colors.danger.solid))
                    Spacer(Modifier.width(6.dp))
                }
                e.lastActivity?.let { Text(relativeAgo(it), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground) }
            }
            Spacer(Modifier.height(6.dp))
            Text(e.summary.ifBlank { e.title }, style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.label, style = MaterialTheme.typography.labelMedium, color = Lex.colors.foreground, modifier = Modifier.weight(1f))
                if (e.reference.isNotBlank()) Text(e.reference, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
            if (e.kind != "enquiry" && e.action == "pay") {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onPay) { Text("Pay") }
            }
        }
    }
}

@Composable
fun LeadThreadScreen(hash: String) {
    val context = LocalContext.current
    val repo = remember(context) { LeadRepository(context) }
    val scope = rememberCoroutineScope()
    var thread by remember { mutableStateOf<LeadThread?>(null) }
    var error by remember { mutableStateOf("") }
    var composing by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    suspend fun load() { repo.thread(hash).onSuccess { thread = it; error = "" }.onFailure { error = it.message.orEmpty() } }
    LaunchedEffect(hash) { load() }
    LaunchedEffect(thread?.messages?.size) { thread?.messages?.size?.takeIf { it > 0 }?.let { listState.animateScrollToItem(it + 1) } }

    Column(Modifier.fillMaxSize().background(Lex.colors.background).imePadding()) {
        val t = thread
        if (t == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                if (error.isNotBlank()) Text(error, color = Lex.colors.danger.softText)
                else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
            }
            return@Column
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("head") {
                Column {
                    Eyebrow(t.reference.ifBlank { "Enquiry" })
                    Spacer(Modifier.height(6.dp))
                    Text(t.summary.ifBlank { t.title }, style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground)
                    Spacer(Modifier.height(6.dp))
                    Text(listOf(t.label, t.advocate).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                }
            }
            val grouped = linkedMapOf<LocalDate, MutableList<Reply>>()
            t.messages.forEach { r -> r.createdAt?.toLocalDate()?.let { grouped.getOrPut(it) { mutableListOf() }.add(r) } }
            grouped.forEach { (d, msgs) ->
                item("d-$d") { ThreadDaySeparator(d) }
                msgs.forEach { r -> item("m-${r.id}") { ThreadMessage(r) } }
            }
            if (t.messages.isEmpty()) item("empty") {
                Text("Your advocate's reply will appear here. We will also write to you by email.",
                    style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground, modifier = Modifier.padding(top = 24.dp))
            }
        }
        if (t.canReply) {
            ThreadComposer(
                value = composing, onChange = { composing = it }, isSending = sending, canAttach = false,
                onSend = {
                    val msg = composing.trim()
                    if (msg.isNotBlank()) scope.launch {
                        sending = true
                        repo.reply(hash, msg).onSuccess { composing = ""; load() }.onFailure { error = it.message.orEmpty() }
                        sending = false
                    }
                },
            )
        } else {
            Text(t.closedReason ?: "You can reply once your advocate has written.",
                style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, modifier = Modifier.fillMaxWidth().padding(16.dp))
        }
        if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.bodySmall, color = Lex.colors.danger.softText, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

@Composable
fun LeadMoreScreen(onSignOut: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Lex.colors.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeader(eyebrow = "More", title = "Your Account")
        val name by SessionRole.name.collectAsState()
        if (name.isNotBlank()) Text(name, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground)
        LexCard(title = "Appearance") {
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
        com.legumlex.client.tour.TakeATourRow()
        OutlinedButton(
            onClick = { confirm = true }, enabled = !signingOut,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium,
            border = androidx.compose.foundation.BorderStroke(1.dp, Lex.colors.input),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Lex.colors.card, contentColor = Lex.colors.danger.softText),
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (signingOut) "Signing Out…" else "Sign Out", style = MaterialTheme.typography.labelLarge)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Sign Out?") },
            text = { Text("You can sign in again at any time with the same Google account.") },
            confirmButton = { TextButton(onClick = { confirm = false; signingOut = true; onSignOut() }) { Text("Sign Out", color = Lex.colors.danger.softText) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel", color = Lex.colors.foreground) } },
            containerColor = Lex.colors.card,
        )
    }
}
