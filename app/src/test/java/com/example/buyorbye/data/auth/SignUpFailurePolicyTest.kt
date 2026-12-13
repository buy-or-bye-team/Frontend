package com.example.buyorbye.data.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SignUpFailurePolicyTest {
    @Test
    fun successfulRollbackPreservesOriginalTransactionFailure() = runBlocking {
        val transaction = IllegalStateException("Profile transaction failed.")
        var rollbackCalls = 0

        val failure = resolveSignUpProfileFailure(transaction) { rollbackCalls++ }

        assertSame(transaction, failure)
        assertEquals(1, rollbackCalls)
    }

    @Test
    fun failedRollbackRetainsOriginalReasonAndWarnsAgainstRetry() = runBlocking {
        val transaction = IllegalStateException("Nickname was taken.")
        val rollback = IllegalStateException("Auth user deletion failed.")

        val failure = resolveSignUpProfileFailure(transaction) { throw rollback }

        assertTrue(failure is SignUpRollbackFailure)
        assertSame(transaction, failure.cause)
        assertSame(rollback, failure.suppressed.single())
        assertTrue(failure.message.orEmpty().contains("Nickname was taken."))
        assertTrue(failure.message.orEmpty().contains("before signing up again"))
    }

    @Test
    fun cancellationRemainsCancellationAfterSuccessfulRollback() = runBlocking {
        val cancellation = CancellationException("Cancelled by caller")
        var rollbackCalls = 0

        val failure = resolveSignUpProfileFailure(cancellation) { rollbackCalls++ }

        assertSame(cancellation, failure)
        assertEquals(1, rollbackCalls)
    }

    @Test
    fun cancellationRetainsRollbackFailureWithoutBecomingAuthenticationError() = runBlocking {
        val cancellation = CancellationException("Cancelled by caller")
        val rollback = IllegalStateException("Deletion failed")

        val failure = resolveSignUpProfileFailure(cancellation) { throw rollback }

        assertSame(cancellation, failure)
        assertSame(rollback, failure.suppressed.single())
    }

    @Test
    fun rollbackCancellationPropagatesAndRetainsOriginalFailure() = runBlocking {
        val transaction = IllegalStateException("Profile transaction failed.")
        val cancellation = CancellationException("Rollback cancelled")

        val thrown = runCatching {
            resolveSignUpProfileFailure(transaction) { throw cancellation }
        }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        val chain = generateSequence(thrown) { it.cause }.take(3).toList()
        assertTrue(chain.any { it === cancellation })
        assertTrue(chain.any { error -> error.suppressed.any { it === transaction } })
    }
}
