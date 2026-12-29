package com.legumlex.client.feature.counsel

// REQ-158: counsel sign up inside the entry window, the decisions with no screen in them. The wording is the web window's.

/** The screens of counsel sign up; [step] is where each sits on the step line (5 = done). */
enum class CounselScreen(val step: Int) {
    Intro(0), Enrol(1), Practice(2), Mobile(3), Code(3), Confirm(4), Welcome(5), Verify(5), Sent(5), Client(0),
}

internal val COUNSEL_STEPS = listOf("Google account", "Enrolment", "Where you practise", "Mobile", "Confirm and open")

/** One step back inside the sign up; null: Back leaves it (the draft is kept on the server). */
internal fun counselBack(s: CounselScreen): CounselScreen? = when (s) {
    CounselScreen.Practice -> CounselScreen.Enrol
    CounselScreen.Mobile -> CounselScreen.Practice
    CounselScreen.Code, CounselScreen.Confirm -> CounselScreen.Mobile
    else -> null
}

/** A tap on an answered node of the step line. */
internal fun counselNode(i: Int): CounselScreen? =
    listOf(null, CounselScreen.Enrol, CounselScreen.Practice, CounselScreen.Mobile, CounselScreen.Confirm).getOrNull(i)

/** What the first screen offers under the server's words, by the outcome of the first check. */
enum class IntroWay { None, SignIn, ClientFirst, Resubmit }

internal fun introWay(outcome: String): IntroWay = when (outcome) {
    "client", "counsel", "pending" -> IntroWay.SignIn
    "client_first" -> IntroWay.ClientFirst
    "rejected" -> IntroWay.Resubmit
    else -> IntroWay.None
}

/** What the roll's answer for a number means: the card to confirm, or on to the practice with [said] and the choice to send. */
internal data class RollStep(val hit: RollMatch? = null, val choice: String = "", val said: String = "")

internal fun rollStep(a: RollAnswer): RollStep = when {
    a.claimed -> RollStep(said = "This number already has an account. If it is yours, add your certificate after signing up.")
    a.match != null -> RollStep(hit = a.match)
    else -> RollStep(choice = "not_on_roll", said = "Not on our Bar Council list. Type your details; your certificate confirms them.")
}

/** Yes, this is me: the list's name (unless fixed) and place fill the fields. */
internal fun rollFill(f: MutableMap<String, String>, m: RollMatch, nameLocked: Boolean) {
    if (!nameLocked) f["full_name"] = m.name
    if (m.state.isNotBlank()) { f["state"] = m.state; f["district"] = m.district }
    f["station"] = m.station
}

/** Why the number step cannot go on, or "". */
internal fun enrolProblem(f: Map<String, String>): String = when {
    enrolKeyOf(f).isEmpty() -> "Please give the State Bar Code, the Roll No. and the Year."
    !isPhCode(enrolPrefixOf(f)) && f["enrol_code"].orEmpty().isNotEmpty() && enrolCouncilOf(f).isEmpty() -> "Please name the state bar council."
    else -> ""
}

/** Where a refused submit goes back to; null stays on Confirm. */
internal fun refusedScreen(code: String, field: String): CounselScreen? = when {
    code == "review" || field in setOf("enrollment_number", "bar_number", "bar_number_taken") -> CounselScreen.Enrol
    field in setOf("full_name", "state", "district", "pan_number", "pan_taken") -> CounselScreen.Practice
    field in setOf("phonenumber", "phone_verify", "phone_taken") -> CounselScreen.Mobile
    else -> null
}

/** +919876543210 as +91 98765 43210. */
internal fun shownPhone(n: String): String = Regex("^\\+91(\\d{5})(\\d{5})$").find(n)?.let { "+91 ${it.groupValues[1]} ${it.groupValues[2]}" } ?: n
