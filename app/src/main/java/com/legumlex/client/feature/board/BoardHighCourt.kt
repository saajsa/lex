package com.legumlex.client.feature.board

import androidx.compose.foundation.background
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Lex

// -----------------------------------------------------------------------------
// High Court cases (REQ-144): what board/high_court*, and a High Court case's own `high_court` block, send. Labels, values,
// notes and messages are the server's, shown as they come. A server without these fields gives today's screens.
// -----------------------------------------------------------------------------

/** What a paid action costs this counsel now; [label] is "Included", "No Charge" or "4 Credits". */
data class Price(val included: Boolean, val credits: Int, val label: String, val note: String = "",
    /** The web's whole sentence, where the server writes one (adding to the High Court). */
    val text: String = "")

internal fun parsePrice(v: Any?): Price? = v.map().let { m -> m["label"].strOrNull()?.let { Price(m["included"] == true, m["credits"].int(), it, m["note"].str(), m["text"].str()) } }

/** A date the court has not confirmed: [text] is the server's "Court's copy of 16 Nov 2026 says 12 Jan 2027." */
data class Unconfirmed(val date: String?, val text: String)

internal const val NOT_CONFIRMED = "Not confirmed yet"
internal const val NAMES_NOT_SHOWN = "Names Not Shown"

/** The date column's words where there is no date to set: the server's date_text, else the unconfirmed words; null as today. */
internal fun dateWords(c: BoardCase): String? = c.dateText ?: NOT_CONFIRMED.takeIf { c.unconfirmed != null }

internal fun unconfirmedLine(u: Unconfirmed): String = listOf("$NOT_CONFIRMED.", u.text).filter { it.isNotBlank() }.joinToString(" ")

/** The price of Update From Court: the server's; a date not yet confirmed is refreshed free (as the web's page). */
internal fun readPrice(c: BoardCase): Price? = c.readPrice ?: c.unconfirmed?.let { Price(true, 0, "No Charge", "The first refresh is free.") }

// ---- the case's own block ----------------------------------------------------------------------------

data class HcFact(val label: String, val value: String, val strong: Boolean)
data class HcRow(val title: String, val line: String, val caseId: Int?)
data class HcCard(val name: String, val rows: List<HcRow>)
data class HcListing(val date: String, val list: String, val item: String, val bench: String, val dropped: Boolean)

data class HighCourtCase(
    val held: Boolean, val namesHidden: Boolean, val facts: List<HcFact>, val say: String?, val cards: List<HcCard>,
    val listings: List<HcListing>, val checkStopped: Boolean, val checkStoppedText: String?, val checkPrice: Price? = null,
)

internal fun parseHighCourt(v: Any?): HighCourtCase? {
    val m = v.map()
    if (m.isEmpty()) return null
    val check = m["court_check"].map()
    return HighCourtCase(
        held = m["held"] == true,
        namesHidden = m["names_hidden"] == true,
        facts = m["facts"].list().map { HcFact(it["label"].str(), it["value"].str(), it["strong"] == true) },
        say = m["say"].strOrNull(),
        cards = m["cards"].list().map { card -> HcCard(card["name"].str(), card["rows"].list().map { HcRow(it["title"].str(), it["line"].str(), it["case_id"].intOrNull()) }) }
            .filter { it.rows.isNotEmpty() },
        listings = m["listings"].list().map { HcListing(it["date"].str(), it["list"].str(), it["item"].str(), it["bench"].str(), it["dropped"] == true) },
        checkStopped = check["stopped"] == true,
        checkStoppedText = check["text"].strOrNull(),
        checkPrice = parsePrice(check["price"]),
    )
}

/** The court writes its lists and benches in capitals; they are read in title case, as on the web. Mixed case is left as it is. */
internal fun courtCase(s: String): String =
    if (s.any { it.isLowerCase() }) s else s.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

internal fun listingLine(l: HcListing): String = listOfNotNull(
    l.list.takeIf { it.isNotBlank() }?.let { courtCase(it) + " List" }, l.item.takeIf { it.isNotBlank() }?.let { "Item $it" }, "No Longer Listed".takeIf { l.dropped },
).joinToString(" · ")

/** An order's kept state or "Not fetched yet", in the web's words. */
internal fun hcOrderState(o: BoardOrder): String = if (!o.fetched) "Not fetched yet" else
    "Kept" + (o.pages?.let { ", $it ${if (it == 1) "page" else "pages"}" } ?: "") + (if (o.sealed) ", ${o.state}: opens on its own" else "")

internal fun fetchLabel(o: BoardOrder): String = "Fetch (" + (o.price?.label ?: creditsTitle(o.cost)) + ")"

/** "Fetch Again From Court (Included)", else the order price in credits; no figure while neither is known. */
internal fun againLabel(o: BoardOrder, cost: Int?): String = "Fetch Again From Court" + ((o.price?.label ?: cost?.let(::creditsTitle))?.let { " ($it)" } ?: "")

internal const val HC_ORDERS_LINE = "Copies from the High Court's website. A fetched copy is kept: opening it again is free."
internal const val HC_NO_ORDERS = "The High Court shows no orders for this case yet."
internal const val HC_NO_LISTINGS = "The High Court shows no listings for this case yet."
internal const val COURT_HIDES = "The court doesn't show this order."
internal const val ONE_FILE = "The court gives one file for both orders of this day."

/** The High Court case page under the case card: the details, the listings, the orders, then the server's cards. */
@Composable
internal fun HighCourtSection(
    c: BoardCase, hc: HighCourtCase, orders: List<BoardOrder>, enabled: Boolean, fetchingId: Int?,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit, onCase: (Int) -> Unit, awaiting: Boolean = false,
    /** The order price in credits (credits.costs.order), for Fetch Again while the order carries none. */
    orderCost: Int? = null,
) {
    val today = BoardDates.today()
    LexCard(title = c.checkedSource?.let { "From $it" }) {
        hc.facts.forEachIndexed { i, f ->
            if (i > 0) HorizontalDivider(color = Lex.colors.border)
            KeyValueRow(f.label, f.value, strong = f.strong)
        }
        val lines = listOfNotNull(
            hc.say,
            checkLine(hc, c.checkText),
            c.unconfirmed?.let(::unconfirmedLine),
            c.checkFailedText?.let { "$it You haven't been charged." },
            c.lastChecked,
        )
        if (lines.isNotEmpty()) {
            HorizontalDivider(color = Lex.colors.border)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lines.forEach { Small(it) }
            }
        }
    }
    if (!hc.held) LexCard(title = "Listings") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            if (hc.listings.isEmpty()) Box8 { Small(HC_NO_LISTINGS) }
            hc.listings.forEachIndexed { i, l ->
                if (i > 0) HorizontalDivider(color = Lex.colors.border)
                Box8 {
                    Title(BoardDates.show(l.date, today))
                    listingLine(l).takeIf { it.isNotBlank() }?.let { Small(it) }
                    if (l.bench.isNotBlank()) Small(courtCase(l.bench))
                }
            }
        }
    }
    if (hc.namesHidden || hc.held) return
    LexCard(title = "Orders") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Box8 { Small(if (orders.isEmpty()) HC_NO_ORDERS else HC_ORDERS_LINE) }
            orders.forEach { o ->
                HorizontalDivider(color = Lex.colors.border)
                Box8 {
                    Title(orderLabel(o))
                    if (o.courtHides) Small(COURT_HIDES)
                    else {
                        Small(hcOrderState(o) + (o.price?.note?.takeIf { it.isNotBlank() && !o.fetched }?.let { ". $it" } ?: ""))
                        if (o.oneFile) Small(ONE_FILE)
                        Spacer(Modifier.height(4.dp))
                        if (o.fetched) {
                            LegumSecondaryButton("Open", { onOpen(o) })
                            Spacer(Modifier.height(4.dp))
                            LegumSecondaryButton(againLabel(o, orderCost), { onAgain(o) }, enabled = enabled)
                        } else if (awaiting) AwaitingApproval()
                        else LegumSecondaryButton(if (fetchingId == o.id) "Fetching…" else fetchLabel(o), { onGet(o) }, enabled = enabled && fetchingId == null)
                    }
                }
            }
        }
    }
    hc.cards.forEach { card ->
        LexCard(title = card.name) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                card.rows.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(color = Lex.colors.border)
                    val go = r.caseId?.takeIf { it != c.id }
                    Column(Modifier.fillMaxWidth().then(if (go != null) Modifier.clickable { onCase(go) } else Modifier).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(r.title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (go != null) FontWeight.SemiBold else FontWeight.Normal, color = Lex.colors.foreground)
                        if (r.line.isNotBlank()) Small(r.line)
                    }
                }
            }
        }
    }
}

@Composable
private fun Box8(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)

@Composable
private fun Title(t: String) = Text(t, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)

@Composable
private fun Small(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)

/** Next Date of a district case whose date the court has not confirmed. */
@Composable
internal fun UnconfirmedCard(u: Unconfirmed) {
    LexCard { KeyValueRow("Next Date", unconfirmedLine(u), strong = true) }
}

// ---- add by case number ------------------------------------------------------------------------------

data class HcType(val code: String, val name: String, val often: Boolean)
data class HcCourt(val code: String, val label: String, val types: List<HcType>)
data class HcOffer(val on: Boolean, val courts: List<HcCourt>, val price: Price?)

internal fun parseHcOffer(d: Map<String, Any?>): HcOffer {
    val courts = d["courts"].list().map { c ->
        HcCourt(c["code"].str(), c["label"].str(), c["case_types"].list().map { HcType(it["code"].str(), it["name"].str(), it["often"] == true) })
    }
    return HcOffer(d["on"] == true && courts.isNotEmpty(), courts, parsePrice(d["price"]))
}

/** The case found, before it is added: [facts] is the server's list, in its order. */
data class HcLookup(val lookupId: String, val note: String, val charged: Int, val balance: Int?, val cnr: String, val caseType: String, val title: String, val facts: List<Pair<String, String>>)

internal fun parseHcLookup(d: Map<String, Any?>): HcLookup {
    val c = d["case"].map()
    return HcLookup(
        d["lookup_id"].str(), d["note"].str(), d["charged"].int(), d["balance"].intOrNull(), c["cnr"].str(), c["case_type"].str(),
        c["title"].str().ifBlank { c["case_no"].str() }, c["facts"].list().map { it["label"].str() to it["value"].str() },
    )
}

internal fun hcReady(type: String, number: String, year: String): Boolean =
    type.isNotBlank() && Regex("[1-9]\\d*").matches(number) && Regex("(19|20)\\d\\d").matches(year)

/** One line: the check's state, then its price and why it is charged. A stopped check shows only the server's reason. */
internal fun checkLine(hc: HighCourtCase, status: String?): String? {
    val price = hc.checkPrice?.let { it.label + (if (it.note.isBlank()) "" else ". ${it.note}") }
    val parts = if (hc.checkStopped) listOfNotNull(hc.checkStoppedText) else listOfNotNull(status, price)
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ", prefix = "Court Check: ")
}

/** Which court (REQ-144, after the owner's picture): "Step 1", the question, the two courts side by side, one Continue. No bars. */
@Composable
internal fun CourtChoiceFrame(courtLabel: String, picked: String, onPick: (String) -> Unit, onClose: () -> Unit, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Lex.colors.background)) {
        Box(Modifier.padding(8.dp).size(44.dp).clip(CircleShape).clickable(onClickLabel = "Close", onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Lex.colors.foreground, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("Step 1", color = Lex.colors.secondaryForeground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Text(
                buildAnnotatedString { append("Choose the "); appendInlineContent("court", "[court]"); append(" court your case is in") },
                inlineContent = mapOf("court" to InlineTextContent(Placeholder(0.9.em, 0.9.em, PlaceholderVerticalAlign.TextCenter)) {
                    Icon(Icons.Outlined.AccountBalance, null, tint = Lex.colors.foreground, modifier = Modifier.fillMaxSize())
                }),
                color = Lex.colors.foreground, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1.2).sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CourtPick(Icons.Outlined.Gavel, "District Courts", "Punjab, Haryana and Chandigarh", picked == "district", Modifier.weight(1f).fillMaxHeight()) { onPick("district") }
                CourtPick(Icons.Outlined.AccountBalance, "High Court", courtLabel, picked == "high", Modifier.weight(1f).fillMaxHeight()) { onPick("high") }
            }
        }
        LegumPrimaryButton("Continue", onContinue, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 8.dp), enabled = picked.isNotEmpty())
    }
}

@Composable
private fun CourtPick(icon: ImageVector, title: String, line: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (on) Lex.colors.card else Lex.colors.muted)
            .border(if (on) 2.dp else 1.dp, if (on) Lex.colors.foreground else Lex.colors.border, RoundedCornerShape(12.dp))
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick).padding(14.dp),
    ) {
        Icon(icon, null, tint = Lex.colors.foreground, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(22.dp))
        Text(title, color = Lex.colors.foreground, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(line, color = Lex.colors.secondaryForeground, fontSize = 12.sp, lineHeight = 16.sp)
    }
}
