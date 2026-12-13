package com.example.buyorbye.data.feed.read

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Lazy, read-only listeners. No Firestore call occurs until a Flow is collected. */
class FirestoreWishReadGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : WishReadGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override fun observeWishes(): Flow<ReadSnapshot<List<WishReadDocument>>> = callbackFlow {
        val uid = authenticatedUserId
        if (uid.isNullOrBlank()) {
            close(IllegalStateException("Authentication required"))
            return@callbackFlow
        }
        val registration = firestore.collection("wishes")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!sameUser(uid)) { close(IllegalStateException("Authentication changed")); return@addSnapshotListener }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null) { close(IllegalStateException("Missing Wish snapshot")); return@addSnapshotListener }
                trySendSnapshotOrClose(ReadSnapshot(
                    snapshot.documents.map { WishReadDocument(it.id, it.data.orEmpty(), it.metadata.hasPendingWrites()) },
                    snapshot.metadata.isFromCache,
                    snapshot.metadata.hasPendingWrites(),
                ))
            }
        awaitClose { registration.remove() }
    }

    override fun observeUserVotes(userId: String): Flow<ReadSnapshot<List<VoteReadDocument>>> = callbackFlow {
        if (!sameUser(userId)) { close(IllegalStateException("Authentication mismatch")); return@callbackFlow }
        val registration = firestore.collection("users").document(userId).collection("userVotes")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!sameUser(userId)) { close(IllegalStateException("Authentication changed")); return@addSnapshotListener }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null) { close(IllegalStateException("Missing vote snapshot")); return@addSnapshotListener }
                trySendSnapshotOrClose(ReadSnapshot(
                    snapshot.documents.map { VoteReadDocument(it.id, it.data.orEmpty(), it.metadata.hasPendingWrites()) },
                    snapshot.metadata.isFromCache,
                    snapshot.metadata.hasPendingWrites(),
                ))
            }
        awaitClose { registration.remove() }
    }

    override fun observeReportedUserIds(userId: String): Flow<ReadSnapshot<Set<String>>> = callbackFlow {
        if (!sameUser(userId)) { close(IllegalStateException("Authentication mismatch")); return@callbackFlow }
        val registration = firestore.collection("users").document(userId).collection("reportedUsers")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!sameUser(userId) || error != null || snapshot == null) {
                    close(error ?: IllegalStateException("Reported authors unavailable."))
                } else try {
                    val cached = snapshot.metadata.isFromCache || snapshot.documents.any { it.metadata.isFromCache }
                    val pending = snapshot.metadata.hasPendingWrites() || snapshot.documents.any { it.metadata.hasPendingWrites() }
                    val ids = if (cached || pending) emptySet() else snapshot.documents.map {
                        check(it.id.isNotBlank() && it.getString("userId") == it.id)
                        it.id
                    }.toSet()
                    trySendSnapshotOrClose(ReadSnapshot(ids, cached, pending))
                } catch (failure: Exception) { close(failure) }
            }
        awaitClose { registration.remove() }
    }

    override fun observeHiddenWishIds(userId: String): Flow<ReadSnapshot<Set<String>>> = callbackFlow {
        if (!sameUser(userId)) { close(IllegalStateException("Authentication mismatch")); return@callbackFlow }
        val registration = firestore.collection("users").document(userId).collection("hiddenWishes")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!sameUser(userId)) { close(IllegalStateException("Authentication changed")); return@addSnapshotListener }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null) { close(IllegalStateException("Missing hidden snapshot")); return@addSnapshotListener }
                trySendSnapshotOrClose(ReadSnapshot(snapshot.documents.map { it.id }.toSet(),
                    snapshot.metadata.isFromCache || snapshot.documents.any { it.metadata.isFromCache },
                    snapshot.metadata.hasPendingWrites() || snapshot.documents.any { it.metadata.hasPendingWrites() }))
            }
        awaitClose { registration.remove() }
    }

    override fun observeFollowingIds(userId: String): Flow<ReadSnapshot<Set<String>>> = callbackFlow {
        if (!sameUser(userId)) { close(IllegalStateException("Authentication mismatch")); return@callbackFlow }
        val registration = firestore.collection("users").document(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!sameUser(userId)) { close(IllegalStateException("Authentication changed")); return@addSnapshotListener }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null || !snapshot.exists()) { close(IllegalStateException("Missing user profile")); return@addSnapshotListener }
                val raw = snapshot.get("followingIds")
                val following = when (raw) {
                    null -> emptySet()
                    is List<*> -> if (raw.all { it is String }) raw.filterIsInstance<String>().toSet() else null
                    else -> null
                }
                if (following == null) { close(IllegalStateException("Invalid following list")); return@addSnapshotListener }
                trySendSnapshotOrClose(ReadSnapshot(following, snapshot.metadata.isFromCache,
                    snapshot.metadata.hasPendingWrites()))
            }
        awaitClose { registration.remove() }
    }

    override fun observeWishById(wishId: String): Flow<ReadSnapshot<WishReadDocument?>> = callbackFlow {
        val uid = authenticatedUserId
        if (uid.isNullOrBlank() || wishId.isBlank()) {
            close(IllegalStateException("Authentication and Wish ID required"))
            return@callbackFlow
        }
        val registration = firestore.collection("wishes").document(wishId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!sameUser(uid)) { close(IllegalStateException("Authentication changed")); return@addSnapshotListener }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null) { close(IllegalStateException("Missing Wish snapshot")); return@addSnapshotListener }
                trySendSnapshotOrClose(ReadSnapshot(
                    if (snapshot.exists()) WishReadDocument(snapshot.id, snapshot.data.orEmpty(),
                        snapshot.metadata.hasPendingWrites()) else null,
                    snapshot.metadata.isFromCache,
                    snapshot.metadata.hasPendingWrites(),
                ))
            }
        awaitClose { registration.remove() }
    }

    private fun sameUser(userId: String): Boolean = userId.isNotBlank() && authenticatedUserId == userId
}
