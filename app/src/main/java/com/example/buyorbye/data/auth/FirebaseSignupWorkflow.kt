package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

internal class SignupAuthCollision(cause: Exception) : IllegalStateException(cause.message, cause)
internal class SignupCommitRejected(message: String, cause: Exception? = null) : IllegalStateException(message, cause)

/** Narrow signup/photo operations; implemented by the SDK adapter and exercised without SDK requests. */
internal interface SignupWorkflowGateway {
    val currentUid: String?
    fun imageType(uri: String): String
    suspend fun nicknameExists(key: String): Boolean
    suspend fun createAuth(email: String, password: String): String
    suspend fun authenticate(email: String, password: String): String
    suspend fun profileExists(uid: String): Boolean
    fun newPhotoPath(uid: String, mime: String): String
    suspend fun uploadPhoto(uid: String, path: String, uri: String, mime: String): String
    fun newAccount(uid: String, email: String, nickname: String, url: String): NewFirebaseAccount
    suspend fun commitAccount(account: NewFirebaseAccount, nicknameKey: String)
    suspend fun updatePhotoUrl(uid: String, url: String)
    suspend fun deletePhoto(uid: String, path: String)
    suspend fun deleteAuth(uid: String)
}

internal class FirebaseSignupWorkflow(private val gateway: SignupWorkflowGateway) {
    private val submission = Mutex()

    suspend fun signUp(email: String, password: String, nickname: String, photoUri: String?): Result<UserDto> {
        if (!submission.tryLock()) return Result.failure(IllegalStateException("Sign up is already in progress."))
        var uid: String? = null
        var authCreatedThisAttempt = false
        var photo: String? = null
        var transactionStarted = false
        try {
            val trimmed = nickname.trim()
            val key = NicknamePolicy.requireKey(trimmed)
            val mime = photoUri?.let(gateway::imageType) // Before nickname read/Auth creation.
            check(!gateway.nicknameExists(key)) { NicknamePolicy.ERROR_TAKEN }
            uid = try {
                gateway.createAuth(email, password).also { authCreatedThisAttempt = true }
            } catch (collision: SignupAuthCollision) {
                val recovered = try { gateway.authenticate(email, password) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { throw collision }
                // A failed lookup is never interpreted as a missing profile.
                if (gateway.profileExists(recovered)) throw collision
                recovered
            }
            check(uid.isNotBlank() && gateway.currentUid == uid) { "Authentication changed during sign up." }
            val url = if (photoUri != null && mime != null) {
                photo = gateway.newPhotoPath(uid, mime)
                try { gateway.uploadPhoto(uid, requireNotNull(photo), photoUri, mime) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { throw IllegalStateException(PROFILE_UPLOAD_FAILED, error) }
            } else ""
            check(url.isEmpty() || url.startsWith("https://")) { "Could not verify the profile photo URL." }
            val account = gateway.newAccount(uid, email, trimmed, url)
            check(gateway.currentUid == uid) { "Authentication changed during sign up." }
            transactionStarted = true
            gateway.commitAccount(account, key)
            return Result.success(account.user)
        } catch (error: Exception) {
            val user = uid
            // An ambiguous/cancelled transaction can still commit. Never delete its Auth/photo.
            val definite = !transactionStarted || error is SignupCommitRejected
            val absent = if (user != null && definite) withContext(NonCancellable) {
                runCatching { gateway.currentUid == user && !gateway.profileExists(user) }.getOrDefault(false)
            } else false
            var failure = error
            if (user != null && absent) withContext(NonCancellable) {
                photo?.let { path -> runCatching { gateway.deletePhoto(user, path) }.exceptionOrNull()?.let {
                    failure.addSuppressed(it)
                    if (failure !is CancellationException) failure = IllegalStateException(
                        "${failure.message} Profile photo cleanup could not be confirmed.", failure)
                } }
                // Recovery authenticates an existing account; this attempt never owns its deletion.
                if (authCreatedThisAttempt) {
                    failure = resolveSignUpProfileFailure(failure) { gateway.deleteAuth(user) }
                }
            } else if (user != null && error !is CancellationException) {
                failure = IllegalStateException("${error.message} Account status is not confirmed; no account or photo was deleted. Check its status before retrying.", error)
            }
            if (error is CancellationException) throw error.apply { if (failure !== error) addSuppressed(failure) }
            return Result.failure(failure)
        } finally { submission.unlock() }
    }

    /** Repository capability only; no new photo-edit UI. Old photos are never deleted. */
    suspend fun updateProfileImage(uri: String): Result<String> {
        var path: String? = null
        var uid: String? = null
        var updateStarted = false
        return try {
            uid = checkNotNull(gateway.currentUid) { "You are not signed in." }
            val mime = gateway.imageType(uri)
            check(gateway.profileExists(uid)) { "User profile not found." }
            path = gateway.newPhotoPath(uid, mime)
            val url = gateway.uploadPhoto(uid, path, uri, mime)
            check(url.startsWith("https://") && gateway.currentUid == uid)
            updateStarted = true
            gateway.updatePhotoUrl(uid, url)
            Result.success(url)
        } catch (error: Exception) {
            if (uid != null && path != null && (!updateStarted || error is SignupCommitRejected)) {
                withContext(NonCancellable) { runCatching { gateway.deletePhoto(uid, path) }.exceptionOrNull()?.let(error::addSuppressed) }
            }
            if (error is CancellationException) throw error
            Result.failure(error)
        }
    }

    companion object {
        const val PROFILE_UPLOAD_FAILED = "Could not upload the profile photo. Please try again."
        const val NOT_PROFILE_IMAGE = "Please choose an image file for your profile photo."
    }
}
