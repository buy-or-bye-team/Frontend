package com.example.buyorbye.data.feed.read

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Lazy listener. The state holder starts it only after Wish access is server-confirmed. */
class FirestoreCommentReadGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : CommentReadGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override fun observeComments(wishId: String): Flow<ReadSnapshot<List<CommentReadDocument>>> = callbackFlow {
        val uid = authenticatedUserId
        if (uid.isNullOrBlank() || wishId.isBlank()) {
            close(IllegalStateException("Authentication and Wish ID required"))
            return@callbackFlow
        }
        val registration = firestore.collection("wishes").document(wishId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (authenticatedUserId != uid) { close(IllegalStateException("Authentication changed")); return@addSnapshotListener }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null) { close(IllegalStateException("Missing comment snapshot")); return@addSnapshotListener }
                trySendSnapshotOrClose(ReadSnapshot(snapshot.documents.map {
                    CommentReadDocument(it.id, it.data.orEmpty(), it.metadata.hasPendingWrites())
                }, snapshot.metadata.isFromCache, snapshot.metadata.hasPendingWrites()))
            }
        awaitClose { registration.remove() }
    }
}
