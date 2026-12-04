package com.legumlex.client.feature.desk

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * REQ-066: DeskViewModel's start (init { go { ... } }) runs at once on Main.immediate, inside the constructor; for a signed-in
 * lead's account entry it docks before its first suspension and reads fields such as offerFee. A field declared below that init
 * is still null then, and DeskUi.copy throws. The init must therefore stay below every property of the class.
 * (No Robolectric here, so the order is checked in the source.)
 */
class DeskInitOrderTest {
    @Test fun startRunsAfterEveryProperty() {
        val file = java.io.File("src/main/java/com/legumlex/client/feature/desk/DeskViewModel.kt")
        assertTrue("DeskViewModel.kt not found from ${java.io.File(".").absolutePath}", file.isFile)
        val lines = file.readLines()
        val classStart = lines.indexOfFirst { it.startsWith("class DeskViewModel(") }
        val companion = lines.indexOfFirst { it.startsWith("    companion object") }
        val body = lines.subList(classStart, if (companion > classStart) companion else lines.size)
        val start = body.indexOfFirst { it.trimStart().startsWith("init { go {") }
        assertTrue("the init { go { ... } } start is missing", start >= 0)
        val prop = Regex("^    (private |internal |protected )?(val|var|lateinit var) \\w+")
        val after = body.drop(start + 1).filter { prop.containsMatchIn(it) && !it.contains(" get()") }
        assertTrue("properties declared after the start would be null when it runs: $after", after.isEmpty())
    }
}
