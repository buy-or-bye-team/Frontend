package com.example.buyorbye.data.feed.write

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.model.UserDto
import java.time.Instant

/** The operation ID belongs to this client attempt; the Backend has no server idempotency key. */
data class WishWriteRequest(
    val userId: String,
    val operationId: String,
    val title: String,
    val priceMinorUnits: Long,
    val category: WishCategory,
    val visibility: FeedScope,
    val description: String,
    val photoUriStrings: List<String>,
    val endsAt: Instant?,
    val isUrgent: Boolean = false,
)

data class ValidatedWishWrite(
    val title: String,
    val priceMinorUnits: Long,
    val category: WishCategory,
    val visibility: FeedScope,
    val description: String,
    val photoUriStrings: List<String>,
    val endsAt: Instant?,
    val isUrgent: Boolean,
)

enum class TrackedObjectState { Planned, PossiblyCreated, Uploaded, UrlResolved }
data class TrackedWishImage(val objectPath: String, val state: TrackedObjectState)
enum class WishWriteStage { CheckingProfile, Uploading, Submitting, CleaningUp, Succeeded, Failed, Unknown }
data class WishWriteAttempt(
    val userId: String,
    val operationId: String,
    val stage: WishWriteStage,
    val objects: List<TrackedWishImage> = emptyList(),
    val possibleWishId: String? = null,
)

sealed interface WishWriteResult {
    data class Success(val userId: String, val wishId: String, val objects: List<TrackedWishImage>) : WishWriteResult
    data class CompletedForPreviousUser(val userId: String, val wishId: String,
        val objects: List<TrackedWishImage>) : WishWriteResult
    data class ValidationFailure(val reason: String) : WishWriteResult
    data class AuthenticationFailure(val reason: String, val objects: List<TrackedWishImage> = emptyList(),
        val cleanup: WishCleanupReport = WishCleanupReport()) : WishWriteResult
    data class ImageFailure(val reason: String, val objects: List<TrackedWishImage>,
        val cleanup: WishCleanupReport = WishCleanupReport()) : WishWriteResult
    data class InsufficientPoints(val balance: Int, val objects: List<TrackedWishImage>,
        val cleanup: WishCleanupReport = WishCleanupReport()) : WishWriteResult
    data class TransactionFailure(val reason: String, val objects: List<TrackedWishImage>,
        val cleanup: WishCleanupReport = WishCleanupReport()) : WishWriteResult
    data class OutcomeUnknown(
        val userId: String,
        val operationId: String,
        val stage: WishWriteStage,
        val objects: List<TrackedWishImage>,
        val possibleWishId: String? = null,
    ) : WishWriteResult
    data object AlreadyInProgress : WishWriteResult
}

enum class WishCleanupStatus {
    NotNeeded, NoTargets, Complete, PartialFailure, Failed, SkippedUnsafe, OutcomeUnknown,
}

/** Paths only: download tokens are never retained in cleanup results. */
data class WishCleanupReport(
    val status: WishCleanupStatus = WishCleanupStatus.NotNeeded,
    val attemptedPaths: List<String> = emptyList(),
    val clearedPaths: List<String> = emptyList(),
    val remainingObjects: List<TrackedWishImage> = emptyList(),
)

sealed interface WishImageDeleteResult {
    data object Deleted : WishImageDeleteResult
    data object AlreadyAbsent : WishImageDeleteResult
    data object ConfirmedFailure : WishImageDeleteResult
    data object RejectedUnsafe : WishImageDeleteResult
    data object OutcomeUnknown : WishImageDeleteResult
}

fun interface WishImageCleanupGateway {
    suspend fun deleteOwnedImage(userId: String, objectPath: String): WishImageDeleteResult
}

sealed interface WishImageUploadResult {
    data class Success(val downloadUrl: String) : WishImageUploadResult
    data class InputRejected(val reason: String) : WishImageUploadResult
    data class UploadFailed(val reason: String) : WishImageUploadResult
    data class DownloadUrlFailed(val reason: String) : WishImageUploadResult
}

interface WishImageUploadGateway {
    fun prepareObjectPath(userId: String, objectPath: String, uriString: String): Result<String> = Result.success(objectPath)
    suspend fun upload(userId: String, objectPath: String, uriString: String): WishImageUploadResult
}

sealed interface WishTransactionResult {
    data class Success(val wishId: String) : WishTransactionResult
    data class InsufficientPoints(val balance: Int) : WishTransactionResult
    data object UserMissing : WishTransactionResult
    data class AuthenticationFailure(val reason: String) : WishTransactionResult
    data class ConfirmedFailure(val reason: String) : WishTransactionResult
    data class OutcomeUnknown(val possibleWishId: String) : WishTransactionResult
}

interface WishDocumentWriteGateway {
    val authenticatedUserId: String?
    suspend fun loadServerProfile(userId: String): Result<UserDto>
    /** Local reference allocation only; no network write. */
    fun newWishId(): String
    suspend fun createWish(userId: String, author: UserDto, wish: ValidatedWishWrite,
        imageUrls: List<String>, wishId: String): WishTransactionResult
}

/** UI-facing asynchronous contract; production and fake implementations share this boundary. */
interface WishWriteRepository {
    val authenticatedUserId: String?
    fun attempt(userId: String, operationId: String): WishWriteAttempt?
    suspend fun submit(input: WishWriteRequest): WishWriteResult
}
