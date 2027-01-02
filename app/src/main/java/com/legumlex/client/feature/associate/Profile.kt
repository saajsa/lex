package com.legumlex.client.feature.associate

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.AssocProfile
import com.legumlex.client.data.team.Code
import com.legumlex.client.data.team.Me
import com.legumlex.client.data.team.TeamError
import com.legumlex.client.data.team.parseAssocProfile
import com.legumlex.client.data.team.parseCode
import com.legumlex.client.data.team.parseDeletion
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LexCard
import kotlinx.coroutines.delay

/** Mock 34: theirs to keep and change; the teams, the record of service and the ways out. */
@Composable
fun AssocProfileScreen(head: @Composable () -> Unit, details: () -> Unit, resign: (Int) -> Unit, anotherRole: (Int) -> Unit, delete: () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    var me by remember { mutableStateOf<Me?>(null) }
    var p by remember { mutableStateOf<AssocProfile?>(null) }
    var noProfile by remember { mutableStateOf(false) }
    var stamp by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        run.run {
            me = parseMe(teamCall { api.me() }.orSay())
            val r = teamCall { api.profile() }
            if ((r.exceptionOrNull() as? TeamError)?.code == "no_profile") noProfile = true else p = parseAssocProfile(r.orSay())
        }
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) run.run { p = parseAssocProfile(teamCall { api.profilePhoto(filePart(context, uri)) }.orSay()); stamp++ }
    }
    val person = p?.photo?.person?.takeIf { p?.photo?.onFile == true }
    val photo = rememberPhoto(person?.let { "photo:$it:$stamp" }) { api.myFile("photo", person!!) }
    Page(head) {
        Refusal(run.error)
        val x = p
        val m = me
        if (x == null) { if (noProfile) Says("Your profile begins with your first application.") else if (run.error == null) Says("…") }
        else {
            val role = m?.workspaces?.firstOrNull { it.open }?.roleName.orEmpty()
            PersonCard("Your Profile", x.name, role, x.about.city, photo) {
                PhotoPill("Change Photo", { upload.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !run.busy)
            }
            PickRow(Icons.Outlined.Description, "Profile And CV", "Bar details, courts, languages", onClick = details)
        }
        m?.workspaces?.forEach { w ->
            if (w.canAnotherRole || w.canResign || w.canResignation) {
                Section("Team Of ${w.counsel}")
                if (w.canAnotherRole) AssocSecondary("Apply For Another Role", { anotherRole(w.member) })
                if (w.canResignation) AssocSecondary("Your Resignation", { resign(w.member) })
                else if (w.canResign) AssocSecondary("Resign From Team", { resign(w.member) })
            }
        }
        if (!m?.service.isNullOrEmpty()) {
            Section("Your Record Of Service")
            m!!.service.forEach { s -> com.legumlex.client.feature.team.counsel.EdgeRow(com.legumlex.client.feature.team.counsel.TeamGrey, "Team Of ${s.counsel}", "${s.roleName}\n${monthWords(s.from)} to ${monthWords(s.to)}") }
            Says("Only you and our office see this.")
        }
        m?.person?.let { AssocSecondary("Delete My Account", delete) }
    }
}

/** Mock 40: the mobile changed by a code; bar details only read; the short profile and the CV theirs to change. */
@Composable
fun AssocDetails(head: @Composable () -> Unit, askMobile: Boolean, readCv: (person: Int, name: String) -> Unit, done: () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    var p by remember { mutableStateOf<AssocProfile?>(null) }
    var state by rememberSaveable { mutableStateOf<String?>(null) }
    var changing by rememberSaveable { mutableStateOf(askMobile) }
    var mobile by rememberSaveable { mutableStateOf("") }
    var typed by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf<Code?>(null) }
    var said by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(0) }
    var reading by remember { mutableStateOf(false) }
    fun load() = run.run { p = parseAssocProfile(teamCall { api.profile() }.orSay()).also { if (mobile.isEmpty()) mobile = it.mobile; reading = it.cv.reading == "reading" } }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(reading) {
        if (!reading) return@LaunchedEffect
        repeat(90) {
            delay(2000)
            val d = teamCall { api.reading() }.getOrNull() ?: return@repeat
            if ((d["cv"] as? Map<*, *>)?.get("state") != "reading") { reading = false; load(); return@LaunchedEffect }
        }
    }

    suspend fun step(call: suspend () -> Map<String, Any?>): Map<String, Any?> {
        val r = teamCall(call)
        (r.exceptionOrNull() as? TeamError)?.state?.let { state = it }
        val d = r.orSay()
        (d["state"] as? String)?.let { state = it }
        return d
    }
    /** The mobile's answer: the number is changed (the profile, and a new token), or a code was asked for. */
    suspend fun take(d: Map<String, Any?>) {
        AssocSession.keep(context, d)
        said = d["message"] as? String ?: ""
        val c = parseCode(d["code"])
        if (c != null) { code = c; sent++; typed = "" }
        else { code = null; changing = false; Toast.makeText(context, said.ifBlank { "Saved" }, Toast.LENGTH_LONG).show(); if (askMobile) done() else load() }
    }
    fun send() = run.run { take(step { api.profileMobile(mobile.trim(), state) }) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run.run { p = parseAssocProfile(teamCall { api.profileCv(filePart(context, uri)) }.orSay()); reading = p?.cv?.reading == "reading" }
    }
    BackHandler(changing && !askMobile) { changing = false; code = null }

    Page(head) {
        val x = p
        if (x == null) { Refusal(run.error); if (run.error == null) Says("…") else AssocSecondary("Try Again", { load() }); return@Page }
        if (changing) {
            Title(if (code == null) "Your Mobile" else "Enter Your Code")
            if (code == null) {
                Says("You can sign in with this number too.")
                AssocField("Mobile", mobile, { mobile = it }, keyboardType = KeyboardType.Phone)
                Refusal(run.error)
                AssocPrimary("Send Me A Code", { send() }, enabled = !run.busy && mobile.isNotBlank())
                AssocSecondary("Back", { if (askMobile) done() else changing = false })
            } else CodeEntry(said, code, sent, typed, { typed = it }, run,
                onVerify = { run.run { take(step { api.mobileStep("verify", state, typed) }) } },
                onSms = { run.run { take(step { api.mobileStep("sms", state, null) }) } },
                onNew = { send() }, onBack = { code = null },
                withoutIt = { run.run { take(step { api.mobileStep("later", state, null) }) } }.takeIf { mayGoWithout(askMobile, code) })
            return@Page
        }
        Section("Sign In")
        LexCard {
            KeyValueRow("Mobile", x.mobile.let { if (it.isBlank()) "Not Added" else groupedMobile(it) } + if (x.mobile.isNotBlank() && x.mobileConfirmed) ", Confirmed" else "")
            KeyValueRow("Email", x.email)
        }
        AssocSecondary("Change My Mobile", { changing = true })
        x.bar?.takeIf { it.council.isNotBlank() || it.number.isNotBlank() }?.let {
            Section("Bar Details, As Disclosed")
            LexCard { KeyValueRow("State Bar Council", it.council); KeyValueRow("Enrolment Number", it.number) }
        }
        Section("About You")
        x.cv.person?.takeIf { x.cv.onFile }?.let { id -> AssocSecondary("Read My CV", { readCv(id, x.name) }) }
        PickRow(Icons.Outlined.Description, if (x.cv.onFile) "Your CV" else "Add Your CV", if (reading) "Reading" else "Tap to replace".takeIf { x.cv.onFile } ?: "PDF, up to 8 MB", enabled = !run.busy) {
            pick.launch(arrayOf("application/pdf"))
        }
        if (x.cv.canRemove) AssocSecondary("Remove The CV", { run.run { p = parseAssocProfile(teamCall { api.profileCvAway() }.orSay()) } }, enabled = !run.busy)
        if (x.photo.canRemove) AssocSecondary("Remove The Photo", { run.run { p = parseAssocProfile(teamCall { api.profilePhotoAway() }.orSay()); Photos.clear() } }, enabled = !run.busy)
        AboutForm(x.about, run.busy, run.error, "Save") { fields ->
            run.run { p = parseAssocProfile(teamCall { api.profileAbout(fields) }.orSay()); Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show() }
        }
        Says("To correct your name or bar details, please write to us.")
    }
}

/** Mock 41: a request to our office; somebody who still serves resigns first. Nothing is deleted by the request. */
@Composable
fun AssocDelete(head: @Composable () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    var d by remember { mutableStateOf<com.legumlex.client.data.team.Deletion?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    fun load() = run.run { d = parseDeletion(teamCall { api.deletion() }.orSay()) }
    LaunchedEffect(Unit) { load() }
    Page(head) {
        Title("Delete My Account")
        Says("Our office deletes your name, number, card, photo and CV. The dates of your service stay without your name.")
        val x = d
        if (x != null) {
            if (x.say.isNotBlank()) Note("", x.say, gold = x.serving)
            if (x.askedAt == null) {
                AssocField("A Few Words, If You Wish", reason, { reason = it.take(500) }, lines = 3)
                Refusal(run.error)
                AssocPrimary("Ask Our Office", { run.run { teamCall { api.askDeletion(reason) }.orSay(); d = parseDeletion(teamCall { api.deletion() }.orSay()) } }, enabled = !run.busy)
            } else {
                Note("Our Office Has Your Request", "Asked on ${dayWords(x.askedAt)}.")
                Refusal(run.error)
                AssocSecondary("Take Back My Request", { run.run { teamCall { api.cancelDeletion() }.orSay(); d = parseDeletion(teamCall { api.deletion() }.orSay()) } }, enabled = !run.busy)
            }
        } else Refusal(run.error)
    }
}
