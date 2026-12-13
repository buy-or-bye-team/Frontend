package com.example.buyorbye.data.personal

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FirebaseHideRepositoryTest {
    @Test fun writesOnlyRecipientsHiddenReferenceWithBackendFields() = runBlocking {
        val writes = mutableListOf<Pair<String, Map<String, Any>>>()
        val repository = FirebaseHideRepository({ "viewer" }, { path, fields -> writes += path to fields }, { 175L })
        assertTrue(repository.hideWish("other", "A").isFailure)
        assertTrue(repository.hideWish("viewer", "A/B").isFailure)
        assertTrue(repository.hideWish("viewer", "A").isSuccess)
        assertEquals(listOf("users/viewer/hiddenWishes/A" to mapOf("wishId" to "A", "hiddenAt" to 175L)), writes)
    }

    @Test fun switchedAccountCannotReceiveSuccessAndFailedWriteDoesNotRetry() = runBlocking {
        var current = "one"
        val repository = FirebaseHideRepository({ current }, { _, _ -> current = "two" })
        assertTrue(repository.hideWish("one", "A").isFailure)
        var calls = 0
        val failing = FirebaseHideRepository({ current }, { _, _ -> calls++; error("response unavailable") })
        assertTrue(failing.hideWish("two", "A").isFailure)
        assertEquals(1, calls)
    }
}
