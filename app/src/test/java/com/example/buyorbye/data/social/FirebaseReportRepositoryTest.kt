package com.example.buyorbye.data.social

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FirebaseReportRepositoryTest {
    @Test fun wishAndCommentUseOneBatchWithDifferentAuthorExclusions() = runBlocking {
        val calls = mutableListOf<ReportRequest>()
        val repo = FirebaseReportRepository({ "viewer" }, authorOf = { "actual-author" }) { calls += it; "report" }
        assertEquals("report", repo.reportTarget("viewer", "wish", "w", reason = " spam ").getOrThrow())
        assertTrue(repo.reportTarget("viewer", "WISH", "w", reason = "spam").isFailure)
        assertEquals("report", repo.reportTarget("viewer", "COMMENT", "c", "w", "spam").getOrThrow())
        assertEquals(listOf("actual-author", ""), calls.map { it.reportedUserId })
        assertEquals("w", calls.first().wishId)
        val writes = reportBatchWrites("report", calls.first(), 123L)
        assertEquals(listOf("reports/report", "users/viewer/reportedUsers/actual-author"), writes.map { it.path })
        assertEquals("actual-author", writes.first().fields["reportedUserId"])
        assertEquals(mapOf("userId" to "actual-author", "reportedAt" to 123L), writes.last().fields)
        assertEquals(listOf("reports/report"), reportBatchWrites("report", calls.last(), 123L).map { it.path })
        assertTrue(writes.none { "hiddenWishes" in it.path })
        assertEquals("spam", calls.first().reason)
        assertTrue(repo.reportTarget("other", "WISH", "x", reason = "spam").isFailure)
        assertEquals(2, calls.size)
    }

    @Test fun inFlightAndUnknownCannotReplayReport() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var count = 0
        val repo = FirebaseReportRepository({ "viewer" }, authorOf = { "actual-author" }) {
            count++; started.complete(Unit); finish.await(); error("network")
        }
        suspend fun send() = repo.reportTarget("viewer", "WISH", "w", reason = "spam")
        val pending = async { send() }
        started.await()
        assertTrue(send().isFailure)
        finish.complete(Unit)
        assertTrue(pending.await().exceptionOrNull()!!.message!!.contains("uncertain"))
        assertTrue(send().isFailure)
        assertEquals(1, count)
    }
}
