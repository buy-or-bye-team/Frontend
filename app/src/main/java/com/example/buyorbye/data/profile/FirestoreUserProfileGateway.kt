package com.example.buyorbye.data.profile

import com.example.buyorbye.data.feed.read.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow

internal class FirestoreUserProfileGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : UserProfileReadGateway {
    override fun observeReportedUserIds(userId: String) =
        com.example.buyorbye.data.feed.read.FirestoreWishReadGateway(auth, db).observeReportedUserIds(userId)

    override val authenticatedUserId get() = auth.currentUser?.uid
    override fun observeFollowing(viewer: String) = FirestoreWishReadGateway(auth, db).observeFollowingIds(viewer)
    override fun observeVotes(viewer: String) = FirestoreWishReadGateway(auth, db).observeUserVotes(viewer)

    override fun observeUser(viewer: String, target: String): Flow<ReadSnapshot<PublicUserProfile?>> = callbackFlow {
        check(viewer == authenticatedUserId && target.isNotBlank() && '/' !in target)
        val listener = db.collection("users").document(target).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            if (authenticatedUserId != viewer || error != null || doc == null) {
                close(error ?: IllegalStateException("Profile unavailable."))
                return@addSnapshotListener
            }
            try {
                val cached = doc.metadata.isFromCache
                val pending = doc.metadata.hasPendingWrites()
                val profile = if (cached || pending || !doc.exists()) null else {
                    check(doc.getString("uid") == target)
                    fun ids(field: String): Set<String> {
                        val values = doc.get(field) ?: return emptySet()
                        check(values is List<*> && values.all { it is String && it.isNotBlank() && '/' !in it })
                        return values.filterIsInstance<String>().toSet()
                    }
                    PublicUserProfile(target, checkNotNull(doc.getString("nickname")).also { check(it.isNotBlank()) },
                        doc.getString("profileImageUrl")?.takeIf { it.isNotBlank() }, ids("followerIds"), ids("followingIds"))
                }
                trySendSnapshotOrClose(ReadSnapshot(profile, cached, pending))
            } catch (invalid: Exception) { close(invalid) }
        }
        awaitClose { listener.remove() }
    }

    override fun observeAuthorWishes(viewer: String, target: String, includeFollowers: Boolean): Flow<ReadSnapshot<List<WishReadDocument>>> = callbackFlow {
        check(viewer == authenticatedUserId && target.isNotBlank() && '/' !in target)
        val authorQuery = db.collection("wishes").whereEqualTo("authorId", target)
        // Non-followers never subscribe to the author's Followers documents. Canonical public value is ALL.
        val query = if (includeFollowers) authorQuery else authorQuery.whereEqualTo("visibility", "ALL")
        val listener = query.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (authenticatedUserId != viewer || error != null || snap == null) {
                close(error ?: IllegalStateException("Author wishes unavailable."))
            } else trySendSnapshotOrClose(ReadSnapshot(
                snap.documents.map { WishReadDocument(it.id, it.data.orEmpty(), it.metadata.hasPendingWrites()) },
                snap.metadata.isFromCache || snap.documents.any { it.metadata.isFromCache },
                snap.metadata.hasPendingWrites() || snap.documents.any { it.metadata.hasPendingWrites() }))
        }
        awaitClose { listener.remove() }
    }
}
