package com.example.buyorbye.data.auth

import android.net.Uri
import com.example.buyorbye.data.model.NicknameDto
import com.example.buyorbye.data.storage.imageFileExtensionFor
import com.example.buyorbye.data.storage.imageMimeTypeOf
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

internal class FirestoreSignupWorkflowGateway(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage,
) : SignupWorkflowGateway {
    override val currentUid get() = auth.currentUser?.uid
    override fun imageType(uri: String) = imageMimeTypeOf(storage.app.applicationContext.contentResolver, Uri.parse(uri))
        ?: throw IllegalArgumentException(FirebaseSignupWorkflow.NOT_PROFILE_IMAGE)
    override suspend fun nicknameExists(key: String) = db.collection("nicknames").document(key).get(Source.SERVER).await().let {
        check(!it.metadata.isFromCache && !it.metadata.hasPendingWrites()); it.exists()
    }
    override suspend fun createAuth(email: String, password: String): String = try {
        checkNotNull(auth.createUserWithEmailAndPassword(email, password).await().user?.uid)
    } catch (collision: FirebaseAuthUserCollisionException) { throw SignupAuthCollision(collision) }
    override suspend fun authenticate(email: String, password: String) =
        checkNotNull(auth.signInWithEmailAndPassword(email, password).await().user?.uid)
    override suspend fun profileExists(uid: String): Boolean {
        check(currentUid == uid)
        val doc = db.collection("users").document(uid).get(Source.SERVER).await()
        check(currentUid == uid && !doc.metadata.isFromCache && !doc.metadata.hasPendingWrites())
        return doc.exists()
    }
    override fun newPhotoPath(uid: String, mime: String) = "profile_images/$uid/${UUID.randomUUID()}.${imageFileExtensionFor(mime)}"
    override suspend fun uploadPhoto(uid: String, path: String, uri: String, mime: String): String {
        check(currentUid == uid && path.startsWith("profile_images/$uid/"))
        val ref = storage.reference.child(path)
        ref.putFile(Uri.parse(uri), StorageMetadata.Builder().setContentType(mime).build()).await()
        check(currentUid == uid)
        return ref.downloadUrl.await().toString()
    }
    override fun newAccount(uid: String, email: String, nickname: String, url: String) =
        newFirebaseAccount(uid, email, nickname, url,
            db.collection("users").document(uid).collection("pointHistory").document().id, System.currentTimeMillis())
    override suspend fun commitAccount(account: NewFirebaseAccount, nicknameKey: String) = rejectedOrUnknown {
        val uid = account.user.uid
        db.runTransaction { transaction ->
            check(currentUid == uid)
            val user = db.collection("users").document(uid)
            val nickname = db.collection("nicknames").document(nicknameKey)
            val exists = transaction.get(user).exists()
            val owner = transaction.get(nickname).getString("uid")
            if (exists) throw SignupCommitRejected("User profile already exists.")
            if (owner != null && owner != uid) throw SignupCommitRejected(NicknamePolicy.ERROR_TAKEN)
            transaction.set(nickname, NicknameDto(uid, account.user.nickname))
            transaction.set(user, account.user)
            transaction.set(user.collection("pointHistory").document(account.welcomeHistory.historyId), account.welcomeHistory)
            Unit
        }.await()
    }
    override suspend fun updatePhotoUrl(uid: String, url: String) = rejectedOrUnknown {
        check(currentUid == uid)
        db.collection("users").document(uid).update("profileImageUrl", url).await(); Unit
    }
    override suspend fun deletePhoto(uid: String, path: String) {
        check(currentUid == uid && path.startsWith("profile_images/$uid/"))
        storage.reference.child(path).delete().await()
    }
    override suspend fun deleteAuth(uid: String) {
        check(currentUid == uid)
        checkNotNull(auth.currentUser).delete().await()
    }
    private suspend fun rejectedOrUnknown(block: suspend () -> Unit) {
        try { block() } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: FirebaseFirestoreException) {
            if (error.code in setOf(FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    FirebaseFirestoreException.Code.INVALID_ARGUMENT, FirebaseFirestoreException.Code.FAILED_PRECONDITION,
                    FirebaseFirestoreException.Code.UNAUTHENTICATED)) throw SignupCommitRejected(error.message ?: "Profile transaction rejected.", error)
            throw error
        }
    }
}
