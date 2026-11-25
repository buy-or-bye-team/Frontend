package com.example.buyorbye.data.feed.write

import android.util.Log
import com.google.firebase.storage.StorageException

/** Process-local, debug-only diagnostics. No UID, URI, object path, URL, token, or exception message is emitted. */
class WishWriteDiagnostics(
    private val enabled: Boolean = false,
    private val sink: (String) -> Unit = {},
) {
    private var sequence = 0
    private var activeAttempt = 0

    fun begin(imageCount: Int) {
        if (!enabled) return
        activeAttempt = ++sequence
        record(WishDiagnosticEvent.AttemptStarted, WishDiagnosticFields(imageCount = imageCount))
    }

    fun record(event: WishDiagnosticEvent, fields: WishDiagnosticFields = WishDiagnosticFields()) {
        if (!enabled) return
        try {
            val parts = mutableListOf("attempt=$activeAttempt", "event=${event.name}")
            fields.imageIndex?.let { parts += "imageIndex=$it" }
            fields.imageCount?.let { parts += "imageCount=$it" }
            fields.bytesRead?.let { parts += "bytesRead=$it" }
            fields.uriScheme?.let { parts += "uriScheme=${safeScheme(it)}" }
            fields.mimeType?.let { parts += "mimeType=${safeMime(it)}" }
            fields.projectId?.let { parts += "projectId=${safeFirebaseName(it)}" }
            fields.bucket?.let { parts += "bucket=${safeFirebaseName(it)}" }
            fields.contentType?.let { parts += "contentType=${safeMime(it)}" }
            fields.authPresent?.let { parts += "authPresent=$it" }
            fields.uidMatches?.let { parts += "uidMatches=$it" }
            fields.pathMatches?.let { parts += "pathMatches=$it" }
            fields.accepted?.let { parts += "accepted=$it" }
            fields.jpegCheck?.let { parts += "jpegCheck=${it.name}" }
            fields.objectState?.let { parts += "objectState=${it.name}" }
            fields.cleanupStatus?.let { parts += "cleanupStatus=${it.name}" }
            fields.eligibleCount?.let { parts += "eligibleCount=$it" }
            fields.remainingCount?.let { parts += "remainingCount=$it" }
            fields.outcome?.let { parts += "outcome=${it.name}" }
            fields.error?.let { error ->
                parts += "errorClass=${error.javaClass.simpleName}"
                val causes = mutableListOf<String>()
                var cause = error.cause
                repeat(3) {
                    if (cause == null || cause === error) return@repeat
                    causes += cause!!.javaClass.simpleName
                    cause = cause!!.cause
                }
                if (causes.isNotEmpty()) parts += "causeClasses=${causes.joinToString(",")}"
                val storageError = generateSequence(error) { it.cause }
                    .take(4).filterIsInstance<StorageException>().firstOrNull()
                storageError?.let {
                    parts += "storageCode=${it.errorCode}"
                    parts += "httpCode=${it.httpResultCode}"
                }
            }
            sink(parts.joinToString(" "))
        } catch (_: Throwable) {
            // Diagnostic output must not affect the Wish operation.
        }
    }

    private fun safeScheme(value: String): String = when (value.lowercase()) {
        "content" -> "content"
        "file" -> "file"
        "" -> "empty"
        else -> "other"
    }

    private fun safeMime(value: String): String = when (value.lowercase()) {
        "image/jpeg", "image/png", "image/heic", "image/heif", "image/webp",
        "image/avif", "image/gif", "application/octet-stream" -> value.lowercase()
        "" -> "missing"
        else -> if (value.startsWith("image/", ignoreCase = true)) "other_image" else "other"
    }

    private fun safeFirebaseName(value: String): String =
        if (value.length in 1..128 && FIREBASE_NAME_PATTERN.matches(value)) value else "invalid"

    companion object {
        const val TAG = "BuyOrByeWishWrite"
        private val FIREBASE_NAME_PATTERN = Regex("[A-Za-z0-9.-]+")

        fun forDebuggableApp(isDebuggable: Boolean): WishWriteDiagnostics =
            WishWriteDiagnostics(isDebuggable) { Log.i(TAG, it) }
    }
}

enum class WishDiagnosticEvent {
    AttemptStarted, ProfileConfirmed, ImageStarted, AuthPathChecked, UriChecked,
    MimeChecked, StreamStarted, StreamUnavailable, StreamFailed, JpegChecked,
    StorageContext, StorageReferenceFailed, UploadStarted, UploadSucceeded, UploadFailed, UploadCancelled,
    DownloadStarted, DownloadSucceeded, DownloadFailed, DownloadCancelled,
    ObjectTracked, TransactionStarted, TransactionSucceeded, TransactionFailed,
    TransactionUnknown, CleanupDecision, CleanupObjectStarted, CleanupObjectResult, CleanupSdkFailure,
    CleanupFinished, AttemptFinished, AttemptCancelled,
}

enum class WishDiagnosticOutcome {
    Success, InputRejected, UploadFailure, DownloadFailure, AuthenticationFailure,
    InsufficientPoints, ConfirmedFailure, Unknown, NoTargets, Unsafe, Deleted,
    AlreadyAbsent, Skipped, SkippedUnknown, SkippedSuccess, SkippedPreviousUser, Cancellation,
}

enum class WishJpegCheck { Accepted, TooLarge, TooShort, InvalidMarkers }

data class WishDiagnosticFields(
    val imageIndex: Int? = null,
    val imageCount: Int? = null,
    val bytesRead: Int? = null,
    val uriScheme: String? = null,
    val mimeType: String? = null,
    val projectId: String? = null,
    val bucket: String? = null,
    val contentType: String? = null,
    val authPresent: Boolean? = null,
    val uidMatches: Boolean? = null,
    val pathMatches: Boolean? = null,
    val accepted: Boolean? = null,
    val jpegCheck: WishJpegCheck? = null,
    val objectState: TrackedObjectState? = null,
    val cleanupStatus: WishCleanupStatus? = null,
    val eligibleCount: Int? = null,
    val remainingCount: Int? = null,
    val outcome: WishDiagnosticOutcome? = null,
    val error: Throwable? = null,
)
