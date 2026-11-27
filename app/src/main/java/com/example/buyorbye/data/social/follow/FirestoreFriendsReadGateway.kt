package com.example.buyorbye.data.social.follow

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirestoreFriendsReadGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FriendsReadGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override fun observeRelationships(userId: String): Flow<RelationshipSnapshot> = callbackFlow {
        if (authenticatedUserId != userId) {
            close(IllegalStateException("Authentication mismatch")); return@callbackFlow
        }
        val registration = firestore.collection("users").document(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (authenticatedUserId != userId) {
                    close(IllegalStateException("Authentication changed")); return@addSnapshotListener
                }
                if (error != null) { close(error); return@addSnapshotListener }
                if (snapshot == null || !snapshot.exists()) {
                    close(IllegalStateException("User profile missing")); return@addSnapshotListener
                }
                val following = ids(snapshot.get("followingIds"))
                val followers = ids(snapshot.get("followerIds"))
                if (following == null || followers == null) {
                    close(IllegalStateException("Invalid relationship data")); return@addSnapshotListener
                }
                if (trySend(RelationshipSnapshot(following, followers,
                        snapshot.metadata.isFromCache, snapshot.metadata.hasPendingWrites())).isFailure)
                    close(IllegalStateException("Relationship delivery failed"))
            }
        awaitClose { registration.remove() }
    }

    override suspend fun getUsersByIds(userIds: List<String>): List<FriendProfile> {
        val uid = authenticatedUserId ?: throw IllegalStateException("Authentication required")
        val result = mutableListOf<FriendProfile>()
        for (chunk in userIds.distinct().chunked(30)) {
            if (authenticatedUserId != uid) throw IllegalStateException("Authentication changed")
            val query = firestore.collection("users").whereIn("uid", chunk).get(Source.SERVER).await()
            if (query.metadata.isFromCache || query.metadata.hasPendingWrites() ||
                query.documents.any { it.metadata.hasPendingWrites() })
                throw IllegalStateException("User profiles are not server-confirmed")
            result += query.documents.mapNotNull { document ->
                val actualUid = document.getString("uid")
                val nickname = document.getString("nickname")
                if (actualUid == document.id && actualUid in chunk && !nickname.isNullOrBlank())
                    FriendProfile(actualUid, nickname) else null
            }
        }
        if (authenticatedUserId != uid) throw IllegalStateException("Authentication changed")
        return result
    }

    private fun ids(raw: Any?): Set<String>? = when (raw) {
        null -> emptySet()
        is List<*> -> if (raw.all { it is String }) raw.filterIsInstance<String>().toSet() else null
        else -> null
    }
}
