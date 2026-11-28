package com.example.buyorbye.data.personal

import com.example.buyorbye.data.feed.read.CommentReadDocument
import com.example.buyorbye.data.feed.read.CommentReadItem
import com.example.buyorbye.data.feed.read.CommentReadMapper
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.trySendSnapshotOrClose
import com.example.buyorbye.data.model.PointHistoryDto
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal data class HiddenRecord(val wishId: String, val hiddenAt: Long)

internal enum class UnhideResult { Saving, Removed, Failed, Unknown }

internal interface PersonalDataGateway {
    fun history(uid: String): Flow<ReadSnapshot<List<PointHistoryDto>>>
    suspend fun comments(uid: String): List<CommentReadItem>
    suspend fun hidden(uid: String): List<HiddenRecord>
}

internal class FirestorePersonalDataGateway(
    private val store: FirestorePersonalWishGateway,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : PersonalDataGateway {
    override fun history(uid: String): Flow<ReadSnapshot<List<PointHistoryDto>>> = callbackFlow {
        check(uid.isNotBlank() && store.authenticatedUserId == uid)
        val listener = db.collection("users").document(uid).collection("pointHistory")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                try {
                    check(store.authenticatedUserId == uid && snapshot != null)
                    val cached = snapshot.metadata.isFromCache
                    val pending = snapshot.metadata.hasPendingWrites() || snapshot.documents.any { it.metadata.hasPendingWrites() }
                    val rows = if (cached || pending) emptyList() else snapshot.documents.map {
                        decodePointHistory(it.id, it.data.orEmpty())
                    }
                    trySendSnapshotOrClose(ReadSnapshot(rows, cached, pending))
                } catch (failure: Exception) {
                    close(failure)
                }
            }
        awaitClose { listener.remove() }
    }

    override suspend fun comments(uid: String): List<CommentReadItem> =
        store.confirmed(uid, db.collectionGroup("comments").whereEqualTo("authorId", uid)).map { doc ->
            val parent = checkNotNull(doc.reference.parent.parent)
            check(parent.path == "wishes/${parent.id}")
            val item = checkNotNull(CommentReadMapper.map(CommentReadDocument(doc.id, doc.data.orEmpty()), parent.id, uid))
            check(item.authorUserId == uid)
            item
        }

    override suspend fun hidden(uid: String): List<HiddenRecord> =
        store.confirmed(uid, db.collection("users").document(uid).collection("hiddenWishes")).map {
            val storedId = it.getString("wishId")
            check(storedId.isNullOrBlank() || storedId == it.id)
            HiddenRecord(it.id, it.getLong("hiddenAt") ?: 0L)
        }

    suspend fun unhide(uid: String, wishId: String): UnhideResult {
        if (uid.isBlank() || uid != store.authenticatedUserId || wishId.isBlank() || '/' in wishId)
            return UnhideResult.Failed
        return try {
            db.collection("users").document(uid).collection("hiddenWishes").document(wishId).delete().await()
            if (store.authenticatedUserId == uid) UnhideResult.Removed else UnhideResult.Unknown
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT -> UnhideResult.Failed
                else -> UnhideResult.Unknown
            }
        }
    }
}

internal fun decodePointHistory(id: String, fields: Map<String, Any?>): PointHistoryDto {
    val storedId = fields["historyId"]
    require(id.isNotBlank() && (storedId == null || storedId == "" || storedId == id))
    val amount = fields["amount"] as? Long ?: error("Invalid history amount")
    require(amount in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
    val timestamp = fields["createdAt"] as? Long ?: error("Missing history time")
    require(timestamp >= 0)
    val reason = fields["reason"] ?: ""
    require(reason is String)
    return PointHistoryDto(historyId = id, amount = amount.toInt(), reason = reason, createdAt = timestamp)
}
