package com.example.buyorbye.data.alerts

import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.trySendSnapshotOrClose
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal enum class MarkReadResult { Success, Failed, Unknown }

internal fun validAlertPathId(id: String?) =
    !id.isNullOrBlank() && '/' !in id && id != "." && id != ".."

internal class FirestoreAlertGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    val currentUid get() = auth.currentUser?.uid

    private fun alerts(uid: String) = db.collection("users").document(uid).collection("alerts")

    fun observeAlerts(uid: String) = callbackFlow {
        check(validAlertPathId(uid) && uid == currentUid)
        val registration = alerts(uid).orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                try {
                    check(uid == currentUid && snapshot != null)
                    val cached = snapshot.metadata.isFromCache || snapshot.documents.any { it.metadata.isFromCache }
                    val pending = snapshot.metadata.hasPendingWrites() || snapshot.documents.any { it.metadata.hasPendingWrites() }
                    val receipts = if (cached || pending) emptyList() else snapshot.documents.map {
                        decodeAlert(uid, it.id, it.data.orEmpty())
                    }
                    trySendSnapshotOrClose(ReadSnapshot(receipts, cached, pending))
                } catch (failure: Exception) {
                    close(failure)
                }
            }
        val session = FirebaseAuth.AuthStateListener {
            if (it.currentUser?.uid != uid) close(IllegalStateException("Alert recipient changed"))
        }
        auth.addAuthStateListener(session)
        awaitClose {
            auth.removeAuthStateListener(session)
            registration.remove()
        }
    }

    suspend fun markAlertAsRead(uid: String, id: String): MarkReadResult {
        if (!validAlertPathId(uid) || !validAlertPathId(id) || uid != currentUid) return MarkReadResult.Failed
        return try {
            alerts(uid).document(id).update("isRead", true).await()
            if (uid == currentUid) MarkReadResult.Success else MarkReadResult.Unknown
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED,
                FirebaseFirestoreException.Code.NOT_FOUND, FirebaseFirestoreException.Code.INVALID_ARGUMENT -> MarkReadResult.Failed
                else -> MarkReadResult.Unknown
            }
        }
    }
}
