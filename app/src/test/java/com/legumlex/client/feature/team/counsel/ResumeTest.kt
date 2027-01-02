package com.legumlex.client.feature.team.counsel

import com.legumlex.client.data.team.Line
import com.legumlex.client.data.team.parseProfile
import com.legumlex.client.feature.associate.aboutFields
import com.legumlex.client.feature.board.downloadName
import com.legumlex.client.feature.board.handOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeTest {
    @Test fun aServerWithoutTheResumeStillReads() {
        val p = parseProfile(mapOf("lines" to listOf(mapOf("what" to "Junior", "from" to "Jun 2024", "to" to "Present"))))
        assertNull(p.skills)
        assertFalse(p.fromCv)
        assertEquals("work", p.lines[0].kind)
        assertEquals("", p.lines[0].did)
    }

    @Test fun theNewFieldsAreRead() {
        val p = parseProfile(mapOf("skills" to listOf("Drafting"), "from_cv" to true,
            "lines" to listOf(mapOf("what" to "LL.B.", "kind" to "study"), mapOf("what" to "Junior", "kind" to "work", "did" to "Drafts."))))
        assertEquals(listOf("Drafting"), p.skills)
        assertTrue(p.fromCv)
        assertEquals(listOf("study", "work"), p.lines.map { it.kind })
        assertEquals("Drafts.", p.lines[1].did)
    }

    @Test fun theDatesOfTheThread() {
        assertEquals(Span("2024", "JUN", "To Present", true), span(Line("Junior", "", "June 2024", "Present")))
        assertEquals(Span("2023", "JUL", "To May 2024", false), span(Line("Intern", "", "Jul 2023", "May 2024")))
        assertEquals(Span("2023", null, "2018 To 2023", false), span(Line("LL.B.", "", "2018", "2023", "study")))
        assertEquals(Span("-", null, "", false), span(Line("Junior", "", "", "")))
        assertEquals("Answer By 14 Jan", answerBy("2027-01-14"))
    }

    @Test fun postingSendsKindDidAndSkills() {
        val lines = listOf(Line("Junior", "A", "", "", "work", "Drafts."))
        val f = aboutFields("", "", "", "", "", lines, "Drafting")
        assertEquals("work", f["lines[0][kind]"])
        assertEquals("Drafts.", f["lines[0][did]"])
        assertEquals("Drafting", f["skills"])
        assertFalse(aboutFields("", "", "", "", "", lines).containsKey("skills"))
    }

    @Test fun theCvIsNamedAndItsFaultsAreSaid() {
        assertEquals("CV Harleen Sidhu.pdf", downloadName(cvTitle("Harleen Sidhu")))
        assertEquals("This CV is locked with a password, so it cannot be shown here.", cvFault(SecurityException()))
        assertEquals("This CV cannot be read. The file may be damaged.", cvFault(java.io.IOException()))
    }

    @Test fun aStartClearsWorkingCopiesAndOnlyOldSharedOnes() {
        val cache = kotlin.io.path.createTempDirectory("cv").toFile()
        fun put(path: String) = java.io.File(cache, path).apply { parentFile!!.mkdirs(); writeText("x") }
        val work = put("board/cv/a/CV A.pdf")
        val fresh = put("board/cvshare/CV B.pdf")
        val old = put("board/cvshare/CV C.pdf")
        val earlier = put("board/team_cv_6679.pdf")
        val other = put("board/w1/sheet.pdf")
        val now = System.currentTimeMillis()
        old.setLastModified(now - 90_000_000)
        clearCvLeftovers(cache, now)
        assertFalse(work.exists())
        assertFalse(old.exists())
        assertTrue(fresh.exists())
        assertFalse(earlier.exists())
        assertTrue(other.exists())
        cache.deleteRecursively()
    }

    @Test fun eachOpeningHasItsOwnFileAndClearsTheEarlierOnes() {
        val cache = kotlin.io.path.createTempDirectory("cv").toFile()
        fun write(f: java.io.File) = f.apply { parentFile!!.mkdirs(); writeText("x") }
        val first = write(newCvFile(cache, "CV A.pdf"))
        val shared = write(java.io.File(cache, "board/cvshare/CV A.pdf"))
        clearForCv(cache)
        assertFalse(first.exists())
        assertFalse(shared.exists())
        val second = write(newCvFile(cache, "CV A.pdf"))
        first.parentFile!!.deleteRecursively()   // the closed page's late clean-up
        assertTrue(second.exists())
        cache.deleteRecursively()
    }

    @Test fun aHandOverThatCannotBeDoneIsSaid() {
        var said = 0
        var ran = 0
        val file = java.io.File.createTempFile("team", ".pdf")
        handOver(file, { said++ }) { ran++ }
        handOver(file, { said++ }) { throw java.io.IOException("disk full") }
        file.delete()
        handOver(file, { said++ }) { ran++ }
        assertEquals(1, ran)
        assertEquals(2, said)
    }
}
