package com.legumlex.client.feature.cases

import com.legumlex.client.feature.documents.DocCategory
import com.legumlex.client.feature.documents.Document
import com.legumlex.client.feature.documents.documentGroups
import org.junit.Assert.assertEquals
import org.junit.Test

/** REQ-159: orders apart from papers, and none lost. */
class OrderSplitTest {
    private fun file(id: String, tag: String, name: String = "f$id") = CaseFile(id, name, null, null, tag, "case")
    private fun order(fileId: String?, name: String? = null) =
        CaseOrder("o", null, "order", null, null, null, null, null, null, name != null, name, "none", fileId = fileId)

    @Test fun anOrderNotInOrdersIsKeptAside() {
        val (papers, strays) = splitCaseFiles(listOf(file("1", "Order"), file("2", "order"), file("3", "Evidence")), listOf(order("1")))
        assertEquals(listOf("3"), papers.map { it.id })
        assertEquals(listOf("2"), strays.map { it.id })
    }

    @Test fun withoutFileIdsTheNameMatches() {
        assertEquals(emptyList<CaseFile>(), splitCaseFiles(listOf(file("1", "Order", "A.pdf")), listOf(order(null, "A.pdf"))).second)
    }

    @Test fun theLibraryGroupsOrdersOnTheirOwn() {
        fun doc(id: String, tag: String) = Document(id, id, id, null, null, tag, DocCategory.HEARING, "", null, null, null)
        assertEquals(listOf(null), documentGroups(listOf(doc("1", "Notes"))).map { it.first })
        assertEquals(listOf("Documents", "Orders"), documentGroups(listOf(doc("1", "Order"), doc("2", "Notes"))).map { it.first })
    }
}
