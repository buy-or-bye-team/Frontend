package com.example.buyorbye.data.social

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal data class ReportRequest(val reporterId: String, val type: String, val targetId: String,
    val wishId: String, val reason: String) {
    val hiddenId: String? get() = if (type == "WISH") wishId.ifBlank { targetId } else null
}

internal class FirebaseReportRepository(
    private val currentUid: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid },
    private val write: suspend (ReportRequest) -> String = ::writeReportBatch,
) {
    private val pending = mutableSetOf<Triple<String, String, String>>()
    private val submitted = mutableSetOf<Triple<String, String, String>>()

    suspend fun reportTarget(reporterId: String, targetType: String, targetId: String,
        wishId: String = "", reason: String): Result<String> {
        val key = Triple(reporterId, targetType.trim().uppercase(), targetId)
        val request = ReportRequest(reporterId, key.second, targetId, wishId, reason.trim())
        if (currentUid() != reporterId || reporterId.isBlank() || !validId(targetId) ||
            (wishId.isNotEmpty() && !validId(wishId)) || request.reason.isEmpty() ||
            request.type !in setOf("WISH", "COMMENT") ||
            (request.type == "WISH" && wishId.isNotEmpty() && wishId != targetId))
            return Result.failure(IllegalArgumentException("Check the report and your account."))
        synchronized(this) {
            if (key in submitted || !pending.add(key))
                return Result.failure(IllegalStateException("This report was already submitted or is awaiting verification."))
        }
        return try {
            val id = write(request)
            synchronized(this) { submitted.add(key) }
            if (currentUid() != reporterId) Result.failure(IllegalStateException("Session changed."))
            else Result.success(id)
        } catch (cancelled: CancellationException) {
            synchronized(this) { submitted.add(key) }
            throw cancelled
        } catch (failure: Exception) {
            if (failure is FirebaseFirestoreException && failure.code in setOf(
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

private suspend fun writeReportBatch(request: ReportRequest): String {
    val db = FirebaseFirestore.getInstance()
    val report = db.collection("reports").document()
    val now = System.currentTimeMillis()
    val batch = db.batch()
    batch.set(report, mapOf("reportId" to report.id, "reporterId" to request.reporterId,
        "targetType" to request.type, "targetId" to request.targetId, "wishId" to request.wishId,
        "reason" to request.reason, "status" to "PENDING", "createdAt" to now))
    request.hiddenId?.let { id ->
        val hidden = db.collection("users").document(request.reporterId).collection("hiddenWishes").document(id)
        batch.set(hidden, mapOf("wishId" to id, "hiddenAt" to now))
    }
    batch.commit().await()
    return report.id
}
