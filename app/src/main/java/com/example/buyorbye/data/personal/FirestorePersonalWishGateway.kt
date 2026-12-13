package com.example.buyorbye.data.personal

import com.example.buyorbye.data.feed.read.VoteReadDocument
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.trySendSnapshotOrClose
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

internal class FirestorePersonalWishGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : PersonalWishGateway {
    override fun observeReportedUserIds(userId: String) =
        com.example.buyorbye.data.feed.read.FirestoreWishReadGateway(auth, db).observeReportedUserIds(userId)

    override val authenticatedUserId get() = auth.currentUser?.uid

    override suspend fun liked(uid: String) =
        confirmed(uid, db.collection("wishes").whereArrayContains("likedUserIds", uid)).map(::wish)

    override fun observeParents(uid: String, ids: List<String>): Flow<ReadSnapshot<List<WishReadDocument>>> {
        if (ids.isEmpty()) return flowOf(ReadSnapshot(emptyList(), false))
        val chunks = ids.distinct().chunked(30).map { chunk ->
            callbackFlow {
                val listener = db.collection("wishes").whereIn(FieldPath.documentId(), chunk)
                    .addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
                        if (error != null || snap == null || authenticatedUserId != uid) {
                            close(error ?: IllegalStateException("Parent read unavailable."))
                        } else trySendSnapshotOrClose(ReadSnapshot(snap.documents.map(::wish),
                            snap.metadata.isFromCache || snap.documents.any { it.metadata.isFromCache },
                            snap.metadata.hasPendingWrites() || snap.documents.any { it.metadata.hasPendingWrites() }))
                    }
                awaitClose { listener.remove() }
            }
        }
        return combine(chunks) { snapshots -> ReadSnapshot(snapshots.flatMap { it.value },
            snapshots.any { it.fromCache }, snapshots.any { it.hasPendingWrites }) }
    }

    override suspend fun owned(uid: String) =
        confirmed(uid, db.collection("wishes").whereEqualTo("authorId", uid)).map(::wish)

    override suspend fun votes(uid: String) =
        confirmed(uid, db.collection("users").document(uid).collection("userVotes")).map {
            VoteReadDocument(it.id, it.data.orEmpty())
        }

    override fun observeVotes(uid: String) =
        com.example.buyorbye.data.feed.read.FirestoreWishReadGateway(auth, db).observeUserVotes(uid)

    override suspend fun byIds(uid: String, ids: List<String>): List<WishReadDocument> =
        ids.distinct().chunked(30).flatMap { chunk ->
            confirmed(uid, db.collection("wishes").whereIn(FieldPath.documentId(), chunk)).map(::wish)
        }

    private fun wish(document: DocumentSnapshot) = WishReadDocument(document.id, document.data.orEmpty())

    internal suspend fun confirmed(uid: String, query: Query): List<DocumentSnapshot> {
        check(uid.isNotBlank() && authenticatedUserId == uid)
        val snapshot = query.get(Source.SERVER).await()
        check(authenticatedUserId == uid && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites())
        check(snapshot.documents.none { it.metadata.hasPendingWrites() || it.metadata.isFromCache })
        return snapshot.documents
    }
}
