package com.legumlex.client.feature.counsel

import com.legumlex.client.ui.components.digitsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnrolmentBlocksTest {
    @Test fun key_follows_the_year_for_punjab_and_haryana() {
        assertEquals("P/123/2015", enrolKey("PH", "123", "", "2015"))
        assertEquals("PH/4/2021", enrolKey("P", "0004", "", "2021"))
        assertEquals("P/9/2018", enrolKey("p", "9", "", "2018"))
        assertEquals("PH/9/2019", enrolKey("P", "9", "", "2019"))
    }

    @Test fun suffix_is_kept_and_other_prefixes_stay() {
        assertEquals("P/123-A/2015", enrolKey("P", "123", "-a", "2015"))
        assertEquals("P/5-(SEN)/2010", enrolKey("P", "5", "(sen)", "2010"))
        assertEquals("D/77/2012", enrolKey("D", "77", "", "2012"))
    }

    @Test fun incomplete_blocks_give_no_key() {
        assertEquals("", enrolKey("", "1", "", "2015"))
        assertEquals("", enrolKey("P", "", "", "2015"))
        assertEquals("", enrolKey("P", "1", "", "15"))
    }

    @Test fun a_standard_number_reads_back_into_blocks() {
        assertEquals(EnrolParts("PH", "4", "", "2021"), enrolParse("PH/4/2021"))
        assertEquals(EnrolParts("P", "123", "A", "2015"), enrolParse("p/123-a/2015"))
        assertNull(enrolParse("P123"))
        assertNull(enrolParse("P/12/15"))
    }

    @Test fun fill_sets_blocks_and_fields_send_the_standard_form() {
        val f = mutableMapOf<String, String>()
        enrolFill(f, "PH/4/2021", "")
        assertEquals("PH", f["enrol_code"])
        val out = enrolFields(f, false, "yes")
        assertEquals("PH/4/2021", out["enrollment_number"])
        assertEquals("4", out["enrol_number"]); assertEquals("2021", out["enrol_year"])
        assertEquals("Bar Council of Punjab & Haryana", out["state_bar_council"])
        assertEquals("yes", out["roll_choice"])
        assertFalse(enrolFields(f, false, "").containsKey("roll_choice"))
    }

    @Test fun other_prefix_uses_the_typed_council_and_locked_sends_only_the_number() {
        val f = mutableMapOf<String, String>()
        enrolFill(f, "D/77/2012", "Bar Council of Delhi")
        assertEquals("D", f["enrol_code"])
        assertEquals("Bar Council of Delhi", enrolCouncilOf(f))
        assertEquals(mapOf("enrollment_number" to "D/77/2012"), enrolFields(f, true, "yes"))
    }

    @Test fun roll_match_is_read_without_an_address() {
        val a = rollOf(mapOf("match" to mapOf("name" to "Asha Rani", "station" to "Chandigarh", "district" to "Chandigarh", "state" to "Chandigarh"), "claimed" to false, "list" to "Oct 2023"))
        assertEquals("Asha Rani", a.match?.name); assertEquals("Oct 2023", a.list); assertFalse(a.claimed)
    }

    @Test fun roll_null_match_and_claimed() {
        assertNull(rollOf(mapOf("match" to null, "claimed" to false, "list" to "Oct 2023")).match)
        val c = rollOf(mapOf("match" to null, "claimed" to true))
        assertTrue(c.claimed); assertNull(c.match)
    }

    @Test fun flow_claimed_goes_to_type_with_the_claim_line_and_not_on_roll_is_marked() {
        val fl = EnrolFlow()
        fl.applyRoll(RollAnswer(null, true, ""))
        assertEquals(SUB_PLACE, fl.sub); assertEquals("Already Claimed: Add Certificate To Claim", fl.note); assertEquals("", fl.choice)
        fl.applyRoll(RollAnswer(null, false, "Oct 2023"))
        assertEquals("not_on_roll", fl.choice); assertEquals("Not On Roll (List Of Oct 2023)", fl.note)
        fl.applyRoll(RollAnswer(RollMatch("A", "S", "D", "Punjab"), false, ""))
        assertEquals(SUB_MATCH, fl.sub)
        assertTrue(fl.back()); assertEquals(SUB_NUMBER, fl.sub); assertFalse(fl.back())
    }

    @Test fun yes_fills_and_not_me_does_not() {
        val f = mutableMapOf("full_name" to "")
        val fl = EnrolFlow(); fl.applyRoll(RollAnswer(RollMatch("Asha Rani", "Mohali", "SAS Nagar", "Punjab"), false, ""))
        fl.yes(f, false)
        assertEquals("Asha Rani", f["full_name"]); assertEquals("Punjab", f["state"]); assertEquals("yes", fl.choice)
        val g = mutableMapOf<String, String>(); val n = EnrolFlow(); n.applyRoll(RollAnswer(RollMatch("X", "", "", "Punjab"), false, ""))
        n.notMe(g, false); assertEquals("not_me", n.choice); assertNull(g["full_name"])
        fl.notMe(f, false); assertEquals("", f["full_name"]); assertEquals("", f["state"]); assertEquals("", fl.station)
    }

    @Test fun limited_or_offline_lookup_means_type_instead_but_bad_number_does_not() {
        assertTrue(rollLimited(CounselRefused("rate_limited", "", "Try later")))
        assertTrue(rollLimited(CounselRefused("", "", "offline")))
        assertFalse(rollLimited(CounselRefused("bad_number", "", "Check the number")))
        val fl = EnrolFlow(); fl.typeInstead()
        assertEquals(SUB_PLACE, fl.sub); assertEquals("Try Again Later", fl.note); assertNotNull(fl.noteInfo)
    }

    @Test fun changing_the_number_clears_what_the_last_match_filled() {
        val f = mutableMapOf("full_name" to "")
        val fl = EnrolFlow(); fl.applyRoll(RollAnswer(RollMatch("Asha Rani", "Mohali", "SAS Nagar", "Punjab"), false, ""))
        fl.yes(f, false)
        fl.reset(f, false)
        assertEquals("", f["full_name"]); assertEquals("", f["state"]); assertEquals("", f["district"]); assertEquals("", fl.station)
        f["full_name"] = "Typed"; fl.reset(f, false)
        assertEquals("Typed", f["full_name"])
    }

    @Test fun a_whole_pasted_number_fills_every_series_form() {
        assertEquals(EnrolParts("PH", "1234", "", "2021"), enrolPaste("PH/1234/2021"))
        assertEquals(EnrolParts("P", "52", "A", "1949"), enrolPaste(" p / 52-A / 1949 "))
        assertEquals(EnrolParts("P", "777", "TRF-9", "2015"), enrolPaste("P/777-TRF-9/2015"))
        assertEquals(EnrolParts("P", "5", "(SEN)", "2010"), enrolPaste("P/5-(SEN)/2010"))
        assertNull(enrolPaste("1234")); assertNull(enrolPaste("PH/12"))
    }

    @Test fun box_input_is_cleaned() {
        assertEquals("MAH", codeOf("mah1/")); assertEquals("TRF-9", seriesOf("trf-9 "))
        assertEquals("2021", digitsOf("20a21999", 4)); assertEquals("", digitsOf("", 6))
        assertEquals("9876543210", digitsOf("+91 98765 43210", 10, tail = true))
        assertEquals("1234", digitsOf("12", 4).let { digitsOf(it + "34", 4) })
    }
}
