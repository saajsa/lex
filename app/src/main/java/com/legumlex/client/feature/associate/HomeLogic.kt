package com.legumlex.client.feature.associate

import com.legumlex.client.data.team.Sees
import com.legumlex.client.feature.board.BoardAlert
import com.legumlex.client.feature.board.BoardDates
import com.legumlex.client.feature.board.CounselHome
import com.legumlex.client.feature.board.busiestLine
import com.legumlex.client.feature.board.diaryLine
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// REQ-184 B: what the junior's or clerk's Home shows, as plain functions. A right the server has not given leaves its part out.

enum class AssocTileKind { Diary, Month, Moved, Alerts }

data class AssocTile(val kind: AssocTileKind, val title: String, val number: String, val unit: String, val line: String, val gold: Boolean)

/** The tiles in the checkerboard's order. [home] and [alerts] are null while not read (or not given). */
fun assocTiles(sees: Sees, home: CounselHome?, alerts: List<BoardAlert>?, today: LocalDate): List<AssocTile> = listOfNotNull(
    home?.takeIf { sees.cases && "diary" in it.sent }?.tiles?.let { AssocTile(AssocTileKind.Diary, "Diary", it.ongoing.toString(), "ongoing", diaryLine(it), false) },
    home?.takeIf { sees.list && "this_month" in it.sent }?.tiles?.let { AssocTile(AssocTileKind.Month, "This Month", it.hearings.toString(), if (it.hearings == 1) "hearing" else "hearings", busiestLine(it), true) },
    home?.datesMoved?.takeIf { sees.cases }?.let { AssocTile(AssocTileKind.Moved, "Dates Moved", it.toString(), if (it == 1) "change" else "changes", "Since yesterday", true) },
    alerts?.takeIf { sees.cases }?.let { list ->
        val new = list.count { !it.read }
        val last = BoardDates.checkedLabel(list.firstOrNull()?.at, today)
        AssocTile(AssocTileKind.Alerts, "Alerts", new.toString(), "new", last?.let { "The latest: " + if (',' in it) it else "today, $it" } ?: "None yet", false)
    },
)

/** "12 Dec 2026". */
fun sinceWords(iso: String?): String = BoardDates.parse(iso?.take(10))?.let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${it.year}" } ?: ""
