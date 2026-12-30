package com.legumlex.client.feature.board

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.legumlex.client.feature.consultations.apiError
import com.legumlex.client.ui.components.WizardPlaceholder
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.BarBlack
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.WizardDialog
import com.legumlex.client.ui.components.WizardEase
import com.legumlex.client.ui.components.WizardFrame
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardRows
import com.legumlex.client.ui.components.WizardTextField
import com.legumlex.client.ui.theme.AccentInk
import com.legumlex.client.ui.theme.BorderColor
import com.legumlex.client.ui.theme.BorderStrong
import com.legumlex.client.ui.theme.InverseText
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.theme.PrimaryText
import com.legumlex.client.ui.theme.SecondaryText
import com.legumlex.client.ui.theme.Surface1
import com.legumlex.client.ui.theme.Surface2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Add By Case Number (REQ-109 Amendment 1), built to the approved mockup: Number first (read live by the
// server, free), Type only when the number has none, Court (only courts that hear the type), one paid
// search with staged progress, ranked Matches, then the existing CNR lookup and confirm. The server
// decides every list, the ranking and the wording of a refusal; nothing here invents a type or a court.

// ---- the pure parts (tested) -----------------------------------------------------------------

private const val DISTRICT = 0
private const val NUMBER = 1
private const val TYPE = 2
private const val COURT = 3
private const val SEARCH = 4
private const val MATCHES = 5
private const val CONFIRM = 6
private const val DONE = 7

/** The six bars over the steps: District, Number, Type, Court, Matches (search and matches), Add (confirm and done). */
internal fun caseNumberBar(at: Int): Int = intArrayOf(0, 1, 2, 3, 4, 4, 5, 5).getOrElse(at) { 0 }

/** The line under the district: where the server's default came from (REQ-109 A4), or "Chosen" after a manual pick. */
internal fun districtWhy(source: String, picked: Boolean, hasDistrict: Boolean): String = when {
    !hasDistrict -> "Pick The District You Mostly Appear In. We Remember It."
    picked -> "Chosen"
    else -> when (source) { "profile" -> "From Your Profile"; "diary" -> "From Your Diary"; "city" -> "From Your City"; else -> "" }
}

/** A CNR typed into the number field, as the server reads it: no spaces or dashes, capitals. */
internal fun cnrOf(q: String): String = q.uppercase().filter { !it.isWhitespace() && it != '-' }

/** The typed text with a year chip's year added: "52" -> "52/2025", "CC 52/" -> "CC 52/2025". */
internal fun withYear(q: String, year: Int): String = q.trim().trimEnd('/', '-', ' ') + "/" + year

/** Next is open once the number and the year are read (or it is a CNR, which goes the CNR way). */
internal fun numberReady(p: SuggestParsed): Boolean = p.cnr || (p.number.isNotBlank() && p.year.isNotBlank())

/** The Type step is skipped when the number named a type the server knows. */
internal fun typeStepNeeded(p: SuggestParsed): Boolean = p.typeCode.isBlank()

/** The type in force: the one read from the number, else the one picked. */
internal fun typeInForce(p: SuggestParsed, picked: String): String = p.typeCode.ifBlank { picked }

internal fun caseLabel(type: String, number: String, year: String) = "${type.ifBlank { "?" }}/${number.ifBlank { "?" }}/${year.ifBlank { "?" }}"

/** "CC/52/2025 · Complaint Case"; the type once when it has no longer name. */
internal fun courtHeading(type: String, number: String, year: String, name: String): String =
    caseLabel(type, number, year) + if (cnrOf(name) == cnrOf(type)) "" else " · $name"

/** The type's name from the lists the server sent; the code itself when it is in none. */
internal fun typeName(s: Suggest?, code: String): String =
    ((s?.typesMine.orEmpty()) + (s?.typesOther.orEmpty())).firstOrNull { it.code == code }?.label?.takeIf { it.isNotBlank() } ?: code

/** The type chip: what was typed and the type's longer name; once when the server has no longer one ("CC", not "CC · CC"). */
internal fun typeChip(typed: String, code: String, name: String): String = when {
    code.isBlank() -> typed
    cnrOf(typed) == cnrOf(name) -> name
    else -> "$typed · $name"
}

/** A type's longer name, or null when it only repeats the code. */
internal fun longName(t: SuggestType): String? = t.label.takeIf { it.isNotBlank() && cnrOf(it) != cnrOf(t.code) }

/** The steps with long lists that can start a paid search: price and refusal stay over the buttons. */
internal fun pinnedFoot(at: Int): Boolean = at == TYPE || at == COURT

internal fun nextLabelFor(at: Int, cnr: Boolean, phhc: Boolean, findNext: Boolean): String = when {
    at == NUMBER && phhc -> "Find The Case"
    at == NUMBER && cnr -> "Add By CNR"
    findNext -> "Find The Case"
    at == COURT -> "Search Court Records"
    at == CONFIRM -> "Add To My Diary"
    else -> "Next"
}

internal fun hiddenNote(hidden: Int, type: String) = "$hidden Courts Hidden: They Do Not Hear $type"

/** The headings over the two court groups: "Your Magistrate Courts", "Other Magistrate Courts In Moga". */
internal fun courtGroupLabels(s: Suggest, searching: Boolean): Pair<String, String> {
    val level = s.levelLabel.ifBlank { "Courts" }
    val near = when {
        searching -> "Matching Courts"
        s.levelLabel.isBlank() -> "Other Courts In Your District"
        else -> "Other $level" + (s.courtsOther.firstOrNull()?.district?.takeIf { it.isNotBlank() }?.let { " In $it" } ?: "")
    }
    return "Your $level" to near
}

internal fun courtMeta(c: SuggestCourt): String = if (c.count > 0) "In Your Diary · ${c.count} ${if (c.count == 1) "Case" else "Cases"}" else c.district

/** The four ticks of the search, as the web words them. */
internal fun searchTicks(courtLabel: String, type: String, number: String, year: String, district: String = "") = listOf(
    "Connecting", if (district.isNotBlank()) "Searching Every Court In $district" else "Searching ${courtLabel.substringBefore(',')}", "Matching $type $number Of $year", "Ranking Against Your Clients",
)

internal fun matchesHeader(n: Int, cached: Boolean, searchTenths: Int? = null, included: String? = null) = "$n ${if (n == 1) "Match" else "Matches"} · " +
    if (cached) "No Charge Today" else included ?: searchTenths?.let { "${tenthsLabel(it)} Credit Used" } ?: "Credits Used"

/** The Court step's footer: the price only when the server sent it (board/home first_steps.search_tenths). */
internal fun searchFooter(searchTenths: Int?) = (searchTenths?.let { "Search: ${tenthsLabel(it)} Credit · " } ?: "Search: ") + "Repeat Within A Day Free"

/** The court card value for "Any Court In <District>" (REQ-109 A2): the district is searched as a whole. */
internal const val ANY_COURT = "*"
internal fun anyCourtLabel(district: String) = "Any Court In $district"

/** The wizard's steps; the Home sheet counts them from here (REQ-112 A6: no typed figure). */
internal val CASE_NUMBER_STEPS = listOf("District", "Number", "Type", "Court", "Matches", "Add")
/** The CNR's length on eCourts: a format, not a price. */
internal const val CNR_LENGTH = 16

/** The step a refused field goes back to: the number and year are on the first step. */
internal fun fieldStep(field: String?, typeNeeded: Boolean): Int = when (field) {
    "number", "year" -> NUMBER
    "case_type" -> if (typeNeeded) TYPE else NUMBER
    else -> COURT
}

/** The High Court's bars: Number, Type, Check (asking and checking), Add. */
internal fun hcBar(at: Int): Int = when (at) { TYPE -> 1; SEARCH, CONFIRM -> 2; DONE -> 3; else -> 0 }

/** A refused find goes back to the step whose button asked: the number's, or Type when the number named none. */
internal fun hcRefusedStep(field: String?, typeNeeded: Boolean): Int = if (field != "number" && field != "year" && typeNeeded) TYPE else NUMBER

internal val HC_STEPS = listOf("Number", "Type", "Check", "Add")
internal const val HC_CNR_LINE = "Please give the case number for a High Court case."
internal fun highCourtCnr(q: String) = cnrOf(q).startsWith("PHHC")

/** The four ticks of the High Court find. */
internal fun hcSearchTicks(type: String, number: String, year: String) =
    listOf("Connecting To The High Court", "Looking For $type $number Of $year", "Reading The Case", "Checking Your Diary")

/**
 * GET case_number/suggest with high=1 answers in High Court types. A server that does not know high=1 answers in District ones: any code
 * outside [offered] (GET board/high_court) says so, and the types then come from that list, the often used first.
 * shortcut: a District answer whose every code is also a High Court one would pass; drop this once every server knows high=1.
 */
internal fun hcSuggest(s: Suggest, offered: List<HcType>): Suggest {
    val codes = offered.map { it.code }.toSet()
    val p = s.parsed
    if ((s.typesMine + s.typesOther).all { it.code in codes } && (p.typeCode.isBlank() || p.typeCode in codes)) return s
    fun row(t: HcType) = SuggestType(t.code, courtCase(t.name), 0)
    return s.copy(
        parsed = p.copy(typeCode = p.typeCode.takeIf { it in codes }.orEmpty()),
        typesMine = offered.filter { it.often }.map(::row), typesOther = offered.filterNot { it.often }.map(::row),
        levelLabel = "",
    )
}

/** "Another Type": the first twelve, or those whose code or name holds the letters typed. */
internal fun otherTypes(all: List<SuggestType>, q: String): List<SuggestType> {
    val k = q.trim()
    return all.filter { k.isEmpty() || it.code.contains(k, true) || it.label.contains(k, true) }.take(12)
}

/** GET board/high_court. Only an old server (404) means not offered; null: no answer, so it is asked again. A paid lookup waiting resumes anyway. */
internal fun hcAnswer(r: Result<HcOffer>, paidWaiting: Boolean): HcOffer? =
    r.getOrNull() ?: HcOffer(false, emptyList(), null).takeIf { paidWaiting || (r.exceptionOrNull() as? retrofit2.HttpException)?.code() == 404 }

/** The price of the High Court find, said before the press: it is charged whether or not the case is added. Included: as the server says it. */
internal fun hcPriceLine(p: Price): String =
    if (p.included || p.credits <= 0 || p.text.isBlank() || "even if you don" in p.text) p.text else p.text.trimEnd('.') + ", even if you don't add it."

// ---- the wizard ---------------------------------------------------------------------------------

/** REQ-144: with the High Court offered the counsel first says which court; else (and on an older server) exactly as before. */
@Composable
fun CaseNumberWizard(onClose: () -> Unit, onAdded: (BoardCase, Int) -> Unit, onOpenCase: ((Int) -> Unit)? = null, searchTenths: Int? = null,
    /** REQ-164: a connected High Court case, its number filled in; the price still stands before the press that asks the court. */
    prefill: HcLink? = null) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    var offer by remember { mutableStateOf<HcOffer?>(null) }
    var path by rememberSaveable { mutableStateOf(if (PaidStash.lookup(context) != null) "district" else if (prefill != null) "high" else "") }
    var picked by rememberSaveable { mutableStateOf("") }
    var failed by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableStateOf(0) }
    // Which court is asked every time: a question that fails shows why, with Try Again.
    LaunchedEffect(tries) {
        val r = repo.highCourt()
        offer = hcAnswer(r, PaidStash.lookup(context) != null)
        if (offer == null) failed = r.exceptionOrNull()?.boardMessage()
    }
    val o = offer
    when {
        o == null -> WizardDialog(onDismiss = onClose) { WizardFrame("Add By Case Number", listOf(""), 0, ready = false, saving = false, saveLabel = "", error = failed,
            onClose = onClose, onStep = {}, onSave = {}, showActions = false) {
            if (failed == null) com.legumlex.client.ui.components.WizardPlaceholder()
            else LegumSecondaryButton("Try Again", { failed = null; tries++ })
        } }
        // A connected case is a High Court one: the District Courts way could not take it.
        !o.on && prefill != null && PaidStash.lookup(context) == null -> WizardDialog(onDismiss = onClose) { WizardFrame("Add By Case Number", listOf(""), 0, ready = false, saving = false, saveLabel = "",
            error = "Adding A High Court Case Is Not Available Just Now.", onClose = onClose, onStep = {}, onSave = {}, showActions = false) {} }
        !o.on -> DistrictWizard(onClose, onAdded, onOpenCase, searchTenths)
        path == "district" -> DistrictWizard(onClose, onAdded, onOpenCase, searchTenths, courtBack = { path = "" })
        path == "high" -> DistrictWizard(onClose, onAdded, onOpenCase, searchTenths, courtBack = { path = "" }, hc = o, prefill = prefill)
        else -> WizardDialog(onDismiss = onClose) { CourtChoiceFrame(o.courts.first().label, picked, { picked = it }, onClose) { path = picked } }
    }
}

/**
 * The District Courts way, and with [hc] the High Court's: the same steps without District, Court and Matches (one court, one case), its
 * search being the find. [courtBack]: the High Court is offered, so the court was chosen on a step before this one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DistrictWizard(onClose: () -> Unit, onAdded: (BoardCase, Int) -> Unit, onOpenCase: ((Int) -> Unit)?, searchTenths: Int?, courtBack: (() -> Unit)? = null, hc: HcOffer? = null, prefill: HcLink? = null) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    var at by rememberSaveable { mutableStateOf(if (PaidStash.lookup(context) != null) CONFIRM else if (hc != null) NUMBER else DISTRICT) }
    var q by rememberSaveable { mutableStateOf(prefill?.let { "${it.type} ${it.number}/${it.year}" }.orEmpty()) }
    var pickedType by rememberSaveable { mutableStateOf(prefill?.type?.takeIf { t -> hc?.courts?.firstOrNull()?.types?.any { it.code == t } == true }.orEmpty()) }
    var court by rememberSaveable { mutableStateOf("") }
    var courtLabel by rememberSaveable { mutableStateOf("") }
    // The district the courts are of: the server's default (profile, diary, city), or the counsel's pick.
    var dist by rememberSaveable { mutableStateOf("") }
    var distPicked by rememberSaveable { mutableStateOf(false) }
    var distOpen by remember { mutableStateOf(false) }
    var distSug by remember { mutableStateOf<Suggest?>(null) }
    var cq by rememberSaveable { mutableStateOf("") }
    var sug by remember { mutableStateOf<Suggest?>(null) }
    var courtSug by remember { mutableStateOf<Suggest?>(null) }
    var typesBusy by remember { mutableStateOf(false) }
    // The courts step shows: 0 reading, 1 filtering the courts that do not hear the type, 2 the list.
    var courtPhase by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0) }
    // REQ-112 A4: a failed read of the districts or courts shows its error and Try Again, which bumps this.
    var tries by remember { mutableStateOf(0) }
    var distFailed by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<CaseSearch?>(null) }
    var looking by remember { mutableStateOf(false) }
    // REQ-112 A1: a paid lookup outlives rotation, a closed wizard and a dead process (PaidStash, 2 h).
    var lookup by remember { mutableStateOf(PaidStash.lookup(context)) }
    var added by remember { mutableStateOf<Pair<BoardCase, Int>?>(null) }
    var cost by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    // Owner, 20 Dec 2026: a search or lookup that fails for want of a connection or an answer (or that the counsel stops) shows a screen of its own.
    var courtFailed by remember { mutableStateOf<CourtFail?>(null) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var tryNo by remember { mutableStateOf(0) }
    var lastCnr by rememberSaveable { mutableStateOf("") }
    var hcFound by remember { mutableStateOf<HcLookup?>(null) }
    var hcSays by remember { mutableStateOf("") }
    var otherQ by rememberSaveable { mutableStateOf("") }
    val high = if (hc != null) 1 else null
    fun read(s: Suggest) = if (hc != null) hcSuggest(s, hc.courts.first().types) else s

    val parsed = sug?.parsed ?: SuggestParsed("", "", "", "", false)
    val type = typeInForce(parsed, pickedType)
    val typeLabel = typeName(courtSug ?: sug, type)

    val typeNeeded = typeStepNeeded(parsed)
    // What came from the server is not kept across a recreated screen: the later steps are shown only with what they need.
    val shown = when {
        // A CNR being fetched, its failure or what it found stays on Check, with no district or type needed.
        at == CONFIRM && added == null && (lookup != null || looking || courtFailed != null) -> CONFIRM
        hc != null -> when {
            at == DISTRICT || at == TYPE && !typeNeeded -> NUMBER
            at == SEARCH && hcFound == null && !saving && courtFailed == null -> NUMBER
            at == CONFIRM && hcFound == null -> NUMBER
            at == DONE && added == null -> NUMBER
            else -> at
        }
        at > DISTRICT && dist.isBlank() -> DISTRICT
        at == TYPE && !typeNeeded -> COURT
        at >= COURT && type.isBlank() -> NUMBER
        at == SEARCH && found == null && !saving && courtFailed == null -> COURT
        at == MATCHES && found == null -> COURT
        at == CONFIRM -> if (found == null) COURT else MATCHES
        at == DONE && added == null -> NUMBER
        else -> at
    }
    var showAdd by remember { mutableStateOf<Price?>(null) }
    var showSearch by remember { mutableStateOf<Price?>(null) }
    LaunchedEffect(Unit) { repo.credits().onSuccess { cost = shownCost(it.costAdd); showAdd = it.showAdd; showSearch = it.showSearch } }
    // The number is read live, about 300 ms after the last key; nothing is shown from a stale answer.
    LaunchedEffect(q) {
        if (q.isBlank()) { sug = null; return@LaunchedEffect }
        delay(300)
        repo.suggest(q.trim(), high = high).onSuccess { sug = read(it) }
    }
    // The Type step: the counsel's own types first, behind a short shimmer.
    LaunchedEffect(shown == TYPE) {
        if (shown != TYPE) return@LaunchedEffect
        typesBusy = true
        val t0 = System.currentTimeMillis()
        repo.suggest(q.trim(), high = high).onSuccess { sug = read(it) }
        delay((700 - (System.currentTimeMillis() - t0)).coerceAtLeast(0))
        typesBusy = false
    }
    // The District step: the server's default district, filled in once; the list opens when it knows none.
    LaunchedEffect(shown == DISTRICT, tries) {
        if (shown != DISTRICT || distSug != null) return@LaunchedEffect
        distFailed = false
        repo.suggest("").onSuccess {
            distSug = it
            if (dist.isBlank()) dist = it.district
            distOpen = dist.isBlank()
        }.onFailure { distFailed = true; error = it.boardMessage() }
    }
    // One read of the courts, of the chosen district only.
    suspend fun loadCourts(cqv: String): Suggest? {
        val r = repo.suggest(q.trim(), type = type, cq = cqv, district = dist).onFailure { error = it.boardMessage() }.getOrNull() ?: return null
        courtSug = r
        return r
    }
    fun pickDefault(s: Suggest) {
        if (court == ANY_COURT && s.any) return
        if (court.isBlank() || (s.courtsMine + s.courtsOther).none { it.code == court }) {
            val top = s.courtsMine.firstOrNull()
            court = top?.code.orEmpty(); courtLabel = top?.label.orEmpty()
        }
    }
    // The Court step: read, then the courts that do not hear the type fall away, then the list.
    LaunchedEffect(shown == COURT, type, tries) {
        if (shown != COURT) return@LaunchedEffect
        courtPhase = 0; courtSug = null; cq = ""; court = ""; courtLabel = ""
        val t0 = System.currentTimeMillis()
        loadCourts("")
        delay((650 - (System.currentTimeMillis() - t0)).coerceAtLeast(0))
        val s = courtSug
        if (s != null && s.hidden > 0 && !reduced) { courtPhase = 1; delay(1100) }
        courtPhase = 2
        if (s != null) pickDefault(s)
    }
    LaunchedEffect(cq) {
        if (shown != COURT || courtPhase != 2) return@LaunchedEffect
        delay(250)
        repo.suggest(q.trim(), type = type, cq = cq.trim(), district = dist).onSuccess { courtSug = it }
    }
    // The search: four ticks on a timer; the matches show once the answer is in and the last tick has passed.
    LaunchedEffect(shown == SEARCH) {
        if (shown != SEARCH) return@LaunchedEffect
        tick = 0
        for (ms in longArrayOf(750, 800, 850)) { delay(ms); tick++ }
    }
    LaunchedEffect(found, hcFound, tick, at) {
        if (at == SEARCH && (found != null || hcFound != null) && tick >= 3) { tick = 4; delay(300); at = if (hc != null) CONFIRM else MATCHES }
    }

    val closeIt: () -> Unit = { added?.let { onAdded(it.first, it.second) } ?: onClose() }

    fun fail(t: Throwable) { error = t.boardMessage(); code = t.boardCode() }
    /** A failure the court caused (no connection, no answer, its site down): its own screen, and the balance read again. True when handled. */
    fun courtFailure(t: Throwable): Boolean {
        val f = courtFail(t) ?: return false
        courtFailed = f
        scope.launch { repo.credits().onSuccess { BoardHub.applyBalance(it.balance) } }
        return true
    }
    fun stopWaiting() {
        job?.cancel(); job = null; saving = false; looking = false; courtFailed = CourtFail.Stopped
        scope.launch { repo.credits().onSuccess { BoardHub.applyBalance(it.balance) } }
    }

    fun find() {
        saving = true; error = null; code = null; hcFound = null; lookup = null; courtFailed = null; tryNo++; at = SEARCH
        job = scope.launch {
            repo.highCourtFind(type, parsed.number, parsed.year)
                .onSuccess { hcFound = it; it.balance?.let(BoardHub::applyBalance) }
                .onFailure {
                    // The server's own sentence when it sent one; a connection or an answer that never came has its own screen.
                    if (it is kotlinx.coroutines.CancellationException || it.apiError().message == null && courtFailure(it)) return@onFailure
                    fail(it)
                    at = hcRefusedStep(it.boardField(), typeNeeded)
                    repo.credits().onSuccess { c -> BoardHub.applyBalance(c.balance) }
                    PaywallBus.offer(it) { find() }
                }
            saving = false
        }
    }
    fun search() {
        if (hc != null) return find()
        saving = true; error = null; code = null; found = null; courtFailed = null; tryNo++; at = SEARCH
        job = scope.launch {
            repo.caseSearch(court, type, parsed.number, parsed.year, district = if (court == ANY_COURT) dist else null)
                .onSuccess { found = it; it.balance?.let(BoardHub::applyBalance) }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException || courtFailure(it)) return@onFailure
                    fail(it)
                    at = fieldStep(it.boardField(), typeNeeded)
                    PaywallBus.offer(it) { search() }
                }
            saving = false
        }
    }
    fun lookupCnr(cnr: String) {
        looking = true; saving = true; error = null; code = null; lookup = null; hcFound = null; courtFailed = null; tryNo++; lastCnr = cnr; at = CONFIRM
        job = scope.launch {
            repo.cnrLookup(cnr)
                .onSuccess { lookup = it; PaidStash.save(context, it); BoardHub.applyBalance(it.balance) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException || courtFailure(it)) return@onFailure; fail(it); at = if (found != null && cnr != cnrOf(q)) MATCHES else NUMBER; PaywallBus.offer(it) { lookupCnr(cnr) } }
            looking = false; saving = false
        }
    }
    fun confirmFound(f: HcLookup) {
        saving = true; error = null; code = null
        scope.launch {
            repo.highCourtConfirm(f.lookupId)
                .onSuccess { (case, message) ->
                    hcSays = message; added = case to (f.balance ?: 0); at = DONE
                    repo.credits().onSuccess { c -> added = case to c.balance; BoardHub.applyBalance(c.balance) }
                }
                .onFailure { fail(it); if (code == "lookup_expired") { hcFound = null; at = NUMBER } }
            saving = false
        }
    }
    fun confirm() {
        val l = lookup ?: run { hcFound?.let { confirmFound(it) }; return }
        saving = true; error = null; code = null
        scope.launch {
            repo.cnrConfirm(l.lookupId)
                .onSuccess { PaidStash.clear(context); added = it to l.balance; at = DONE }
                .onFailure {
                    fail(it)
                    if (code == "lookup_expired") { PaidStash.clear(context); lookup = null; at = if (found != null) MATCHES else NUMBER }
                }
            saving = false
        }
    }
    fun back() {
        error = null; code = null; courtFailed = null
        when (shown) {
            DISTRICT -> courtBack?.invoke() ?: onClose()
            NUMBER -> if (hc != null) courtBack?.invoke() else at = DISTRICT
            TYPE -> at = NUMBER
            COURT -> at = if (typeNeeded) TYPE else NUMBER
            MATCHES -> at = COURT
            CONFIRM -> at = if (found != null) MATCHES else NUMBER
            DONE -> closeIt()
        }
    }
    fun next() {
        error = null; code = null
        when (shown) {
            DISTRICT -> at = NUMBER
            NUMBER -> if (parsed.cnr) lookupCnr(cnrOf(q)) else if (typeNeeded) at = TYPE else if (hc != null) find() else at = COURT
            TYPE -> if (hc != null) find() else at = COURT
            COURT -> search()
            CONFIRM -> confirm()
        }
    }

    val labelFor = if (shown >= COURT && type.isNotBlank()) type else "Type"
    // REQ-144: a High Court CNR has no District Courts record; the case number is asked for instead.
    val phhc = hc != null && parsed.cnr && highCourtCnr(q)
    val findNext = hc != null && (shown == TYPE || shown == NUMBER && !parsed.cnr && !typeNeeded)
    val price = hc?.price?.let(::hcPriceLine)?.takeIf { it.isNotBlank() }
    WizardDialog(onDismiss = { if (!saving) closeIt() }) {
        WizardFrame(
            title = "Add By Case Number",
            steps = if (hc != null) HC_STEPS.mapIndexed { i, n -> if (i == 1) labelFor else n } else CASE_NUMBER_STEPS.mapIndexed { i, n -> if (i == 2) labelFor else n },
            step = if (hc != null) hcBar(shown) else caseNumberBar(shown),
            ready = when (shown) { DISTRICT -> dist.isNotBlank(); NUMBER -> numberReady(parsed) && !phhc; TYPE -> pickedType.isNotBlank(); COURT -> court.isNotBlank() && courtPhase == 2; CONFIRM -> lookup != null || hcFound != null; else -> false },
            saving = saving && shown != SEARCH, savingLabel = if (shown == CONFIRM) (if (looking) "Fetching…" else "Adding…") else if (hc != null) "Asking The High Court…" else "Searching Court Records…",
            saveLabel = "Add To My Diary", nextLabel = nextLabelFor(shown, parsed.cnr, phhc, findNext),
            showActions = shown != SEARCH && shown != MATCHES && shown != DONE && courtFailed == null, error = error,
            pinFoot = pinnedFoot(shown),
            footNote = when {
                shown == TYPE && hc != null -> price
                shown == COURT -> showSearch?.text?.takeIf { it.isNotBlank() } ?: searchFooter(searchTenths)
                else -> null
            },
            onClose = closeIt, onBackFirst = courtBack?.let { { back() } }, onStep = { back() }, onNext = { next() }, onSave = { confirm() },
        ) {
            AnimatedContent(
                targetState = shown, modifier = Modifier.fillMaxWidth(), label = "caseNumberStep",
                transitionSpec = {
                    if (reduced) EnterTransition.None togetherWith ExitTransition.None
                    else {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(340, easing = WizardEase)) { dir * it / 5 } + fadeIn(tween(340))) togetherWith
                            (slideOutHorizontally(tween(200)) { -dir * it / 5 } + fadeOut(tween(160)))
                    }
                },
            ) { s ->
                Column(Modifier.fillMaxWidth()) {
                    when (s) {
                        DISTRICT -> {
                            WizardHeading("Where You Practise", "")
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(dist.ifBlank { "Choose A District" }, color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("Change", color = BarBlack, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(DeskYellow).clickable { distOpen = !distOpen }.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                            Text(districtWhy(distSug?.homeSource ?: "none", distPicked, dist.isNotBlank()), color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
                            if (distFailed && distSug == null) LegumSecondaryButton("Try Again", { error = null; tries++ })
                            AnimatedVisibility(distOpen && !distSug?.districts.isNullOrEmpty(), enter = fadeIn(tween(220)), exit = shrinkVertically(tween(200)) + fadeOut(tween(160))) {
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    distSug?.districts.orEmpty().forEach { d ->
                                        val on = d.name == dist
                                        Box(
                                            Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) AccentInk else Surface1)
                                                .border(1.dp, if (on) AccentInk else BorderStrong, RoundedCornerShape(20.dp))
                                                .clickable { dist = d.name; distPicked = true; distOpen = false }.padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) { Text(d.name + if (d.count > 0) " (${d.count})" else "", color = if (on) InverseText else PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                                    }
                                }
                            }
                        }
                        NUMBER -> {
                            WizardHeading("The Case Number", "")
                            WizardTextField("Case Number", q, { q = it }, placeholder = if (hc != null) "CR 1234/2026" else "CC 52/2025")
                            FlowRow(Modifier.fillMaxWidth().height(62.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!parsed.cnr && q.isNotBlank()) {
                                    if (parsed.type.isNotBlank()) Chip("Type", typeChip(parsed.type, parsed.typeCode, typeName(sug, parsed.typeCode)), true)
                                    if (parsed.number.isNotBlank()) Chip("Number", parsed.number, true)
                                    if (parsed.year.isNotBlank()) Chip("Year", parsed.year, true)
                                    if (parsed.type.isBlank()) Chip("Type", "Next: From Your Cases", false)
                                    if (hc == null && parsed.typeCode.isNotBlank() && !sug?.levelLabel.isNullOrBlank()) Chip("Court", sug?.levelLabel.orEmpty(), false)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            if (phhc) Text(HC_CNR_LINE, color = PrimaryText, fontSize = 14.sp)
                            else if (parsed.cnr) Pop {
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(AccentInk).clickable { next() }.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("This Is A CNR", color = InverseText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    Text("Add By CNR", color = BarBlack, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(DeskYellow).padding(horizontal = 12.dp, vertical = 8.dp))
                                }
                            }
                            if (parsed.number.isNotBlank() && parsed.year.isBlank() && !parsed.cnr) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Year", color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
                                val y = BoardDates.today().year
                                listOf(y, y - 1, y - 2).forEach { v ->
                                    Box(
                                        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(Surface1).border(1.dp, BorderStrong, RoundedCornerShape(18.dp))
                                            .clickable { q = withYear(q, v) }.padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(v.toString(), color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                                }
                            }
                            // The price stands before the press that asks the court.
                            if (findNext && parsed.number.isNotBlank()) price?.let { Text(it, color = SecondaryText, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)) }
                        }
                        TYPE -> {
                            WizardHeading("The Case Type", caseLabel("", parsed.number, parsed.year).removePrefix("?/"))
                            val sg = sug
                            if (typesBusy || sg == null) {
                                Busy("Reading Your Cases")
                                repeat(3) { Shimmer(Modifier.fillMaxWidth().height(62.dp).padding(bottom = 10.dp)) }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Shimmer(Modifier.width(110.dp).height(40.dp), 20.dp); Shimmer(Modifier.width(130.dp).height(40.dp), 20.dp); Shimmer(Modifier.width(90.dp).height(40.dp), 20.dp)
                                }
                            } else {
                                val (yours, mostUsed) = sg.typesMine.partition { it.count > 0 }
                                if (yours.isNotEmpty()) {
                                    TypeGroup(if (hc != null) "Yours" else "Your Types")
                                    yours.take(5).forEachIndexed { i, t -> Cascade(i * 80) { TypeCard(t, pickedType == t.code) { pickedType = t.code } } }
                                }
                                if (mostUsed.isNotEmpty()) {
                                    TypeGroup("Most Used")
                                    mostUsed.take(8).forEachIndexed { i, t -> Cascade(i * 80) { TypeCard(t, pickedType == t.code) { pickedType = t.code } } }
                                }
                                if (sg.typesOther.isNotEmpty()) {
                                    // With the High Court offered the server has the longer lists, so the rest are found by letters, as on the web.
                                    if (courtBack != null) Box(Modifier.padding(top = 8.dp)) { WizardTextField("Another Type", otherQ, { otherQ = it }, placeholder = "Type a few letters, for example Appeal") }
                                    else Cascade(260) { TypeGroup("Other Types", Modifier.padding(top = 8.dp)) }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        otherTypes(sg.typesOther, otherQ).forEachIndexed { i, t ->
                                            Cascade(320 + i * 60) {
                                                val on = pickedType == t.code
                                                Box(
                                                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) AccentInk else Surface1)
                                                        .border(1.dp, if (on) AccentInk else BorderStrong, RoundedCornerShape(20.dp)).clickable { pickedType = t.code }.padding(horizontal = 14.dp, vertical = 8.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) { Text(longName(t)?.let { "${t.code} · $it" } ?: t.code, color = if (on) InverseText else PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        COURT -> {
                            WizardHeading("The Court", courtHeading(type, parsed.number, parsed.year, typeLabel))
                            val sg = courtSug
                            if (courtPhase == 2 && sg == null) {
                                LegumSecondaryButton("Try Again", { error = null; tries++ })
                            } else if (courtPhase == 0 || sg == null) {
                                Busy("Reading Your Diary Courts")
                                repeat(3) { Shimmer(Modifier.fillMaxWidth().height(60.dp).padding(bottom = 10.dp)) }
                                Shimmer(Modifier.fillMaxWidth(0.7f).height(48.dp))
                            } else if (courtPhase == 1) {
                                Busy("Keeping Courts That Hear $type")
                                val kept = (sg.courtsMine + sg.courtsOther).take(6)
                                kept.forEach { c ->
                                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(8.dp)).background(AccentInk).padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(c.label, color = InverseText, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Text(type, color = InverseText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                // The server names only how many courts it kept out: that many grey rows slide away.
                                var gone by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { delay(450); gone = true }
                                repeat(minOf(sg.hidden, 5)) {
                                    AnimatedVisibility(!gone, exit = shrinkVertically(tween(500)) + fadeOut(tween(300)) + slideOutHorizontally(tween(400)) { -it / 5 }) {
                                        Box(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(38.dp).clip(RoundedCornerShape(8.dp)).background(Surface1).border(1.dp, BorderColor, RoundedCornerShape(8.dp)))
                                    }
                                }
                            } else {
                                val (mineLabel, nearLabel) = courtGroupLabels(sg, cq.isNotBlank())
                                if (dist.isNullOrBlank()) Text("Choose The District To See Its Courts", color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                                else {
                                if (sg.any && cq.isBlank()) Cascade(0) { CourtCard(SuggestCourt(ANY_COURT, anyCourtLabel(dist.orEmpty()), "", 0), court == ANY_COURT, "Searches Every Court Of The District At Once") { court = ANY_COURT; courtLabel = anyCourtLabel(dist.orEmpty()) } }
                                if (sg.courtsMine.isNotEmpty() && cq.isBlank()) {
                                    Text(mineLabel, color = PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                                    sg.courtsMine.forEach { c -> Cascade(0) { CourtCard(c, court == c.code) { court = c.code; courtLabel = c.label } } }
                                }
                                if (sg.courtsOther.isNotEmpty() || cq.isNotBlank()) {
                                    Cascade(200) { Text(nearLabel, color = PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)) }
                                    sg.courtsOther.forEach { c -> Cascade(240) { CourtCard(c, court == c.code) { court = c.code; courtLabel = c.label } } }
                                    if (cq.isNotBlank() && sg.courtsOther.isEmpty()) Text("No court matches. Try a district or a part of the name.", color = SecondaryText, fontSize = 13.sp)
                                }
                                if (sg.hidden > 0 && cq.isBlank()) Cascade(320) {
                                    Text(hiddenNote(sg.hidden, typeLabel), color = SecondaryText, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                                Cascade(380) { WizardTextField("Search Another Court", cq, { cq = it }, placeholder = "Court or code") }
                                }
                            }
                        }
                        SEARCH -> courtFailed?.let { f -> CourtFailPanel(f, onRetry = { search() }, onBack = { courtFailed = null; at = if (hc != null) hcRefusedStep(null, typeNeeded) else COURT }) } ?: Column {
                            if (hc != null) {
                                SearchingPanel(caseLabel(type, parsed.number, parsed.year), hc.courts.first().label, hcSearchTicks(type, parsed.number, parsed.year), tick, reduced, title = "Asking The High Court")
                                Text("The court's website takes up to a minute.", color = SecondaryText, fontSize = 13.sp)
                            } else SearchingPanel(caseLabel(type, parsed.number, parsed.year), courtLabel, searchTicks(courtLabel, type, parsed.number, parsed.year, if (court == ANY_COURT) dist.orEmpty() else ""), tick, reduced, court == ANY_COURT)
                            if (found == null && hcFound == null) CourtWaitNote(tryNo) { stopWaiting() }
                        }
                        MATCHES -> {
                            val f = found
                            WizardHeading("Pick The Case", if (f != null) matchesHeader(f.matches.size, f.cached, searchTenths, showSearch?.takeIf { it.included }?.label) else "")
                            if (f != null) {
                                Text(caseSearchNote(f.matches.size, f.cached), color = SecondaryText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp))
                                f.matches.forEachIndexed { i, m ->
                                    Cascade(i * 110) {
                                        Column(
                                            Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Surface1)
                                                .border(if (m.likely) 2.dp else 1.dp, if (m.likely) Lex.colors.success.solid else BorderStrong, RoundedCornerShape(8.dp))
                                                .clickable(enabled = !saving) { lookupCnr(m.cnr) }.padding(14.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(matchParties(m).ifBlank { m.caseNo.ifBlank { m.cnr } }, color = PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                                if (m.likely) Pop(700) {
                                                    Text("Likely", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Lex.colors.success.solid).padding(horizontal = 8.dp, vertical = 3.dp))
                                                }
                                            }
                                            Text(listOf(m.caseNo, matchMeta(m)).filter { it.isNotBlank() }.joinToString(" · "), color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                                            if (m.likely && m.likelyReason.isNotBlank()) Text(m.likelyReason, color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                                        }
                                    }
                                }
                                if (f.matches.isNotEmpty()) Text(
                                    findLine("Picking", showAdd, cost).replace("Picking this case", "Picking a case"),
                                    color = SecondaryText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp),
                                )
                                LegumSecondaryButton(if (f.matches.isEmpty()) "Change The Search" else "None Of These", { error = null; code = null; at = NUMBER }, enabled = !saving)
                            }
                        }
                        CONFIRM -> {
                            WizardHeading("Add This Case", "")
                            val l = lookup
                            val cf = courtFailed
                            val f = hcFound
                            if (l == null && f != null) Cascade(0) {
                                CheckCase(f.title, f.cnr, f.caseType, f.facts.filter { it.second.isNotBlank() }, f.note, !saving) { hcFound = null; error = null; at = NUMBER }
                            }
                            else if (l == null && cf != null) CourtFailPanel(cf, onRetry = { lookupCnr(lastCnr) }, onBack = { courtFailed = null; at = if (found != null) MATCHES else NUMBER })
                            else if (l == null) {
                                Busy("Fetching The Court Record")
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, BorderColor, RoundedCornerShape(12.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Shimmer(Modifier.fillMaxWidth(0.8f).height(22.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Shimmer(Modifier.weight(1f).height(36.dp)); Shimmer(Modifier.weight(1f).height(36.dp)) }
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Shimmer(Modifier.weight(1f).height(36.dp)); Shimmer(Modifier.weight(1f).height(36.dp)) }
                                    Shimmer(Modifier.fillMaxWidth(0.7f).height(36.dp))
                                }
                                CourtWaitNote(tryNo) { stopWaiting() }
                            } else Cascade(0) {
                                CheckCase(l.case.title.ifBlank { l.case.cnr }, l.case.cnr, l.case.caseType, cnrFacts(l.case, BoardDates.today()), cnrAddLine(l.charged), !saving) {
                                    PaidStash.clear(context); lookup = null; error = null; at = if (found != null) MATCHES else NUMBER
                                }
                            }
                        }
                        else -> DonePanel(added?.first?.nextDate, reduced, if (onOpenCase != null && (added?.first?.id ?: 0) > 0) "Open Case" else "Done", hcSays) {
                            val a = added
                            closeIt()
                            if (a != null && onOpenCase != null && a.first.id > 0) onOpenCase(a.first.id)
                        }
                    }
                }
            }
        }
    }
}

// ---- pieces -----------------------------------------------------------------------------------------

/** What was read from the number: dark when the server read it, outlined for what comes next. */
@Composable
private fun Chip(k: String, v: String, dark: Boolean) = key(k + v) {
    Pop {
        Column(
            Modifier.clip(RoundedCornerShape(8.dp)).background(if (dark) AccentInk else Surface1)
                .then(if (dark) Modifier else Modifier.border(1.dp, BorderColor, RoundedCornerShape(8.dp))).padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(k, color = if (dark) InverseText else SecondaryText, fontSize = 11.sp)
            Text(v, color = if (dark) InverseText else PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TypeGroup(text: String, modifier: Modifier = Modifier) =
    Text(text, color = PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(bottom = 8.dp))

@Composable
private fun TypeCard(t: SuggestType, on: Boolean, onClick: () -> Unit) = PickCard(on, onClick) {
    Text(t.code, Modifier.widthIn(min = 58.dp), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    Column(Modifier.weight(1f)) {
        longName(t)?.let { Text(it, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        if (t.count > 0) Text("${t.count} Of Your Cases", fontSize = 13.sp, modifier = Modifier.graphicsLayer { alpha = .75f })
    }
}

/** The case the court gave, before it is added: the same for a District Courts CNR and a High Court find. */
@Composable
private fun CheckCase(title: String, cnr: String, caseType: String, rows: List<Pair<String, String>>, note: String, enabled: Boolean, onNot: () -> Unit) {
    Column {
        Text(title, color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("CNR $cnr" + if (caseType.isNotBlank()) " · $caseType" else "", color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        WizardRows(rows)
        Spacer(Modifier.height(14.dp))
        Text(note, color = SecondaryText, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(14.dp))
        LegumSecondaryButton("Not This Case", onNot, enabled = enabled)
    }
}

@Composable
private fun PickCard(on: Boolean, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val ink = if (on) InverseText else PrimaryText
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) {
        Row(
            Modifier.padding(bottom = 8.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(8.dp)).background(if (on) AccentInk else Surface1)
                .border(1.dp, if (on) AccentInk else BorderStrong, RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}


@Composable
private fun CourtCard(c: SuggestCourt, on: Boolean, meta: String? = null, onClick: () -> Unit) {
    PickCard(on, onClick) {
        Column(Modifier.weight(1f)) {
            Text(c.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            (meta ?: courtMeta(c)).takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp).graphicsLayer { alpha = .75f }) }
        }
        if (on) Icon(Icons.Outlined.Check, contentDescription = "Chosen", modifier = Modifier.size(20.dp))
    }
}

/** A line with a small spinner: what the step is doing. */
@Composable
private fun Busy(text: String) {
    Row(Modifier.padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.4.dp, color = PrimaryText)
        Spacer(Modifier.width(8.dp))
        Text(text, color = PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A grey block with a light sweeping over it (still under reduced motion). */
@Composable
private fun Shimmer(modifier: Modifier, radius: androidx.compose.ui.unit.Dp = 8.dp) {
    val reduced = rememberReducedMotion()
    val x = if (reduced) 0.5f else rememberInfiniteTransition(label = "shimmer").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "x").value
    val base = Surface2; val light = Surface1
    Box(modifier.clip(RoundedCornerShape(radius)).drawBehind {
        drawRect(base)
        drawRect(light.copy(alpha = .8f), topLeft = Offset(size.width * (x * 1.6f - 0.4f), 0f), size = Size(size.width * 0.4f, size.height))
    })
}

/** Content that rises in after [delayMs]: the cascade of lists and cards (at once under reduced motion). */
@Composable
private fun Cascade(delayMs: Int, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) { delay(delayMs.toLong()); a.animateTo(1f, tween(340, easing = WizardEase)) } }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12.dp.toPx() }) { content() }
}

/** A small pop: scales in from 0.8. */
@Composable
private fun Pop(delayMs: Int = 0, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) { delay(delayMs.toLong()); a.animateTo(1f, tween(240, easing = WizardEase)) } }
    Box(Modifier.graphicsLayer { alpha = a.value }.scale(0.8f + 0.2f * a.value)) { content() }
}

/** The search: rings around the scales (the beam sways), the case, a moving bar, four ticks. */
@Composable
private fun SearchingPanel(caseText: String, courtName: String, ticks: List<String>, tick: Int, reduced: Boolean, wide: Boolean = false, title: String = "Searching Court Records") {
    val t = rememberInfiniteTransition(label = "search")
    val ink = AccentInk; val on = InverseText; val gold = DeskYellow
    Column(Modifier.fillMaxWidth().semantics { contentDescription = title }) {
        WizardHeading(title, "")
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            repeat(3) { i ->
                val p = if (reduced) 0.5f else t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, delayMillis = 0, easing = LinearEasing)), label = "ring$i").value
                // Each ring starts 0.6 s after the one before (the phase is offset, not delayed, so all three show at once).
                val ph = (p + i * 0.3333f) % 1f
                Box(Modifier.size(84.dp).graphicsLayer { scaleX = 1f + 1.3f * ph; scaleY = 1f + 1.3f * ph; alpha = if (reduced) 0f else 0.5f * (1f - ph) }.border(2.dp, ink, CircleShape))
            }
            val sway = if (reduced) 0f else t.animateFloat(-6f, 6f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "sway").value
            Box(Modifier.size(84.dp).clip(CircleShape).background(ink), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(44.dp)) {
                    val u = size.width / 24f
                    val st = Stroke(width = 1.5f * u, cap = StrokeCap.Round)
                    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(gold, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), strokeWidth = st.width, cap = StrokeCap.Round)
                    drawCircle(gold, 1.1f * u, Offset(12f * u, 3.6f * u), style = st)
                    line(12f, 4.7f, 12f, 20.5f); line(8.5f, 20.5f, 15.5f, 20.5f)
                    rotate(sway, Offset(12f * u, 7.2f * u)) {
                        line(4f, 7.2f, 20f, 7.2f)
                        listOf(4f to -2.3f, 4f to 2.3f, 20f to -2.3f, 20f to 2.3f).forEach { (x, d) -> line(x, 7.2f, x + d, 13.2f) }
                        listOf(1.4f, 17.4f).forEach { x0 ->
                            line(x0, 13.2f, x0 + 5.2f, 13.2f)
                            drawArc(gold, 0f, 180f, false, Offset(x0 * u, 10.6f * u), Size(5.2f * u, 5.2f * u), style = st)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ink).padding(18.dp)) {
            Text(caseText, color = on, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
            Text(courtName, color = on, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp).graphicsLayer { alpha = .8f })
            if (wide) Text("Up To 30 Seconds", color = on, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp).graphicsLayer { alpha = .8f })
            val x = if (reduced) 0.3f else t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "bar").value
            Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(on.copy(alpha = .25f))) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(4.dp)) {
                    val w = maxWidth
                    Box(Modifier.offset(x = w * (x * 1.45f - 0.45f)).width(w * 0.45f).height(4.dp).background(gold))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        ticks.forEachIndexed { i, label ->
            val done = tick > i; val now = tick == i
            Row(Modifier.padding(bottom = 10.dp).graphicsLayer { alpha = if (done || now) 1f else .45f }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                    if (done) Icon(Icons.Outlined.Check, contentDescription = "Done", tint = Lex.colors.success.solid, modifier = Modifier.size(16.dp))
                    else if (now) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.6.dp, color = PrimaryText)
                }
                Spacer(Modifier.width(10.dp))
                Text(label, color = if (done || now) PrimaryText else SecondaryText, fontSize = 14.sp, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/** The case is added: a green disc that pops, the next hearing, and the way out. */
@Composable
private fun DonePanel(nextDate: String?, reduced: Boolean, label: String, says: String = "", onDone: () -> Unit) {
    val pop = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) pop.animateTo(1f, tween(400, easing = WizardEase)) }
    Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(96.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value }.clip(CircleShape).background(Lex.colors.success.solid), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
        }
        Text("Added To Your Diary", color = PrimaryText, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        BoardDates.parse(nextDate)?.let { Text("Next Hearing ${BoardDates.long(it)}", color = SecondaryText, fontSize = 15.sp) }
        if (says.isNotBlank()) Text(says, color = SecondaryText, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        LegumSecondaryButton(label, onDone)
    }
}
