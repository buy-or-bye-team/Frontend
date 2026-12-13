package com.example.buyorbye.data.feed.write

import android.content.ContentResolver
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/** Firebase-only write orchestration. It is not connected to a screen in INT-04C. */
class FirebaseWishWriteRepository(
    private val documents: WishDocumentWriteGateway,
    private val images: WishImageUploadGateway,
    private val cleanup: WishImageCleanupGateway,
    private val clock: Clock = Clock.systemUTC(),
    private val diagnostics: WishWriteDiagnostics = WishWriteDiagnostics(),
    private val objectPath: (String) -> String = { uid -> "wish_images/$uid/${UUID.randomUUID()}.jpg" },
) : WishWriteRepository {
    private val submitMutex = Mutex()
    private val completed = LinkedHashMap<String, Pair<WishWriteRequest, WishWriteResult>>()
    private val attempts = LinkedHashMap<String, WishWriteAttempt>()
    private val unknownByUser = mutableMapOf<String, WishWriteResult.OutcomeUnknown>()
    private var activeCleanup: CleanupProgress? = null // Protected by submitMutex.

    /** In-memory only: process death loses this ledger and does not resolve a remote outcome. */
    override val authenticatedUserId: String? get() = documents.authenticatedUserId

    @Synchronized override fun attempt(userId: String, operationId: String): WishWriteAttempt? =
        attempts[key(userId, operationId)]

    override suspend fun submit(input: WishWriteRequest): WishWriteResult {
        if (!submitMutex.tryLock()) return WishWriteResult.AlreadyInProgress
        val request = input.copy(photoUriStrings = input.photoUriStrings.toList())
        val operationKey = key(request.userId, request.operationId)
        var current: WishWriteAttempt? = null
        try {
            diagnostics.begin(request.photoUriStrings.size)
            completed[operationKey]?.let { (previous, result) ->
                return if (previous == request) {
                    if (result is WishWriteResult.Success && documents.authenticatedUserId != request.userId)
                        WishWriteResult.CompletedForPreviousUser(request.userId, result.wishId, result.objects)
                    else result
                }
                else WishWriteResult.ValidationFailure("Operation ID was already used for another request.")
            }
            unknownByUser[request.userId]?.let { return it }
            val valid = WishWritePolicy.validate(request, clock.instant()).getOrElse {
                return WishWriteResult.ValidationFailure(it.message ?: "Invalid Wish request.")
            }
            if (documents.authenticatedUserId != request.userId)
                return WishWriteResult.AuthenticationFailure("Authentication required for this user.")

            current = WishWriteAttempt(request.userId, request.operationId, WishWriteStage.CheckingProfile)
            save(current)
            val author = documents.loadServerProfile(request.userId).getOrElse {
                return finish(operationKey, request, current,
                    WishWriteResult.AuthenticationFailure("Could not confirm the user profile."))
            }
            if (author.uid != request.userId || author.nickname.isBlank() ||
                documents.authenticatedUserId != request.userId) {
                return finish(operationKey, request, current,
                    WishWriteResult.AuthenticationFailure("Authentication or profile changed."))
            }
            // This server read avoids unnecessary uploads; the transaction checks points again.
            if (author.points < WishWritePolicy.POINT_COST) {
                return finish(operationKey, request, current,
                    WishWriteResult.InsufficientPoints(author.points, emptyList()))
            }
            diagnostics.record(WishDiagnosticEvent.ProfileConfirmed)

            val urls = mutableListOf<String>()
            for ((index, uri) in valid.photoUriStrings.withIndex()) {
                val beforeUpload = requireNotNull(current)
                if (documents.authenticatedUserId != request.userId)
                    return finish(operationKey, request, beforeUpload,
                        WishWriteResult.AuthenticationFailure("Authentication changed.", beforeUpload.objects))
                val path = images.prepareObjectPath(request.userId, objectPath(request.userId), uri).getOrElse {
                    return finish(operationKey, request, beforeUpload,
                        WishWriteResult.ImageFailure(it.message ?: "Please choose an image file.", beforeUpload.objects))
                }
                current = beforeUpload.copy(stage = WishWriteStage.Uploading,
                    objects = beforeUpload.objects + TrackedWishImage(path, TrackedObjectState.Planned))
                save(current)
                diagnostics.record(WishDiagnosticEvent.ImageStarted, WishDiagnosticFields(
                    imageIndex = index + 1, imageCount = valid.photoUriStrings.size,
                    objectState = TrackedObjectState.Planned))
                when (val upload = images.upload(request.userId, path, uri)) {
                    is WishImageUploadResult.Success -> {
                        current = current.replaceLast(TrackedObjectState.UrlResolved)
                        save(current)
                        diagnostics.record(WishDiagnosticEvent.ObjectTracked, WishDiagnosticFields(
                            imageIndex = index + 1, objectState = TrackedObjectState.UrlResolved,
                            outcome = WishDiagnosticOutcome.Success))
                        urls += upload.downloadUrl
                    }
                    is WishImageUploadResult.InputRejected -> {
                        diagnostics.record(WishDiagnosticEvent.ObjectTracked, WishDiagnosticFields(
                            imageIndex = index + 1, objectState = TrackedObjectState.Planned,
                            outcome = WishDiagnosticOutcome.InputRejected))
                        return finish(operationKey, request, current,
                            WishWriteResult.ImageFailure(upload.reason, current.objects))
                    }
                    is WishImageUploadResult.UploadFailed -> {
                        current = current.replaceLast(TrackedObjectState.PossiblyCreated)
                        save(current)
                        diagnostics.record(WishDiagnosticEvent.ObjectTracked, WishDiagnosticFields(
                            imageIndex = index + 1, objectState = TrackedObjectState.PossiblyCreated,
                            outcome = WishDiagnosticOutcome.UploadFailure))
                        return finish(operationKey, request, current,
                            WishWriteResult.ImageFailure(upload.reason, current.objects))
                    }
                    is WishImageUploadResult.DownloadUrlFailed -> {
                        current = current.replaceLast(TrackedObjectState.Uploaded)
                        save(current)
                        diagnostics.record(WishDiagnosticEvent.ObjectTracked, WishDiagnosticFields(
                            imageIndex = index + 1, objectState = TrackedObjectState.Uploaded,
                            outcome = WishDiagnosticOutcome.DownloadFailure))
                        return finish(operationKey, request, current,
                            WishWriteResult.ImageFailure(upload.reason, current.objects))
                    }
                }
                if (documents.authenticatedUserId != request.userId)
                    return finish(operationKey, request, current,
                        WishWriteResult.AuthenticationFailure("Authentication changed after upload.", current.objects))
            }

            if (documents.authenticatedUserId != request.userId)
                return finish(operationKey, request, current,
                    WishWriteResult.AuthenticationFailure("Authentication changed.", current.objects))
            val wishId = try {
                documents.newWishId()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return finish(operationKey, request, current,
                    WishWriteResult.TransactionFailure("Could not allocate a Wish ID.", current.objects))
            }
            current = current.copy(stage = WishWriteStage.Submitting, possibleWishId = wishId)
            save(current)
            diagnostics.record(WishDiagnosticEvent.TransactionStarted)
            val result = when (val transaction = documents.createWish(request.userId, author, valid, urls, wishId)) {
                is WishTransactionResult.Success -> {
                    diagnostics.record(WishDiagnosticEvent.TransactionSucceeded)
                    current = current.copy(stage = WishWriteStage.Succeeded,
                        possibleWishId = transaction.wishId)
                    if (documents.authenticatedUserId == request.userId)
                        WishWriteResult.Success(request.userId, transaction.wishId, current.objects)
                    else WishWriteResult.CompletedForPreviousUser(request.userId, transaction.wishId, current.objects)
                }
                is WishTransactionResult.InsufficientPoints -> {
                    diagnostics.record(WishDiagnosticEvent.TransactionFailed, WishDiagnosticFields(
                        outcome = WishDiagnosticOutcome.InsufficientPoints))
                    WishWriteResult.InsufficientPoints(transaction.balance, current.objects)
                }
                WishTransactionResult.UserMissing -> {
                    diagnostics.record(WishDiagnosticEvent.TransactionFailed, WishDiagnosticFields(
                        outcome = WishDiagnosticOutcome.ConfirmedFailure))
                    WishWriteResult.TransactionFailure("User profile not found.", current.objects)
                }
                is WishTransactionResult.AuthenticationFailure -> {
                    diagnostics.record(WishDiagnosticEvent.TransactionFailed, WishDiagnosticFields(
                        outcome = WishDiagnosticOutcome.AuthenticationFailure))
                    WishWriteResult.AuthenticationFailure(transaction.reason, current.objects)
                }
                is WishTransactionResult.ConfirmedFailure -> {
                    diagnostics.record(WishDiagnosticEvent.TransactionFailed, WishDiagnosticFields(
                        outcome = WishDiagnosticOutcome.ConfirmedFailure))
                    WishWriteResult.TransactionFailure(transaction.reason, current.objects)
                }
                is WishTransactionResult.OutcomeUnknown -> {
                    diagnostics.record(WishDiagnosticEvent.TransactionUnknown, WishDiagnosticFields(
                        outcome = WishDiagnosticOutcome.Unknown))
                    current = current.copy(stage = WishWriteStage.Unknown,
                        possibleWishId = transaction.possibleWishId)
                    WishWriteResult.OutcomeUnknown(request.userId, request.operationId,
                        WishWriteStage.Submitting, current.objects, transaction.possibleWishId)
                }
            }
            return finish(operationKey, request, current, result)
        } catch (cancelled: CancellationException) {
            diagnostics.record(WishDiagnosticEvent.AttemptCancelled, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            diagnostics.record(WishDiagnosticEvent.CleanupDecision, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            activeCleanup?.let { progress ->
                val interrupted = progress.original.withCleanup(progress.report(interrupted = true))
                val last = attempts[operationKey] ?: current
                if (last != null) save(last.copy(stage = WishWriteStage.Failed))
                completed[operationKey] = request to interrupted
                if (completed.size > 32) completed.remove(completed.keys.first())
                throw cancelled
            }
            current?.let {
                val remoteMayHaveStarted = it.stage == WishWriteStage.Submitting ||
                    it.stage == WishWriteStage.Uploading
                val interrupted = it.copy(stage = if (remoteMayHaveStarted)
                    WishWriteStage.Unknown else WishWriteStage.Failed,
                    objects = if (it.stage == WishWriteStage.Uploading && it.objects.isNotEmpty() &&
                        it.objects.last().state == TrackedObjectState.Planned)
                        it.objects.dropLast(1) + it.objects.last().copy(state = TrackedObjectState.PossiblyCreated)
                    else it.objects)
                save(interrupted)
                if (remoteMayHaveStarted) {
                    val unknown = WishWriteResult.OutcomeUnknown(request.userId, request.operationId,
                        it.stage, interrupted.objects, it.possibleWishId)
                    unknownByUser[request.userId] = unknown
                    completed[operationKey] = request to unknown
                }
            }
            throw cancelled
        } finally {
            activeCleanup = null
            submitMutex.unlock()
        }
    }

    private suspend fun finish(key: String, request: WishWriteRequest, attempt: WishWriteAttempt,
        result: WishWriteResult): WishWriteResult {
        val finished = if (result.isConfirmedFailure()) {
            val progress = CleanupProgress(result, result.failureObjects())
            activeCleanup = progress
            save(attempt.copy(stage = WishWriteStage.CleaningUp))
            cleanupConfirmedFailure(request.userId, progress)
            result.withCleanup(progress.report())
        } else {
            diagnostics.record(WishDiagnosticEvent.CleanupDecision, WishDiagnosticFields(
                outcome = when (result) {
                    is WishWriteResult.OutcomeUnknown -> WishDiagnosticOutcome.SkippedUnknown
                    is WishWriteResult.CompletedForPreviousUser -> WishDiagnosticOutcome.SkippedPreviousUser
                    is WishWriteResult.Success -> WishDiagnosticOutcome.SkippedSuccess
                    else -> WishDiagnosticOutcome.Skipped
                }))
            result
        }
        val stage = when (finished) {
            is WishWriteResult.Success, is WishWriteResult.CompletedForPreviousUser -> WishWriteStage.Succeeded
            is WishWriteResult.OutcomeUnknown -> WishWriteStage.Unknown
            else -> WishWriteStage.Failed
        }
        save(attempt.copy(stage = stage))
        completed[key] = request to finished
        if (completed.size > 32) completed.remove(completed.keys.first())
        if (finished is WishWriteResult.OutcomeUnknown) unknownByUser[request.userId] = finished
        diagnostics.record(WishDiagnosticEvent.AttemptFinished, WishDiagnosticFields(
            outcome = when (finished) {
                is WishWriteResult.Success, is WishWriteResult.CompletedForPreviousUser -> WishDiagnosticOutcome.Success
                is WishWriteResult.ImageFailure -> WishDiagnosticOutcome.ConfirmedFailure
                is WishWriteResult.OutcomeUnknown -> WishDiagnosticOutcome.Unknown
                else -> WishDiagnosticOutcome.ConfirmedFailure
            }))
        activeCleanup = null
        return finished
    }

    private suspend fun cleanupConfirmedFailure(userId: String, progress: CleanupProgress) {
        val objects = progress.objects
        val eligible = objects.filter { it.state == TrackedObjectState.Uploaded ||
            it.state == TrackedObjectState.UrlResolved }
        diagnostics.record(WishDiagnosticEvent.CleanupDecision, WishDiagnosticFields(
            eligibleCount = eligible.size, remainingCount = progress.remaining.size,
            outcome = if (eligible.isEmpty()) WishDiagnosticOutcome.NoTargets else WishDiagnosticOutcome.Success))
        if (eligible.isEmpty()) {
            diagnostics.record(WishDiagnosticEvent.CleanupFinished, WishDiagnosticFields(
                cleanupStatus = progress.report().status, remainingCount = progress.remaining.size))
            return
        }
        if (objects.map { it.objectPath }.distinct().size != objects.size) {
            progress.rejected = true
            diagnostics.record(WishDiagnosticEvent.CleanupFinished, WishDiagnosticFields(
                cleanupStatus = progress.report().status, remainingCount = progress.remaining.size,
                outcome = WishDiagnosticOutcome.Unsafe))
            return
        }
        for (image in eligible) {
            if (documents.authenticatedUserId != userId ||
                !WishImageObjectPolicy.isOwnedPath(userId, image.objectPath)) {
                progress.rejected = true
                diagnostics.record(WishDiagnosticEvent.CleanupObjectResult, WishDiagnosticFields(
                    objectState = image.state, outcome = WishDiagnosticOutcome.Unsafe,
                    remainingCount = progress.remaining.size))
                if (documents.authenticatedUserId != userId) break
                continue
            }
            progress.attempted += image.objectPath
            diagnostics.record(WishDiagnosticEvent.CleanupObjectStarted, WishDiagnosticFields(
                objectState = image.state))
            var cleanupError: Exception? = null
            val deletion = try {
                cleanup.deleteOwnedImage(userId, image.objectPath)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                cleanupError = error
                WishImageDeleteResult.OutcomeUnknown
            }
            when (deletion) {
                WishImageDeleteResult.Deleted, WishImageDeleteResult.AlreadyAbsent -> {
                    progress.cleared += image.objectPath
                    progress.remaining.removeAll { it.objectPath == image.objectPath }
                }
                WishImageDeleteResult.ConfirmedFailure -> progress.failed = true
                WishImageDeleteResult.RejectedUnsafe -> progress.rejected = true
                WishImageDeleteResult.OutcomeUnknown -> progress.unknown = true
            }
            diagnostics.record(WishDiagnosticEvent.CleanupObjectResult, WishDiagnosticFields(
                outcome = when (deletion) {
                    WishImageDeleteResult.Deleted -> WishDiagnosticOutcome.Deleted
                    WishImageDeleteResult.AlreadyAbsent -> WishDiagnosticOutcome.AlreadyAbsent
                    WishImageDeleteResult.ConfirmedFailure -> WishDiagnosticOutcome.ConfirmedFailure
                    WishImageDeleteResult.RejectedUnsafe -> WishDiagnosticOutcome.Unsafe
                    WishImageDeleteResult.OutcomeUnknown -> WishDiagnosticOutcome.Unknown
                }, remainingCount = progress.remaining.size, error = cleanupError))
        }
        diagnostics.record(WishDiagnosticEvent.CleanupFinished, WishDiagnosticFields(
            cleanupStatus = progress.report().status, remainingCount = progress.remaining.size))
    }

    private fun WishWriteResult.isConfirmedFailure(): Boolean = when (this) {
        is WishWriteResult.AuthenticationFailure, is WishWriteResult.ImageFailure,
        is WishWriteResult.InsufficientPoints, is WishWriteResult.TransactionFailure -> true
        else -> false
    }

    private fun WishWriteResult.failureObjects(): List<TrackedWishImage> = when (this) {
        is WishWriteResult.AuthenticationFailure -> objects
        is WishWriteResult.ImageFailure -> objects
        is WishWriteResult.InsufficientPoints -> objects
        is WishWriteResult.TransactionFailure -> objects
        else -> emptyList()
    }

    private fun WishWriteResult.withCleanup(report: WishCleanupReport): WishWriteResult = when (this) {
        is WishWriteResult.AuthenticationFailure -> copy(cleanup = report)
        is WishWriteResult.ImageFailure -> copy(cleanup = report)
        is WishWriteResult.InsufficientPoints -> copy(cleanup = report)
        is WishWriteResult.TransactionFailure -> copy(cleanup = report)
        else -> this
    }

    private class CleanupProgress(val original: WishWriteResult, val objects: List<TrackedWishImage>) {
        val attempted = mutableListOf<String>()
        val cleared = mutableListOf<String>()
        val remaining = objects.filter { it.state != TrackedObjectState.Planned }.toMutableList()
        var failed = false
        var rejected = false
        var unknown = false

        fun report(interrupted: Boolean = false): WishCleanupReport {
            val status = when {
                interrupted || unknown -> WishCleanupStatus.OutcomeUnknown
                attempted.isEmpty() && remaining.isEmpty() -> WishCleanupStatus.NoTargets
                attempted.isEmpty() -> WishCleanupStatus.SkippedUnsafe
                remaining.isEmpty() -> WishCleanupStatus.Complete
                cleared.isNotEmpty() -> WishCleanupStatus.PartialFailure
                rejected -> WishCleanupStatus.SkippedUnsafe
                failed -> WishCleanupStatus.Failed
                else -> WishCleanupStatus.SkippedUnsafe
            }
            return WishCleanupReport(status, attempted.toList(), cleared.toList(), remaining.toList())
        }
    }

    private fun WishWriteAttempt.replaceLast(state: TrackedObjectState): WishWriteAttempt =
        copy(objects = objects.dropLast(1) + objects.last().copy(state = state))

    @Synchronized private fun save(attempt: WishWriteAttempt) {
        attempts[key(attempt.userId, attempt.operationId)] = attempt
        if (attempts.size > 32) attempts.remove(attempts.keys.first())
    }

    private fun key(userId: String, operationId: String) = "$userId\u0000$operationId"

    companion object {
        fun create(resolver: ContentResolver, isDebuggable: Boolean = false): FirebaseWishWriteRepository {
            val diagnostics = WishWriteDiagnostics.forDebuggableApp(isDebuggable)
            return FirebaseWishWriteRepository(FirestoreWishDocumentWriteGateway(),
                FirebaseWishImageUploadGateway(resolver, diagnostics = diagnostics),
                FirebaseWishImageCleanupGateway(diagnostics = diagnostics), diagnostics = diagnostics)
        }
    }
}
