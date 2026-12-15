package com.legumlex.client.feature.board

import android.content.Context

/**
 * REQ-112 A1: a paid CNR lookup (kept 2 hours by the server) survives rotation, a dismissed
 * wizard and a dead process, so Add This Case never asks the counsel to pay again.
 * Plain strings only (no JSON library) so the encoding is unit-testable.
 */
object PaidStash {
    private const val SEP = '\u001F'
    private const val KEEP_MS = 100L * 60 * 1000 // the server keeps it 120 min; stop short of the edge

    internal fun encode(l: CnrLookup, at: Long): String {
        val c = l.case
        return listOf(at.toString(), l.lookupId, l.charged.toString(), l.balance.toString(), c.cnr, c.caseNo, c.caseType, c.title, c.court, c.room, c.bench, c.nextDate ?: "", if (c.nextDate == null) "0" else "1", c.stage)
            .joinToString(SEP.toString())
    }

    /** The lookup in [s] if it is still inside the server's window, else null. */
    internal fun decode(s: String?, now: Long): CnrLookup? {
        val p = s?.split(SEP) ?: return null
        if (p.size != 14) return null
        val at = p[0].toLongOrNull() ?: return null
        if (now - at !in 0..KEEP_MS || p[1].isBlank()) return null
        return CnrLookup(p[1], p[2].toIntOrNull() ?: 0, p[3].toIntOrNull() ?: 0,
            CnrPreview(p[4], p[5], p[6], p[7], p[8], p[9], p[10], if (p[12] == "1") p[11] else null, p[13]))
    }

    // A file in cacheDir/board: sign-out and account switch already wipe that folder.
    private fun file(c: Context) = java.io.File(java.io.File(c.applicationContext.cacheDir, "board").apply { mkdirs() }, "paid_lookup")

    fun save(c: Context, l: CnrLookup) { runCatching { file(c).writeText(encode(l, System.currentTimeMillis())) } }
    fun lookup(c: Context): CnrLookup? = decode(runCatching { file(c).readText() }.getOrNull(), System.currentTimeMillis())
    fun clear(c: Context) { runCatching { file(c).delete() } }
}
