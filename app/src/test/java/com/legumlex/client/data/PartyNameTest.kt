package com.legumlex.client.data

import com.legumlex.client.feature.board.parseCase
import org.junit.Assert.assertEquals
import org.junit.Test

class PartyNameTest {
    private val cases = listOf(
        "KULWANT SINGH JUNEJA vs. MANJIT KAUR AWAL & Ors." to "Kulwant Singh Juneja vs. Manjit Kaur Awal & Ors.",
        "GIAN KAUR & ORS." to "Gian Kaur & Ors.",
        "STATE OF PUNJAB" to "State of Punjab",
        "M/S A.B. TRADERS PVT. LTD." to "M/s A.B. Traders Pvt. Ltd.",
        "NHAI" to "NHAI", "UOI" to "UOI", "RAJU" to "Raju",
        "RAM KUMAR S/O SHAM LAL" to "Ram Kumar S/o Sham Lal",
        "D'SOUZA" to "D'Souza",
        "harbans singh" to "Harbans Singh",
    )

    /** The server's own cases (modules/cases/tests/register/board_names.php), one to one: change both together. */
    private val server = listOf(
        "KULWANT SINGH AND OTHERS" to "Kulwant Singh and Others",
        "manjit kaur" to "Manjit Kaur",
        "RAJU" to "Raju",
        "RAM" to "Ram",
        "SAT PAL S/O LOK NATH" to "Sat Pal S/o Lok Nath",
        "Satnam SINGH" to "Satnam Singh",
        "UOI" to "UOI",
        "nhai" to "NHAI",
        "SBI & ORS." to "SBI & Ors.",
        "HDFC BANK LTD" to "HDFC Bank Ltd",
        "STATE OF UP" to "State of UP",
        "J&K BANK" to "J&K Bank",
        "D.A.V. COLLEGE" to "D.A.V. College",
        "M/S RAM LAL & SONS PVT. LTD." to "M/s Ram Lal & Sons Pvt. Ltd.",
        "DR. R.S. BAINS" to "Dr. R.S. Bains",
        "SH. MOHD. ALI" to "Sh. Mohd. Ali",
        "KUMAR-SINGH" to "Kumar-Singh",
        "O'BRIEN" to "O'Brien",
        "RAM'S WIFE" to "Ram's Wife",
        "McDonald INDIA" to "McDonald India",
        "State of Punjab" to "State of Punjab",
        "Gurdeep Singh and 2 Others" to "Gurdeep Singh and 2 Others",
        "XXXXXXX" to "XXXXXXX",
        "R" to "R",
        "" to "",
        "1) ASHA RAO\n2) BHUPINDER RAO" to "1) Asha Rao\n2) Bhupinder Rao",
        "ਗੁਰਪ੍ਰੀਤ ਸਿੰਘ" to "ਗੁਰਪ੍ਰੀਤ ਸਿੰਘ",
        "EVIDENCE" to "Evidence",
        "RENT" to "Rent",
        "BAIL" to "Bail",
        "ARGUMENTS/ORDERS" to "Arguments/Orders",
        "STATEMENT U/S 313 CRPC" to "Statement U/s 313 CRPC",
        "PW EVIDENCE" to "PW Evidence",
        "OFFENCE UNDER IPC" to "Offence under IPC",
    )

    @Test fun asTheServerShowsThem() = server.forEach { (raw, shown) ->
        assertEquals(raw, shown, partyName(raw)); assertEquals("twice: $shown", shown, partyName(shown))
    }

    @Test fun capitalsAndSmallLettersBecomeNames() = cases.forEach { (raw, shown) -> assertEquals(raw, shown, causeTitle(raw)) }

    @Test fun whatIsAlreadyRightStays() =
        (cases.map { it.second } + listOf("ICICI Bank Ltd.", "PSPCL", "HDFC Bank", "McKenna", "XXXXXXX")).forEach { assertEquals(it, causeTitle(it)) }

    @Test fun aTitleThatIsTheNumberIsLeftAlone() {
        assertEquals("MACT/901/2022", causeTitle("MACT/901/2022", "MACT/901/2022", "PBPT030009012022"))
        val c = parseCase(mapOf("id" to 1.0, "title" to "GIAN KAUR v. UOI", "petitioner" to "GIAN KAUR", "respondent" to "UOI"))
        assertEquals(listOf("Gian Kaur v. UOI", "Gian Kaur", "UOI"), listOf(c.title, c.petitioner, c.respondent))
    }
}
