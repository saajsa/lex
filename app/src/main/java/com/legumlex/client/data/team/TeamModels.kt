package com.legumlex.client.data.team

import com.legumlex.client.feature.board.int
import com.legumlex.client.feature.board.intOrNull
import com.legumlex.client.feature.board.list
import com.legumlex.client.feature.board.map
import com.legumlex.client.feature.board.str
import com.legumlex.client.feature.board.strOrNull

// What the team's routes send (reports/req177-api.md), read from loose maps. Words and states are the server's.

private fun Any?.bool() = this == true
private fun Any?.strings(): List<String> = (this as? List<*>)?.mapNotNull { (it as? String)?.takeIf(String::isNotBlank) }.orEmpty()
/** Null when the field is absent or null (a JSON object only). */
private fun <T> Any?.obj(f: (Map<String, Any?>) -> T): T? = map().takeIf { it.isNotEmpty() }?.let(f)

/** [kind] is "work" or "study"; [did] one sentence, '' for study (REQ-184). */
data class Line(val what: String, val where: String, val from: String, val to: String, val kind: String = "work", val did: String = "")
data class Profile(val about: String, val city: String, val courts: List<String>, val languages: List<String>, val worksIn: List<String>, val lines: List<Line>,
    /** Null: a server without the resume (REQ-184), so its fields are not offered. */ val skills: List<String>? = null, val fromCv: Boolean = false)
data class Bar(val council: String, val number: String)
data class Sees(val cases: Boolean, val list: Boolean, val orders: Boolean)
data class Permissions(val access: Boolean, val list: Boolean, val orders: Boolean)

/** [member] is the membership (for the acts); [person] is for the files. */
data class Person(
    val member: Int, val person: Int, val name: String, val role: String, val roleName: String, val photo: Boolean, val cv: Boolean,
    val email: String, val mobile: String, val mobileConfirmed: Boolean, val profile: Profile, val bar: Bar?, val marks: List<String>,
)

data class Holder(val name: String, val number: String, val photo: Boolean, val clientId: Int)
data class Places(val inUse: Int, val of: Int, val canAccept: Boolean, val say: String)
data class Application(val person: Person, val anotherRole: Boolean, val asksFor: String, val asksForName: String, val appliedAt: String, val openUntil: String, val willSee: Sees)
data class LeaveHearing(val date: String, val title: String, val caseNo: String, val court: String)
data class Resignation(
    val person: Person, val since: String, val lastDay: String, val note: String, val over: Boolean, val accepted: Boolean,
    /** speak | later | null. */
    val answer: String?, val laterDay: String?, val canAccept: Boolean, val canSpeak: Boolean, val canLater: Boolean, val hearings: List<LeaveHearing>,
)
data class TeamPerson(val person: Person, val since: String, val openedAt: String?, /** open | access_closed | no_place | rest */ val state: String, val takingLeave: Boolean, val permissions: Permissions, val canSet: Boolean)
data class TeamView(
    val holder: Holder, /** open | reading | closed */ val state: String, val say: String, val places: Places, val link: String?, val waiting: Int,
    val applications: List<Application>, val resignations: List<Resignation>, val people: List<TeamPerson>,
)

fun parseProfile(d: Map<String, Any?>) = Profile(
    d["about"].str(), d["city"].str(), d["courts"].strings(), d["languages"].strings(), d["works_in"].strings(),
    d["lines"].list().map { Line(it["what"].str(), it["where"].str(), it["from"].str(), it["to"].str(), if (it["kind"] == "study") "study" else "work", it["did"].str()) },
    if (d.containsKey("skills")) d["skills"].strings() else null, d["from_cv"] == true,
)
private fun bar(d: Map<String, Any?>) = d["bar"].obj { Bar(it["council"].str(), it["number"].str()) }
fun parsePerson(d: Map<String, Any?>) = Person(
    d["member"].int(), d["person"].int(), d["name"].str(), d["role"].str(), d["role_name"].str(), d["photo"].bool(), d["cv"].bool(),
    d["email"].str(), d["mobile"].str(), d["mobile_confirmed"] != false, parseProfile(d["profile"].map()), bar(d), d["marks"].strings(),
)
fun parseSees(d: Map<String, Any?>) = Sees(d["cases"].bool(), d["list"].bool(), d["orders"].bool())
private fun hearings(v: Any?) = v.list().map { LeaveHearing(it["date"].str(), it["title"].str(), it["case_no"].str(), it["court"].str()) }

/** `GET team`, and the `team` inside the answer of each act. */
fun parseTeam(d: Map<String, Any?>): TeamView {
    val t = d["team"].map().ifEmpty { d }
    val h = t["holder"].map()
    val p = t["places"].map()
    return TeamView(
        Holder(h["name"].str(), h["number"].str(), h["photo"].bool(), h["client_id"].int()),
        t["state"].str(), t["say"].str(), Places(p["in_use"].int(), p["of"].int(), p["can_accept"].bool(), p["say"].str()), t["link"].strOrNull(), t["waiting"].int(),
        t["applications"].list().map { Application(parsePerson(it), it["another_role"].bool(), it["asks_for"].str(), it["asks_for_name"].str(), it["applied_at"].str(), it["open_until"].str(), parseSees(it["will_see"].map())) },
        t["resignations"].list().map {
            val can = it["can"].map()
            Resignation(parsePerson(it), it["since"].str(), it["last_day"].str(), it["note"].str(), it["over"].bool(), it["accepted"].bool(), it["answer"].strOrNull(), it["later_day"].strOrNull(), can["accept"].bool(), can["speak"].bool(), can["later"].bool(), hearings(it["hearings"]))
        },
        t["people"].list().map {
            val pm = it["permissions"].map()
            TeamPerson(parsePerson(it), it["since"].str(), it["opened_at"].strOrNull(), it["state"].str(), it["taking_leave"].bool(), Permissions(pm["access"].bool(), pm["list"].bool(), pm["orders"].bool()), it["can_set"].bool())
        },
    )
}

// --- The associate ---

data class MePerson(val id: Int, val name: String, val email: String, /** code | counsel */ val signedInBy: String, val state: String, val photo: Boolean, val profile: Profile, val mobile: String, val mobileConfirmed: Boolean, val askMobile: Boolean)
data class Workspace(
    val member: Int, val clientId: Int, val counsel: String, val photo: Boolean, val role: String, val roleName: String,
    /** open | reading | applied | awaiting_acceptance | closed */ val state: String,
    val open: Boolean, val why: String, val say: String, val readUntil: String?, val sees: Sees?, val asked: String?, val askedName: String?,
    val appliedAt: String?, val since: String?, val lastDay: String?, val canWithdraw: Boolean, val canResign: Boolean, val canResignation: Boolean, val canAnotherRole: Boolean,
)
data class Service(val counsel: String, val role: String, val roleName: String, val from: String, val to: String)
data class Deletion(val askedAt: String?, val serving: Boolean, val say: String)
/** REQ-184: the counsel's Personal Workspace, for its card. */
data class Own(val name: String, val listedToday: Int?, val cases: Int?)
fun parseOwn(v: Any?): Own? = v.obj { Own(it["name"].str(), it["listed_today"].intOrNull(), it["cases"].intOrNull()) }

data class Me(val person: MePerson?, val say: String, val workspaces: List<Workspace>, val service: List<Service>, val deletion: Deletion, val own: Own? = null)

fun parseDeletion(d: Map<String, Any?>) = Deletion(d["asked_at"].strOrNull(), d["serving"].bool(), d["say"].str())
fun parseWorkspace(w: Map<String, Any?>): Workspace {
    val can = w["can"].map()
    return Workspace(
        w["member"].int(), w["client_id"].int(), w["counsel"].str(), w["photo"].bool(), w["role"].str(), w["role_name"].str(), w["state"].str(), w["open"].bool(), w["why"].str(), w["say"].str(),
        w["read_until"].strOrNull(), w["sees"].obj(::parseSees), w["asked"].strOrNull(), w["asked_name"].strOrNull(), w["applied_at"].strOrNull(), w["since"].strOrNull(), w["last_day"].strOrNull(),
        can["withdraw"].bool(), can["resign"].bool(), can["resignation"].bool(), can["another_role"].bool(),
    )
}
fun parseMe(d: Map<String, Any?>) = Me(
    d["person"].obj { MePerson(it["id"].int(), it["name"].str(), it["email"].str(), it["signed_in_by"].str(), it["state"].str(), it["photo"].bool(), parseProfile(it["profile"].map()), it["mobile"].str(), it["mobile_confirmed"].bool(), it["ask_mobile"].bool()) },
    d["say"].str(), d["workspaces"].list().map(::parseWorkspace),
    d["service"].list().map { Service(it["counsel"].str(), it["role"].str(), it["role_name"].str(), it["from"].str(), it["to"].str()) },
    parseDeletion(d["deletion"].map()), parseOwn(d["own"]),
)

data class Attached(val person: Int?, val onFile: Boolean, val canRemove: Boolean, val reading: String?)
data class AssocProfile(
    val name: String, val email: String, val mobile: String, val mobileConfirmed: Boolean, val byCode: Boolean,
    val photo: Attached, val cv: Attached, val about: Profile, val bar: Bar?, val cardOnFile: Boolean,
)
private fun attached(d: Map<String, Any?>) = Attached(d["person"].intOrNull(), d["on_file"].bool(), d["can_remove"].bool(), d["reading"].strOrNull())
fun parseAssocProfile(d: Map<String, Any?>): AssocProfile {
    val m = d["mobile"].map()
    return AssocProfile(d["name"].str(), d["email"].str(), m["number"].str(), m["confirmed"].bool(), m["by_code"].bool(), attached(d["photo"].map()), attached(d["cv"].map()), parseProfile(d["about"].map()), bar(d), d["bar"].map()["card_on_file"].bool())
}

data class LeaveState(
    val member: Int, val counsel: String,
    /** none | only_you | given | speak | later_asked | accepted | awaiting_acceptance */ val state: String,
    val say: String, val lastDay: String?, val note: String, val laterDay: String?, val hiddenUntil: String?, val firstDay: String?, val latestDay: String?,
    val canGive: Boolean, val canTakeBack: Boolean, val canAnswer: Boolean, val hearings: List<LeaveHearing>?,
)
fun parseLeave(d: Map<String, Any?>): LeaveState {
    val can = d["can"].map()
    return LeaveState(
        d["member"].int(), d["counsel"].str(), d["state"].str(), d["say"].str(), d["last_day"].strOrNull(), d["note"].str(), d["later_day"].strOrNull(), d["hidden_until"].strOrNull(), d["first_day"].strOrNull(), d["latest_day"].strOrNull(),
        can["give"].bool(), can["take_back"].bool(), can["answer"].bool(), if (d["hearings"] is List<*>) hearings(d["hearings"]) else null,
    )
}

/** What a sent code looks like (`code` of sign in, and of a changed mobile). [smsIn] is the seconds until the SMS may be asked for, null for none. */
data class Code(val number: String, val sent: Boolean, val seconds: Int, val smsIn: Int?, val mayWait: Boolean)
fun parseCode(v: Any?): Code? = v.obj { Code(it["number"].str(), it["code_sent"] != false, it["seconds"].int(), it["sms_in"].intOrNull(), it["may_wait"].bool()) }

/** One step of applying from a join link; [form] is read by the step's own screen. */
data class JoinView(
    val holderId: Int, val holderName: String, val holderPhoto: Boolean, val role: String, val roleName: String, val withCounselAccount: Boolean,
    val steps: List<String>, val step: String, val number: Int, val personId: Int?, val personName: String, val personPhoto: Boolean, val form: Map<String, Any?>, val message: String,
)
fun parseJoin(d: Map<String, Any?>): JoinView {
    val h = d["holder"].map()
    val p = d["person"].map()
    return JoinView(
        h["client_id"].int(), h["name"].str(), h["photo"].bool(), d["role"].str(), d["role_name"].str(), d["with_counsel_account"].bool(),
        d["steps"].strings(), d["step"].str(), d["number"].int(), p["id"].intOrNull(), p["name"].str(), p["photo"].bool(), d["form"].map(), d["message"].str(),
    )
}

/** `board/summary`'s `team` block for the counsel: the button's count. Null: no Team button. */
fun parseTeamWaiting(v: Any?): Int? = v.obj { it }?.takeIf { it["on"] == true }?.let { it["waiting"].int() }

/** `board/summary?w=`'s head and tabs, for an associate's (or serving counsel's) view of one workspace. */
data class BoardTeam(val clientId: Int, val member: Int, val counsel: String, val photo: Boolean, val role: String, val roleName: String, val sees: Sees, val print: Boolean, val lastDay: String?, val readUntil: String?)
fun parseBoardTeam(v: Any?): BoardTeam? = v.obj { it }?.takeIf { it["client_id"] != null }?.let {
    val s = it["sees"].map()
    BoardTeam(it["client_id"].int(), it["member"].int(), it["counsel"].str(), it["photo"].bool(), it["role"].str(), it["role_name"].str(), parseSees(s), s["print"].bool(), it["last_day"].strOrNull(), it["read_until"].strOrNull())
}
