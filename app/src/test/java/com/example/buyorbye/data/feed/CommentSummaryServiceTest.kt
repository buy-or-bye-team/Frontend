package com.example.buyorbye.data.feed

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class CommentSummaryServiceTest {
    @Test fun callableNamePayloadAndTextMatchTheBackend() = runBlocking {
        val payloads = mutableListOf<Map<String, Any>>()
        val service = CloudFunctionsCommentSummaryService({ true }, { "uid" }) { name, payload ->
            assertEquals("summarizeWishComments", name)
            payloads.add(payload)
            mapOf("summary" to if (payload["forceRefresh"] == true) EMPTY_COMMENT_SUMMARY else " summary ")
        }
        assertEquals("summary", service.summarize("uid", "wish"))
        assertEquals(EMPTY_COMMENT_SUMMARY, service.summarize("uid", "wish", true))
        assertEquals(listOf(mapOf("wishId" to "wish", "forceRefresh" to false),
            mapOf("wishId" to "wish", "forceRefresh" to true)), payloads)
    }

    @Test fun malformedAndBlankSummariesAreFailures() = runBlocking {
        for (data in listOf(null, "text", emptyMap<String, String>(), mapOf("summary" to 1),
                mapOf("summary" to "   "))) {
            val service = CloudFunctionsCommentSummaryService({ true }, { "uid" }) { _, _ -> data }
            assertEquals(SummaryFailure.Malformed, failure { service.summarize("uid", "wish") })
        }
    }

    @Test fun missingSessionAndInvalidDocumentIdNeverReachCallable() = runBlocking {
        var active = false
        val service = CloudFunctionsCommentSummaryService({ active }, { "uid" }) { _, _ ->
            error("Unexpected callable dispatch")
        }
        assertEquals(SummaryFailure.Authentication, failure { service.summarize("uid", "wish") })
        active = true
        assertEquals(SummaryFailure.Authentication, failure { service.summarize("other", "wish") })
        for (id in listOf("", " ", ".", "..", "a/b", "__reserved__", "x".repeat(1501))) {
            assertEquals(SummaryFailure.Invalid, failure { service.summarize("uid", id) })
        }
    }

    @Test fun switchedSessionAfterDispatchAndCoroutineCancellationArePreserved() = runBlocking {
        var uid = "a"
        val service = CloudFunctionsCommentSummaryService({ true }, { uid }) { _, _ ->
            uid = "b"
            mapOf("summary" to "old")
        }
        assertEquals(SummaryFailure.Authentication, failure { service.summarize("a", "wish") })
        val cancelled = CancellationException("cancelled")
        val stopped = CloudFunctionsCommentSummaryService({ true }, { "b" }) { _, _ -> throw cancelled }
        try {
            stopped.summarize("b", "wish")
            fail("Expected cancellation")
        } catch (e: CancellationException) {
            assertSame(cancelled, e)
        }
    }

    @Test fun callableCodesExposeOnlyKnownMessages() {
        assertEquals(SummaryFailure.Authentication, summaryFailure("UNAUTHENTICATED", null))
        assertEquals(SummaryFailure.Permission, summaryFailure("PERMISSION_DENIED", "server diagnostic"))
        assertEquals(SummaryFailure.Missing, summaryFailure("NOT_FOUND", "Wish not found."))
        assertEquals(SummaryFailure.Configuration, summaryFailure("NOT_FOUND", "function not deployed"))
        assertEquals(SummaryFailure.Invalid, summaryFailure("INVALID_ARGUMENT", null))
        assertEquals(SummaryFailure.Timeout, summaryFailure("DEADLINE_EXCEEDED", null))
        assertEquals(SummaryFailure.Unavailable, summaryFailure("UNAVAILABLE", null))
    }

    @Test fun parentCountUpdatesInvalidateInTheSamePatch() {
        val increment = Any()
        assertEquals(mapOf("commentCount" to increment, "aiSummaryUpdatedAt" to 0L), commentCountUpdate(increment))
        assertEquals(mapOf<String, Any>("commentCount" to 0, "aiSummaryUpdatedAt" to 0L), commentCountUpdate(0))
    }

    private suspend fun failure(action: suspend () -> String): SummaryFailure {
        try {
            action()
        } catch (error: CommentSummaryException) {
            return error.reason
        }
        throw AssertionError("Expected summary failure")
    }
}
