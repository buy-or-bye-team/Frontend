package com.example.buyorbye.data.feed.write

import com.example.buyorbye.data.auth.FirebaseUserProfileValidator
import com.example.buyorbye.data.model.UserDto
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** No operation is started until one of the suspend methods is called. */
class FirestoreWishDocumentWriteGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val clock: Clock = Clock.systemUTC(),
) : WishDocumentWriteGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid
    override fun newWishId(): String = firestore.collection("wishes").document().id

    override suspend fun loadServerProfile(userId: String): Result<UserDto> {
        if (userId.isBlank() || authenticatedUserId != userId)
            return Result.failure(IllegalStateException("Authentication changed."))
        return try {
            val snapshot = firestore.collection("users").document(userId).get(Source.SERVER).await()
            if (!snapshot.exists()) Result.failure(IllegalStateException("User profile not found."))
            else Result.success(FirebaseUserProfileValidator.fromDocument(snapshot.get("points"), userId) {
                snapshot.toObject(UserDto::class.java)
            })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun createWish(userId: String, author: UserDto, wish: ValidatedWishWrite,
        imageUrls: List<String>, wishId: String): WishTransactionResult {
        if (userId.isBlank() || author.uid != userId || authenticatedUserId != userId)
            return WishTransactionResult.AuthenticationFailure("Authentication changed.")
        if (wishId.isBlank() || '/' in wishId)
            return WishTransactionResult.ConfirmedFailure("Invalid Wish document ID.")
        val userRef = firestore.collection("users").document(userId)
        val wishRef = firestore.collection("wishes").document(wishId)
        val historyRef = userRef.collection("pointHistory").document()
        return try {
            firestore.runTransaction { transaction ->
                if (authenticatedUserId != userId) throw AuthenticationChangedException()
                val userSnapshot = transaction.get(userRef)
                if (!userSnapshot.exists()) throw UserMissingException()
                val currentProfile = FirebaseUserProfileValidator.fromDocument(userSnapshot.get("points"), userId) {
                    userSnapshot.toObject(UserDto::class.java)
                }
                if (currentProfile.points < WishWritePolicy.POINT_COST)
                    throw InsufficientPointsException(currentProfile.points)
                val now = clock.millis()
                transaction.update(userRef, "points", FieldValue.increment(-WishWritePolicy.POINT_COST.toLong()))
                transaction.set(wishRef, WishWritePolicy.wishFields(wishRef.id, userId,
                    currentProfile.nickname, currentProfile.profileImageUrl, wish, imageUrls, now))
                transaction.set(historyRef, WishWritePolicy.pointHistoryFields(historyRef.id, wish.title, now))
            }.await()
            WishTransactionResult.Success(wishRef.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: UserMissingException) {
            WishTransactionResult.UserMissing
        } catch (error: InsufficientPointsException) {
            WishTransactionResult.InsufficientPoints(error.balance)
        } catch (_: AuthenticationChangedException) {
            WishTransactionResult.AuthenticationFailure("Authentication changed.")
        } catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    WishTransactionResult.ConfirmedFailure("Wish transaction was rejected.")
                else -> WishTransactionResult.OutcomeUnknown(wishRef.id)
            }
        } catch (_: Exception) {
            // The SDK task may have committed even when its response did not arrive.
            WishTransactionResult.OutcomeUnknown(wishRef.id)
        }
    }

    private class UserMissingException : IllegalStateException()
    private class AuthenticationChangedException : IllegalStateException()
    private class InsufficientPointsException(val balance: Int) : IllegalStateException()
}
