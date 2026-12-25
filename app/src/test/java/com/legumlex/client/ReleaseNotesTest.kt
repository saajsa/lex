package com.legumlex.client

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The owner's rule of 25 Dec 2026: no release without its changelog heading and its release note, matched by version code. */
class ReleaseNotesTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/CHANGELOG.md").isFile }

    @Test fun thisVersionHasItsChangelogAndReleaseNote() {
        val gradle = File(root, "app/build.gradle.kts").readText()
        val code = Regex("""versionCode\s*=\s*(\d+)""").find(gradle)!!.groupValues[1].toInt()
        val name = Regex("""versionName\s*=\s*"([^"]+)"""").find(gradle)!!.groupValues[1]

        val headings = File(root, "docs/CHANGELOG.md").readLines().filter { it.startsWith("## ") && "($code)" in it }
        assertEquals("docs/CHANGELOG.md needs one heading with ($code)", 1, headings.size)

        val notes = File(root, "docs/release-notes").listFiles { f -> f.extension == "md" }!!.filter { "($code)" in it.useLines { l -> l.firstOrNull().orEmpty() } }
        assertEquals("docs/release-notes needs one file whose first line has ($code)", 1, notes.size)

        // The line in brackets under the text says where it was read; it is not on Google Play.
        val whatsNew = notes[0].readText().replace("\r\n", "\n").substringAfter("\n## What's New\n", "").substringBefore("\n## ").substringBefore("\n(As on Google Play").trim()
        assertTrue("What's New is ${whatsNew.length} characters; Google Play takes 1 to 500", whatsNew.length in 1..500)

        // 19 went out as 0.9.4 on Google Play with 0.9.3 inside; from 20 on the names must agree.
        if (code > 19) {
            assertTrue("The changelog heading must read $name ($code)", headings[0].startsWith("## $name ($code)"))
            assertEquals("The release note's first line", "# $name ($code)", notes[0].readLines().first().trim())
            assertEquals("The release note's file name", "$name.md", notes[0].name)
        }
    }
}
