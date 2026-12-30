package com.legumlex.client.data

/**
 * A party's name as it is SHOWN (REQ-163, owner: "display in proper case irrespective of the case it is entered in"). Display only:
 * never send the result back. A port of the server's board_party_name() (modules/board/helpers/board_helper.php): change both together.
 * Word by word, so a name the server already sends right is left as it is: a word typed in both cases is never touched.
 */
private val CAPITALS = ("nhai uoi sbi rbi pnb lic icici idbi uco sidbi ifci iffco epfo epf esic esi cbi nia ed eci sebi irdai trai ongc " +
    "iocl ioc hal itc gail sail bhel fci huda gmada glada puda hsiidc psiec pseb cbse cisce ugc aicte aiims pgi pgimer iit iim nit iti dav " +
    "upsc uhbvn uhbvnl dhbvn dhbvnl itbp cisf icai icsi isro drdo aiadmk aap fir huf ngo psu llp usa uae uk up ut ap " +
    "sho adgp igp ig dig asi eo deo beo xen adc ceo gm ito acit rto ii iii iv acjm jmic jmfc adj asj acj ipc bsa pocso uapa rera ia adr").split(' ').toSet()

/** No vowel, and still a word: Sh., Kr., Ltd. */
private val WORDS = "sh shr smt mst mr mrs ms dr st sr jr kr md mhd lt br brg cdr sgt pt ltd pvt thr bldg vs pb jt dy th nd rd".split(' ').toSet()
private val SMALL = "of the and for in on at by to or as from with through under".split(' ').toSet()

private val PEEL = Regex("""^([^\p{L}\p{N}]*)(.*?)([^\p{L}\p{N}]*)$""")
private val SHORT_SLASH = Regex("""^(\p{L}{1,2})/(\p{L}{1,2})$""")
private val JOINTS = Regex("""[\-&/,(]""")
private val PIECES = Regex("""\s+|\S+""")
private val LETTER_RUN = Regex("""[\p{L}\p{M}]+""")
private val LETTER = Regex("""\p{L}""")

private fun title(s: String) = s.lowercase().replaceFirstChar { it.titlecaseChar() }

private fun word(w: String, first: Boolean): String {
    val (lead, core, tail) = PEEL.matchEntire(w)?.destructured ?: return w
    if (core.isEmpty()) return w
    // M/S and S/O keep a small end; KUMAR-SINGH, J&K and RAM/SHAM are words of their own.
    SHORT_SLASH.matchEntire(core)?.destructured?.let { (a, b) -> return lead + title(a) + "/" + b.lowercase() + tail }
    if (JOINTS.containsMatchIn(core)) {
        val out = StringBuilder()
        var from = 0
        JOINTS.findAll(core).forEach { out.append(word(core.substring(from, it.range.first), true)).append(it.value); from = it.range.last + 1 }
        return lead + out.append(word(core.substring(from), true)) + tail
    }
    val low = core.lowercase()
    val up = core.uppercase()
    // No letters with a case; typed in both; XXXXXXX, a name the court hides.
    if (low == up || (core != low && core != up) || (core.length >= 3 && core[0].isLetter() && core.all { it == core[0] })) return w
    if (!first && low in SMALL) return lead + low + tail
    if (low in CAPITALS || core.any { it.isDigit() } || (low !in WORDS && low.length in 2..6 && low.all { it.isLetter() && it !in "aeiouy" })) return lead + up + tail
    // S.S. by its letters, O'BRIEN by its parts, but WIFE'S.
    val owns = core.endsWith("'s", ignoreCase = true)
    return lead + LETTER_RUN.replace(if (owns) core.dropLast(2) else core) { title(it.value) } + (if (owns) "'s" else "") + tail
}

fun partyName(text: String): String = text.split('\n').joinToString("\n") { line ->
    var first = true
    PIECES.findAll(line).joinToString("") { m ->
        word(m.value, first).also { first = first && !LETTER.containsMatchIn(m.value) }
    }
}

private val VERSUS = Regex("""\s+(?:v\.?|vs\.?|v/s)\s+""", RegexOption.IGNORE_CASE)

private fun bare(s: String) = s.filterNot { it.isWhitespace() }.lowercase()

/**
 * A cause title, each side cased on its own and the server's "v." kept as sent. A title that only repeats the case number or CNR
 * (the server's fallback) is left as it is.
 */
fun causeTitle(title: String, vararg numbers: String): String {
    if (numbers.any { it.isNotBlank() && bare(it) == bare(title) }) return title
    val v = VERSUS.find(title) ?: return partyName(title)
    return partyName(title.substring(0, v.range.first)) + v.value + partyName(title.substring(v.range.last + 1))
}
