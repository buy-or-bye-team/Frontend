package com.example.buyorbye.data.social

import com.example.buyorbye.ui.components.USER_REPORT_REASON
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NeutralReportReasonTest {
    @Test fun genericUserReportKeepsExistingAtomicAuthorExclusionContract() = runBlocking {
        val sent = mutableListOf<ReportRequest>()
        val repository = FirebaseReportRepository({ "viewer" }, { "author" }) { sent += it; "new-report" }
        repository.reportTarget("viewer", "WISH", "wish", reason = USER_REPORT_REASON).getOrThrow()
        assertEquals("Reported by user", sent.single().reason)
        val writes = reportBatchWrites("new-report", sent.single(), 10L)
        assertEquals(listOf("reports/new-report", "users/viewer/reportedUsers/author"), writes.map { it.path })
        assertEquals(USER_REPORT_REASON, writes.first().fields["reason"])
        assertTrue(writes.none { "hiddenWishes" in it.path })
        assertTrue(repository.reportTarget("viewer", "WISH", "wish", reason = USER_REPORT_REASON).isFailure)
        assertEquals(1, sent.size)
    }
    @Test fun blankAndSelfReportStillCannotWrite() = runBlocking {
        var writes = 0
        val repository = FirebaseReportRepository({ "viewer" }, { "viewer" }) { writes++; "never" }
        assertTrue(repository.reportTarget("viewer", "WISH", "wish", reason = " ").isFailure)
        assertTrue(repository.reportTarget("viewer", "WISH", "wish", reason = USER_REPORT_REASON).isFailure)
        assertEquals(0, writes)
    }
}
