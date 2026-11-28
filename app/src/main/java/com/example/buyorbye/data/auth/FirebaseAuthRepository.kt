package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.NicknameDto
import com.example.buyorbye.data.model.PointHistoryDto
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.trySendSnapshotOrClose
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Selected Backend email authentication and session operations. Never used by the Mock default path. */
class FirebaseAuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FirebaseSessionGateway {
    private val usersCollection = db.collection("users")
    private val nicknamesCollection = db.collection("nicknames")

    fun getCurrentFirebaseUser(): FirebaseUser? = auth.currentUser

    override fun getCurrentUserId(): String? = auth.currentUser?.uid

    override suspend fun getCurrentUserProfile(): Result<UserDto?> {
        return try {
            val uid = getCurrentUserId() ?: return Result.success(null)
            val snapshot = usersCollection.document(uid).get(Source.SERVER).await()
            if (!snapshot.exists()) {
                Result.success(null)
            } else {
                Result.success(FirebaseUserProfileValidator.fromDocument(snapshot.get("points"), uid) {
                    snapshot.toObject(UserDto::class.java)
                })
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        nickname: String,
        profileImageUrl: String,
    ): Result<UserDto> {
        return try {
            val trimmedNickname = nickname.trim()
            val nicknameKey = NicknamePolicy.requireKey(trimmedNickname)

            if (nicknamesCollection.document(nicknameKey).get().await().exists()) {
                throw IllegalStateException(NicknamePolicy.ERROR_TAKEN)
            }

            val authResult = auth.createUserWithEmailAndPassword(email, password).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(IllegalStateException(
                    "Authentication request completed, but account status is unknown. " +
                        "Check its status before signing up again."
                ))

            val newUser = UserDto(
                uid = firebaseUser.uid,
                email = email,
                nickname = trimmedNickname,
                profileImageUrl = profileImageUrl,
                points = WELCOME_POINTS,
            )

            try {
                db.runTransaction { transaction ->
                    val nicknameRef = nicknamesCollection.document(nicknameKey)
                    val owner = transaction.get(nicknameRef).getString("uid")
                    if (owner != null && owner != firebaseUser.uid) {
                        throw IllegalStateException(NicknamePolicy.ERROR_TAKEN)
                    }
                    createUserDocuments(transaction, newUser, nicknameKey)
                }.await()
            } catch (error: Exception) {
                throw resolveSignUpProfileFailure(error) { firebaseUser.delete().await() }
            }

            Result.success(newUser)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): Result<UserDto> {
        return try {
            val authResult = auth.signInWithEmailAndPassword(email, password).await()
            val uid = authResult.user?.uid
                ?: return Result.failure(Exception("Sign in failed."))

            val userSnapshot = usersCollection.document(uid).get().await()
            if (!userSnapshot.exists()) return Result.failure(Exception("User profile not found."))
            val userDto = FirebaseUserProfileValidator.fromDocument(userSnapshot.get("points"), uid) {
                userSnapshot.toObject(UserDto::class.java)
            }

            reserveLegacyNickname(userDto)
            Result.success(userDto)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override fun signOut() {
        auth.signOut()
    }

    override fun observeCurrentUser(): Flow<UserDto?> = flow {
        val uid = getCurrentUserId()
        if (uid == null) emit(null)
        else emitAll(profileSnapshots(uid, serverOnly = false).map { it.value })
    }

    /** One user document supplies the balance and both relationship arrays at the same revision. */
    internal fun observeProfileSnapshots(uid: String): Flow<ReadSnapshot<UserDto?>> =
        profileSnapshots(uid, serverOnly = true)

    private fun profileSnapshots(uid: String, serverOnly: Boolean): Flow<ReadSnapshot<UserDto?>> = callbackFlow {
        check(uid.isNotBlank() && uid == getCurrentUserId())
        val metadata = if (serverOnly) MetadataChanges.INCLUDE else MetadataChanges.EXCLUDE
        val listener = usersCollection.document(uid).addSnapshotListener(metadata) { snapshot, error ->
            if (uid != getCurrentUserId()) {
                close(IllegalStateException("Authentication changed."))
                return@addSnapshotListener
            }
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot == null) {
                close(IllegalStateException("Missing profile snapshot."))
                return@addSnapshotListener
            }
            val cached = snapshot.metadata.isFromCache
            val pending = snapshot.metadata.hasPendingWrites()
            if (serverOnly && (cached || pending)) {
                trySendSnapshotOrClose(ReadSnapshot(null, cached, pending))
                return@addSnapshotListener
            }
            try {
                val profile = if (snapshot.exists()) FirebaseUserProfileValidator.fromDocument(snapshot.get("points"), uid) {
                    for (field in listOf("followingIds", "followerIds")) {
                        val ids = snapshot.get(field)
                        require(ids == null || ids is List<*> && ids.all { it is String })
                    }
                    snapshot.toObject(UserDto::class.java)
                } else null
                trySendSnapshotOrClose(ReadSnapshot(profile, cached, pending))
            } catch (invalidProfile: Exception) {
                close(invalidProfile)
            }
        }
        awaitClose { listener.remove() }
    }

    override suspend fun checkNickname(nickname: String): Result<Boolean> {
        return try {
            val key = NicknamePolicy.requireKey(nickname)
            val owner = nicknamesCollection.document(key).get().await().getString("uid")
            Result.success(owner == null || owner == getCurrentUserId())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun createUserDocuments(transaction: Transaction, user: UserDto, nicknameKey: String) {
        val userRef = usersCollection.document(user.uid)
        val historyRef = userRef.collection("pointHistory").document()

        transaction.set(nicknamesCollection.document(nicknameKey), NicknameDto(uid = user.uid, nickname = user.nickname))
        transaction.set(userRef, user)
        transaction.set(
            historyRef,
            PointHistoryDto(
                historyId = historyRef.id,
                amount = WELCOME_POINTS,
                reason = "Sign-up welcome bonus",
            ),
        )
    }

    private suspend fun reserveLegacyNickname(user: UserDto) {
        if (user.uid.isBlank() || NicknamePolicy.validate(user.nickname) != null) return
        val ref = nicknamesCollection.document(NicknamePolicy.toKey(user.nickname))
        try {
            db.runTransaction { transaction ->
                if (!transaction.get(ref).exists()) {
                    transaction.set(ref, NicknameDto(uid = user.uid, nickname = user.nickname.trim()))
                }
                null
            }.await()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Legacy reservation is best effort; an existing account can still sign in.
        }
    }

    private companion object {
        const val WELCOME_POINTS = 100
    }
}
