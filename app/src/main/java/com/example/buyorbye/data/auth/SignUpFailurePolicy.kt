package com.example.buyorbye.data.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The Auth account may remain after a failed profile transaction and failed rollback. */
internal class SignUpRollbackFailure(
    original: Exception,
    rollback: Exception,
) : IllegalStateException(
    "${original.message?.takeIf { it.isNotBlank() } ?: "Profile transaction failed."} " +
        "Auth account cleanup also failed. The account may exist; check its status before signing up again.",
    original,
) {
    init {
        addSuppressed(rollback)
    }
}

/** Attempt cleanup even when the caller is cancelled, then preserve the original cancellation. */
internal suspend fun resolveSignUpProfileFailure(
    original: Exception,
    deleteAuthUser: suspend () -> Unit,
): Exception = withContext(NonCancellable) {
    try {
        deleteAuthUser()
        original
    } catch (rollback: Exception) {
        if (original is CancellationException) {
            original.apply { addSuppressed(rollback) }
        } else if (rollback is CancellationException) {
            throw rollback.apply { addSuppressed(original) }
        } else {
            SignUpRollbackFailure(original, rollback)
        }
    }
}
