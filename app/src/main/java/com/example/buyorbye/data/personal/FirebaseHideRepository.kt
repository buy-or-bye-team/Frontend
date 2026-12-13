package com.example.buyorbye.data.personal

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

internal class FirebaseHideRepository(
    private val currentUid: () -> String?,
    private val setDocument: suspend (String, Map<String, Any>) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    constructor(store: FirestorePersonalWishGateway, db: FirebaseFirestore = FirebaseFirestore.getInstance()) :
        this({ store.authenticatedUserId }, { path, fields -> db.document(path).set(fields).await() })

    suspend fun hideWish(uid: String, wishId: String): Result<Unit> {
        if (uid.isBlank() || '/' in uid || uid != currentUid() || wishId.isBlank() || '/' in wishId)
            return Result.failure(IllegalArgumentException("Invalid hide request"))
        return try {
            setDocument("users/$uid/hiddenWishes/$wishId", mapOf("wishId" to wishId, "hiddenAt" to now()))
            check(uid == currentUid()) { "Session changed during hide" }
            Result.success(Unit)
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
}
