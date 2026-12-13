package com.example.buyorbye.data.social

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal data class ReportRequest(val reporterId: String, val type: String, val targetId: String,
    val wishId: String, val reason: String, val reportedUserId: String = "")

internal class FirebaseReportRepository(
    private val currentUid: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid },
    private val authorOf: suspend (String) -> String? = ::readReportedWishAuthor,
    private val write: suspend (ReportRequest) -> String = ::writeReportBatch,
) {
    private val pending = mutableSetOf<Triple<String, String, String>>()
    private val submitted = mutableSetOf<Triple<String, String, String>>()

    suspend fun reportTarget(reporterId: String, targetType: String, targetId: String,
        wishId: String = "", reason: String): Result<String> {
        if (reason.trim().isEmpty()) return Result.failure(IllegalArgumentException("Please enter a reason for the report."))
        val key = Triple(reporterId, targetType.trim().uppercase(), targetId)
        val request = ReportRequest(reporterId, key.second, targetId,
            if (key.second == "WISH") wishId.ifBlank { targetId } else wishId, reason.trim())
        if (currentUid() != reporterId || !validId(reporterId) || !validId(targetId) ||
            (request.wishId.isNotEmpty() && !validId(request.wishId)) || request.type !in setOf("WISH", "COMMENT"))
            return Result.failure(IllegalArgumentException("Check the report and your account."))
        synchronized(this) {
            if (key in submitted || !pending.add(key))
                return Result.failure(IllegalStateException("This report was already submitted or is awaiting verification."))
        }
        var writeStarted = false
        return try {
            val author = if (request.type == "WISH") authorOf(request.wishId).orEmpty() else ""
            if (author == reporterId) return Result.failure(IllegalArgumentException("You cannot report your own wish."))
            require(author.isBlank() || validId(author)) { "Could not verify the Wish author." }
            if (currentUid() != reporterId) return Result.failure(IllegalStateException("Session changed."))
            writeStarted = true
            val id = write(request.copy(reportedUserId = author))
            synchronized(this) { submitted.add(key) }
            if (currentUid() != reporterId) Result.failure(IllegalStateException("Session changed."))
            else Result.success(id)
        } catch (cancelled: CancellationException) {
            if (writeStarted) synchronized(this) { submitted.add(key) }
            throw cancelled
        } catch (failure: Exception) {
            if (!writeStarted) Result.failure(failure)
            else if (failure is FirebaseFirestoreException && failure.code in setOf(
                    FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED,
                    FirebaseFirestoreException.Code.INVALID_ARGUMENT))
                Result.failure(IllegalStateException("Report was rejected by the server.", failure))
            else {
                synchronized(this) { submitted.add(key) }
                Result.failure(IllegalStateException("Report outcome is uncertain. Do not submit again.", failure))
            }
        } finally { synchronized(this) { pending.remove(key) } }
    }

    private fun validId(value: String) = value.isNotBlank() && '/' !in value
}

/** A missing/deleted Wish still permits its report, without creating an author exclusion. */
private suspend fun readReportedWishAuthor(wishId: String): String? {
    val doc = FirebaseFirestore.getInstance().collection("wishes").document(wishId).get(Source.SERVER).await()
    check(!doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()) { "Could not verify the Wish author." }
    return if (doc.exists()) doc.getString("authorId") else null
}

internal data class ReportBatchWrite(val path: String, val fields: Map<String, Any>)

/** The same plan is consumed by the real single Batch and contract tests; no hiddenWishes write. */
internal fun reportBatchWrites(reportId: String, request: ReportRequest, now: Long): List<ReportBatchWrite> = buildList {
    add(ReportBatchWrite("reports/$reportId", mapOf("reportId" to reportId, "reporterId" to request.reporterId,
        "targetType" to request.type, "targetId" to request.targetId, "wishId" to request.wishId,
        "reportedUserId" to request.reportedUserId, "reason" to request.reason, "status" to "PENDING", "createdAt" to now)))
    if (request.type == "WISH" && request.reportedUserId.isNotBlank()) {
        add(ReportBatchWrite("users/${request.reporterId}/reportedUsers/${request.reportedUserId}",
            mapOf("userId" to request.reportedUserId, "reportedAt" to now)))
    }
}

private suspend fun writeReportBatch(request: ReportRequest): String {
    val db = FirebaseFirestore.getInstance()
    val report = db.collection("reports").document()
    val batch = db.batch()
    reportBatchWrites(report.id, request, System.currentTimeMillis()).forEach { batch.set(db.document(it.path), it.fields) }
    batch.commit().await()
    return report.id
}
