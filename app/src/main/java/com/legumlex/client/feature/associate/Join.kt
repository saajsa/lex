package com.legumlex.client.feature.associate

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.legumlex.client.BuildConfig
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.JoinView
import com.legumlex.client.data.team.TeamError
import com.legumlex.client.data.team.parseCode
import com.legumlex.client.data.team.parseJoin
import com.legumlex.client.data.team.parseProfile
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.feature.auth.requestGoogleIdToken
import com.legumlex.client.feature.auth.requireActivity
import com.legumlex.client.feature.board.int
import com.legumlex.client.feature.board.list
import com.legumlex.client.feature.board.map
import com.legumlex.client.feature.board.str
import com.legumlex.client.ui.components.DigitBoxes
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.WizardChoice
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** A photo from the camera or the gallery, or a PDF: the camera writes into the app's private cache, which goes at sign-out. */
@Composable
fun rememberPickers(onPicked: (Uri) -> Unit): Triple<() -> Unit, () -> Unit, () -> Unit> {
    val context = LocalContext.current
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPicked) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(onPicked) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) shot?.let { onPicked(Uri.parse(it)) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) shot?.let { camera.launch(Uri.parse(it)) }
        else android.widget.Toast.makeText(context, "The camera is not allowed. Choose from the gallery, or allow it in Settings.", android.widget.Toast.LENGTH_LONG).show()
    }
    return Triple(
        {
            val f = File(context.cacheDir, "docs").apply { mkdirs() }.let { File(it, "join_photo.jpg") }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            shot = uri.toString()
            // CAMERA is declared in the manifest (the Digital Office), so it must be granted before the system camera is asked.
            ask.launch(android.Manifest.permission.CAMERA)
        },
        { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        { pdf.launch(arrayOf("application/pdf")) },
    )
}


/** Applying from a join link (mocks 19 to 31): the step, and the steps drawn as dashes, are the server's. */
@Composable
fun AssocJoin(key: String, exit: () -> Unit, signIn: () -> Unit, withAccount: () -> Unit, profile: () -> Unit, workspaces: () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<JoinView?>(null) }
    var state by rememberSaveable { mutableStateOf<String?>(null) }
    var over by remember { mutableStateOf<String?>(null) }
    var said by remember { mutableStateOf("") }
    var smsTick by remember { mutableStateOf(0) }

    /** One answer of the flow: the state kept, a new token kept, the screen replaced. */
    suspend fun take(r: Result<Map<String, Any?>>) {
        val err = r.exceptionOrNull() as? TeamError
        err?.state?.let { state = it }
        if (err != null && (err.code == "link_over" || err.http == 404)) { over = err.say; return }
        // Another step is open on the server: show that one, with its sentence.
        if (err?.code == "step") {
            val d = teamCall { api.join(key, state) }.orSay()
            (d["state"] as? String)?.let { state = it }; view = parseJoin(d); said = err.say
            return
        }
        val d = r.orSay()
        (d["state"] as? String)?.let { state = it }
        AssocSession.keep(context, d)
        view = parseJoin(d); said = view!!.message; smsTick++
    }
    fun open() = run.run { take(teamCall { api.join(key, state) }) }
    fun send(step: String, fields: Map<String, String>) = run.run {
        take(teamCall { api.joinStep(key, step, fields + listOfNotNull(state?.let { "state" to it })) })
    }
    fun upload(step: String, uri: Uri) = run.run {
        val part: MultipartBody.Part = filePart(context, uri)
        val fields = state?.let { mapOf("state" to it.toRequestBody(null)) }.orEmpty()
        // The camera's shot is only a way to the server: it goes whether or not it arrived.
        try { take(teamCall { api.joinUpload(key, step, fields, part) }) } finally { File(context.cacheDir, "docs/join_photo.jpg").delete() }
    }
    LaunchedEffect(key) { open() }

    // The reading of the card or the CV runs on the server: asked every 2 seconds, at most 90 times, then the step is read again.
    val reading = view?.let { (it.step == "details" && it.form["card"] == "reading") || (it.step == "about" && it.form["reading"] == "reading") || (it.form["reading"] == true) } == true
    LaunchedEffect(reading, view?.step) {
        if (!reading) return@LaunchedEffect
        repeat(90) {
            delay(2000)
            val d = teamCall { api.reading() }.getOrNull() ?: return@repeat
            if (d["card"].map()["state"] != "reading" && d["cv"].map()["state"] != "reading") { open(); return@LaunchedEffect }
        }
    }

    over?.let { msg ->
        Page {
            Title("This Link No Longer Works")
            Says(msg.ifBlank { "Ask the counsel who gave it to you for a new one." })
            AssocSecondary("Sign In", signIn)
        }
        return
    }
    val v = view
    if (v == null) {
        if (run.error == null) Spinner() else Page { Title("Join A Team"); Refusal(run.error); AssocPrimary("Try Again", { open() }); AssocSecondary("Back", exit) }
        return
    }
    val index = v.steps.indexOf(v.step)
    val back = { if (index > 0) send("back", mapOf("to" to v.steps[index - 1])) else exit() }
    BackHandler(onBack = { if (v.step in END) exit() else back() })
    val counselPhoto = rememberPhoto("counsel:${v.holderId}".takeIf { v.holderPhoto }) { api.counselPhoto(v.holderId, key) }
    val myPhoto = rememberPhoto(v.personId?.takeIf { v.personPhoto }?.let { "photo:$it:$smsTick" }) { api.myFile("photo", v.personId!!) }

    Page(head = if (v.step == "role") null else ({
        TopHead("Joining", "Team Of ${v.holderName}", myPhoto ?: counselPhoto, onBack = if (v.step in END) null else back)
    })) {
        if (v.step !in END && v.step != "role" && v.step != "counsel") { Dashes(v.number, v.steps.size); Says("Step ${v.number} Of ${v.steps.size}") }
        val f = v.form
        when (v.step) {
            "role" -> {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(counselPhoto, v.holderName, 88.dp) }
                Says("Join The Team Of", centred = true)
                Title(v.holderName, centred = true)
                Section("Your Role")
                var pick by rememberSaveable { mutableStateOf(v.role) }
                f["roles"].list().forEach { r -> WizardChoice(r["name"].str(), pick == r["role"], r["say"].str()) { pick = r["role"].str() } }
                Refusal(run.error)
                AssocPrimary("Continue", { send("role", mapOf("role" to pick)) }, enabled = !run.busy && pick.isNotBlank())
                if (v.withCounselAccount) Says("") else Link("Have a Counsel account?", "Sign In With It", withAccount)
            }
            "email" -> {
                var email by rememberSaveable { mutableStateOf("") }
                Title("Your Email")
                Says("We send a code to it. You sign in with it later, so use your own.")
                AssocField("Email", email, { email = it }, keyboardType = KeyboardType.Email)
                Refusal(run.error)
                AssocPrimary("Send Me A Code", { send("code", mapOf("email" to email.trim())) }, enabled = !run.busy && email.isNotBlank())
                AssocSecondary("Continue With Google", {
                    scope.launch {
                        requestGoogleIdToken(context, context.requireActivity(), f["google_client_id"].str().ifBlank { BuildConfig.GOOGLE_WEB_CLIENT_ID },
                            onToken = { t -> send("google", mapOf("id_token" to t)) }, onError = { said = it }, onCancel = {})
                    }
                }, enabled = !run.busy)
                Says(said)
                Link("Have a Counsel account?", "Sign In With It", withAccount)
            }
            "code" -> {
                var code by rememberSaveable { mutableStateOf("") }
                Title("Enter Your Code")
                Says(said.ifBlank { "A code is on its way to ${f["email"].str()}." })
                DigitBoxes(code, 6, { code = it }, enabled = !run.busy)
                Refusal(run.error)
                AssocPrimary("Continue", { send("verify", mapOf("code" to code)) }, enabled = !run.busy && code.length == 6)
                AssocSecondary("Send A New Code", { send("code", mapOf("email" to f["email"].str())) }, enabled = !run.busy)
            }
            "photo" -> {
                val (camera, gallery, _) = rememberPickers { upload("photo", it) }
                Title("Your Photo")
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(myPhoto, v.personName, 120.dp) }
                Says("A clear face, as on your card. The counsel sees it with your application.", centred = true)
                PickRow(Icons.Outlined.PhotoCamera, "Take A Photo", enabled = !run.busy, onClick = camera)
                PickRow(Icons.Outlined.Image, "Choose From Gallery", enabled = !run.busy, onClick = gallery)
                Refusal(run.error)
                AssocPrimary("Continue", { send("photo", emptyMap()) }, enabled = !run.busy && f["on_file"] == true)
            }
            "card" -> {
                val (camera, gallery, pdf) = rememberPickers { upload("card", it) }
                Title("Bar Council ID Card")
                Says("A photo or PDF. We read your details from it. The counsel does not see the card.")
                PickRow(Icons.Outlined.PhotoCamera, "Take A Photo", enabled = !run.busy, onClick = camera)
                PickRow(Icons.Outlined.Image, "Choose From Gallery", enabled = !run.busy, onClick = gallery)
                PickRow(Icons.Outlined.Description, "Choose A PDF", enabled = !run.busy, onClick = pdf)
                Refusal(run.error)
                AssocPrimary("Continue", { send("card", mapOf("keep" to "1")) }, enabled = !run.busy && f["on_file"] == true)
                AssocSecondary("Back", back)
            }
            "details" -> {
                var name by rememberKept(f["name"].str())
                var mobile by rememberKept(groupedMobile(f["mobile"].str()))
                var council by rememberKept(f["council"].str())
                var number by rememberKept(f["number"].str())
                Title("Your Details")
                if (f["card"] == "reading") Says("Reading your card.")
                AssocField("Full Name", name, { name = it }, locked = f["name_fixed"] == true)
                if (v.role == "junior" || council.isNotBlank()) {
                    AssocField("State Bar Council", council, { council = it }, locked = f["bar_fixed"] == true)
                    AssocField("Enrolment Number", number, { number = it }, locked = f["bar_fixed"] == true)
                }
                AssocField("Mobile", mobile, { mobile = it }, keyboardType = KeyboardType.Phone)
                Refusal(run.error)
                AssocPrimary("Continue", { send("details", mapOf("name" to name, "mobile" to mobile.replace(" ", ""), "council" to council, "number" to number)) }, enabled = !run.busy)
                AssocSecondary("Back", back)
            }
            "mobile" -> {
                var code by rememberSaveable { mutableStateOf("") }
                Title("Confirm Your Mobile")
                val sent = f["code_sent"] == true
                val wait = rememberCountdown(f["sms_in"].let { (it as? Number)?.toInt() }, smsTick)
                Says(said.ifBlank { if (sent) "A code is on its way to ${groupedMobile(f["number"].str())} on WhatsApp." else groupedMobile(f["number"].str()) })
                if (sent) {
                    DigitBoxes(code, 6, { code = it }, enabled = !run.busy)
                    Refusal(run.error)
                    AssocPrimary("Continue", { send("mobile", mapOf("do" to "verify", "code" to code)) }, enabled = !run.busy && code.length == 6)
                    if (wait != null) AssocSecondary(if (wait > 0) "Send It By SMS, In $wait Seconds" else "Send It By SMS", { send("mobile", mapOf("do" to "sms")) }, enabled = !run.busy && wait == 0)
                } else {
                    // No code can be sent just now: the server's sentence, and the application waits here.
                    val cannot = f["can_send"] == false
                    if (cannot) Says(f["say"].str())
                    Refusal(run.error)
                    AssocPrimary(if (cannot || run.error != null) "Try Again" else "Send Me A Code", { send("mobile", mapOf("do" to "code")) }, enabled = !run.busy)
                }
                AssocSecondary("Back", back)
                Says("You can sign in with this number too.")
            }
            "cv" -> {
                val (_, _, pdf) = rememberPickers { upload("cv", it) }
                Title("Your CV")
                Says("A PDF, up to 8 MB. The counsel sees it with your application.")
                Says(f["say"].str())
                PickRow(Icons.Outlined.Description, if (f["on_file"] == true) "Replace Your PDF" else "Choose A PDF", enabled = !run.busy, onClick = pdf)
                Refusal(run.error)
                AssocPrimary("Continue", { send("cv", emptyMap()) }, enabled = !run.busy && (f["on_file"] == true || f["required"] != true))
                AssocSecondary("Back", back)
            }
            "about" -> {
                Title("About You")
                if (f["reading"] == "reading" || f["reading"] == true) Says("Reading your CV. You may also type it.")
                // `about` is what the form begins with.
                AboutForm(parseProfile(f["about"].map()), run.busy, run.error, "Continue") { send("about", it) }
                AssocSecondary("Back", back)
            }
            "send" -> {
                Title("Check And Apply")
                PersonCard("Your Application", f["name"].str(), v.roleName, "", myPhoto)
                LexCard {
                    f["bar"].map()["number"].str().takeIf { it.isNotBlank() }?.let { KeyValueRow("Enrolment Number", it) }
                    if (f["cv_on_file"] == true) KeyValueRow("CV", "On File")
                    KeyValueRow("To", v.holderName)
                }
                Note("Confidential", f["agree"].str())
                Refusal(run.error)
                AssocPrimary("Agree And Apply", { send("send", emptyMap()) }, enabled = !run.busy)
                AssocSecondary("Back", back)
            }
            "counsel" -> {
                var code by rememberSaveable { mutableStateOf("") }
                Title("Check And Apply")
                PersonCard("Your Counsel Account", v.personName.ifBlank { f["name"].str() }, "As ${v.roleName}", "", myPhoto)
                Note("Confidential", f["agree"].str())
                if (f["prove"] == true) {
                    if (f["code_sent"] == true) {
                        Says("A code is on its way to ${f["email"].str()}.")
                        DigitBoxes(code, 6, { code = it }, enabled = !run.busy)
                        Refusal(run.error)
                        AssocPrimary("Continue", { send("counsel", mapOf("do" to "verify", "code" to code)) }, enabled = !run.busy && code.length == 6)
                    } else {
                        Refusal(run.error)
                        AssocPrimary("Send Me A Code", { send("counsel", mapOf("do" to "code")) }, enabled = !run.busy)
                    }
                } else {
                    Refusal(run.error)
                    AssocPrimary("Agree And Apply", { send("counsel", mapOf("do" to "send")) }, enabled = !run.busy)
                }
            }
            "sent" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Avatar(myPhoto, v.personName, 72.dp); Avatar(counselPhoto, v.holderName, 72.dp) }
                Title("Your Application Is Sent", centred = true)
                Says("As ${v.roleName}", centred = true)
                SentStages()
                LexCard {
                    f["applied_at"].str().takeIf { it.isNotBlank() }?.let { KeyValueRow("Sent", dayWords(it)) }
                    f["open_until"].str().takeIf { it.isNotBlank() }?.let { KeyValueRow("Open Until", dayWords(it)) }
                }
                Says(f["say"].str())
                Refusal(run.error)
                AssocSecondary("See My Profile", profile)
                AssocSecondary("Withdraw Application", { run.run { teamCall { api.withdraw(f["member"].int()) }.orSay(); workspaces() } }, enabled = !run.busy)
                AssocSecondary("Your Workspaces", workspaces)
            }
            else -> {
                // in, leaving, own: nothing to apply for.
                Title(when (v.step) { "own" -> "This Is Your Own Workspace"; "leaving" -> "You Have Given Your Resignation Here"; else -> "You Are In This Team" })
                Says(f["say"].str())
                Refusal(run.error)
                if (v.step == "in") v.steps.takeIf { "role" in it }?.let { AssocSecondary("Apply For Another Role", { send("back", mapOf("to" to "role")) }) }
                AssocSecondary("Your Workspaces", workspaces)
            }
        }
    }
}

private val END = setOf("sent", "in", "leaving", "own")

/** A field that follows the server until the person types in it: a reading that ends does not wipe what was typed. */
@Composable
fun rememberKept(server: String): MutableState<String> {
    val field = rememberSaveable { mutableStateOf(server) }
    var was by rememberSaveable { mutableStateOf(server) }
    if (was != server) { field.value = kept(field.value, was, server); was = server }
    return field
}

internal val LinesSaver = listSaver<List<com.legumlex.client.data.team.Line>, String>(
    save = { all -> all.flatMap { listOf(it.what, it.where, it.from, it.to, it.kind, it.did) } },
    restore = { s -> s.chunked(6).map { com.legumlex.client.data.team.Line(it[0], it[1], it[2], it[3], it[4], it[5]) } },
)

/** The short profile, courts, languages, kinds of work, skills, experience and education, as My Profile and the about step send them. */
@Composable
fun AboutForm(p: com.legumlex.client.data.team.Profile, busy: Boolean, error: String?, button: String, save: (Map<String, String>) -> Unit) {
    var about by rememberKept(p.about)
    var city by rememberKept(p.city)
    var courts by rememberKept(p.courts.joinToString("\n"))
    var languages by rememberKept(p.languages.joinToString(", "))
    var works by rememberKept(p.worksIn.joinToString(", "))
    var skills by rememberKept(p.skills.orEmpty().joinToString(", "))
    val resume = p.skills != null
    var lines by rememberSaveable(stateSaver = LinesSaver) { mutableStateOf(p.lines) }
    var linesWere by rememberSaveable(stateSaver = LinesSaver) { mutableStateOf(p.lines) }
    if (linesWere != p.lines) { lines = kept(lines, linesWere, p.lines); linesWere = p.lines }
    AssocField("Short Profile", about, { about = it.take(300) }, lines = 3)
    AssocField("City", city, { city = it })
    AssocField("Courts", courts, { courts = it }, hint = "One On Each Line", lines = 2)
    AssocField("Languages", languages, { languages = it }, hint = "Separated By Commas")
    AssocField("Works In", works, { works = it }, hint = "Separated By Commas")
    if (resume) AssocField("Skills", skills, { skills = it }, hint = "Separated By Commas")
    listOf("work", "study").forEach { kind ->
        val mine = lines.withIndex().filter { it.value.kind == kind }
        if (kind == "study" && !resume) return@forEach
        if (mine.isNotEmpty()) Section(if (kind == "work") "Experience" else "Education")
        mine.forEach { (i, l) ->
            fun edit(n: com.legumlex.client.data.team.Line) { lines = lines.toMutableList().also { it[i] = n } }
            AssocField(if (kind == "work") "What" else "Course", l.what, { edit(l.copy(what = it)) })
            AssocField(if (kind == "work") "Where" else "College Or University", l.where, { edit(l.copy(where = it)) })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { AssocField("From", l.from, { edit(l.copy(from = it)) }) }
                Column(Modifier.weight(1f)) { AssocField("To", l.to, { edit(l.copy(to = it)) }) }
            }
            if (kind == "work" && resume) AssocField("What You Did", l.did, { edit(l.copy(did = it.take(140))) }, hint = "One Sentence", lines = 2)
            AssocSecondary("Remove This Entry", { lines = lines.filterIndexed { j, _ -> j != i } })
        }
        if (mine.size < (if (kind == "work") 6 else 3)) AssocSecondary(if (kind == "work") "Add Experience" else "Add Education",
            { lines = lines + com.legumlex.client.data.team.Line("", "", "", "", kind) })
    }
    Refusal(error)
    AssocPrimary(button, {
        save(aboutFields(about, city, courts, languages, works, lines, skills.takeIf { resume }))
    }, enabled = !busy)
}

internal fun aboutFields(about: String, city: String, courts: String, languages: String, works: String, lines: List<com.legumlex.client.data.team.Line>, skills: String? = null): Map<String, String> =
    buildMap {
        put("about", about); put("city", city); put("courts", courts); put("languages", languages); put("works_in", works)
        skills?.let { put("skills", it) }
        lines.forEachIndexed { i, l -> put("lines[$i][what]", l.what); put("lines[$i][where]", l.where); put("lines[$i][from]", l.from); put("lines[$i][to]", l.to); put("lines[$i][kind]", l.kind); put("lines[$i][did]", l.did) }
    }
