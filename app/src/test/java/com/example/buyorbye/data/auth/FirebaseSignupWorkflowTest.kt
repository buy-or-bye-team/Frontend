package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class FirebaseSignupWorkflowTest {
    private class Fake : SignupWorkflowGateway {
        override var currentUid: String? = null
        val events = mutableListOf<String>()
        var imageError: Exception? = null
        var nicknameTaken = false
        var collision = false
        var credentialError = false
        var exists = false
        var lookupError = false
        var failedLookupNumbers = emptySet<Int>()
        private var lookupCount = 0
        private var photoCount = 0
        val photoObjects = mutableSetOf<String>()
        val committedNicknameKeys = mutableListOf<String>()
        var uploadError: Exception? = null
        var commitError: Exception? = null
        var updateError: Exception? = null
        var cleanupError = false
        var authCleanupError = false
        var commitMakesProfile = false
        var account: NewFirebaseAccount? = null
        var pauseUpload: CompletableDeferred<Unit>? = null
        override fun imageType(uri: String): String { events += "mime:$uri"; imageError?.let { throw it }; return "image/png" }
        override suspend fun nicknameExists(key: String): Boolean { events += "nickname:$key"; return nicknameTaken }
        override suspend fun createAuth(email: String, password: String): String { events += "create"; if (collision) throw SignupAuthCollision(IllegalStateException("collision")); currentUid = "new"; return "new" }
        override suspend fun authenticate(email: String, password: String): String { events += "authenticate"; check(!credentialError); currentUid = "existing"; return "existing" }
        override suspend fun profileExists(uid: String): Boolean { events += "lookup:$uid"; lookupCount++; check(!lookupError && lookupCount !in failedLookupNumbers); return exists }
        override fun newPhotoPath(uid: String, mime: String): String {
            photoCount++
            return "profile_images/$uid/${if (photoCount == 1) "new" else "retry-$photoCount"}.png"
        }
        override suspend fun uploadPhoto(uid: String, path: String, uri: String, mime: String): String {
            assertEquals(uid, currentUid); assertEquals("image/png", mime); events += "upload:$uri"; photoObjects += path; pauseUpload?.await(); uploadError?.let { throw it }; return "https://local.invalid/new.png"
        }
        override fun newAccount(uid: String, email: String, nickname: String, url: String) = newFirebaseAccount(uid,email,nickname,url,"one",1).also { account = it }
        override suspend fun commitAccount(account: NewFirebaseAccount, nicknameKey: String) { events += "commit"; if (commitMakesProfile) exists = true; commitError?.let { throw it }; exists = true; committedNicknameKeys += nicknameKey }
        override suspend fun updatePhotoUrl(uid: String, url: String) { events += "update"; updateError?.let { throw it } }
        override suspend fun deletePhoto(uid: String, path: String) { events += "delete:$path"; check(!cleanupError); photoObjects -= path }
        override suspend fun deleteAuth(uid: String) { events += "deleteAuth:$uid"; check(!authCleanupError); currentUid = null }
    }
    private suspend fun Fake.signup(photo: String? = "content://local/selected.png") = FirebaseSignupWorkflow(this).signUp("fixture@local.invalid","fixture-password","  FreshName  ",photo)
    @Test fun photoUriOrderDownloadUrlAndSingle200PHistory() = runBlocking {
        val f=Fake(); val result=f.signup().getOrThrow()
        assertEquals(listOf("mime:content://local/selected.png","nickname:freshname","create","upload:content://local/selected.png","commit"),f.events)
        assertEquals("https://local.invalid/new.png",result.profileImageUrl); assertEquals("FreshName",result.nickname)
        assertEquals(200,result.points); assertEquals(200,f.account!!.welcomeHistory.amount)
    }
    @Test fun optionalPhotoSkipsAllImageOperations() = runBlocking { val f=Fake(); assertEquals("",f.signup(null).getOrThrow().profileImageUrl); assertEquals(listOf("nickname:freshname","create","commit"),f.events) }
    @Test fun invalidNicknameBeforeMimeOrAuth() = runBlocking { val f=Fake(); assertTrue(FirebaseSignupWorkflow(f).signUp("e","p","", "content://x").isFailure); assertTrue(f.events.isEmpty()) }
    @Test fun nonImageRejectedBeforeNicknameReadAndAuth() = runBlocking { val f=Fake(); f.imageError=IllegalArgumentException(FirebaseSignupWorkflow.NOT_PROFILE_IMAGE); assertEquals(FirebaseSignupWorkflow.NOT_PROFILE_IMAGE,f.signup().exceptionOrNull()!!.message); assertEquals(1,f.events.size) }
    @Test fun nicknamePrecheckPreventsAuth() = runBlocking { val f=Fake();f.nicknameTaken=true;assertTrue(f.signup().isFailure);assertFalse(f.events.contains("create")) }
    @Test fun uploadFailureFailsSignupAndCleansPhotoBeforeAuth() = runBlocking { val f=Fake();f.uploadError=IllegalStateException("upload"); assertEquals(FirebaseSignupWorkflow.PROFILE_UPLOAD_FAILED,f.signup().exceptionOrNull()!!.message); assertEquals(listOf("delete:profile_images/new/new.png","deleteAuth:new"),f.events.takeLast(2)); assertFalse(f.events.contains("commit")) }
    @Test fun confirmedTransactionRejectionCleansNewPhotoThenAuth() = runBlocking { val f=Fake(); f.commitError=SignupCommitRejected(NicknamePolicy.ERROR_TAKEN); assertTrue(f.signup().isFailure);assertEquals(listOf("delete:profile_images/new/new.png","deleteAuth:new"),f.events.takeLast(2)) }
    @Test fun unknownTransactionNeverDeletesPossiblyCommittedAccount() = runBlocking { val f=Fake(); f.commitError=IllegalStateException("network"); assertTrue(f.signup().isFailure); assertFalse(f.events.any { it.startsWith("delete") });assertEquals("new",f.currentUid) }
    @Test fun committedProfileProtectsAccountEvenOnDefiniteRejection() = runBlocking { val f=Fake(); f.commitMakesProfile=true; f.commitError=SignupCommitRejected("already exists");assertTrue(f.signup().isFailure);assertFalse(f.events.any { it.startsWith("delete") }) }
    @Test fun failedServerLookupNeverAllowsCleanup() = runBlocking { val f=Fake();f.lookupError=true;f.uploadError=IllegalStateException();assertTrue(f.signup().isFailure);assertFalse(f.events.any { it.startsWith("delete") }) }
    @Test fun photoCleanupFailureStillAttemptsAuthAndReportsUnconfirmedPhoto() = runBlocking { val f=Fake();f.cleanupError=true;f.uploadError=IllegalStateException();assertTrue(f.signup().exceptionOrNull()!!.message!!.contains("cleanup could not be confirmed"));assertEquals("deleteAuth:new",f.events.last()) }
    @Test fun authCleanupFailureReportedWithoutClaimingRollbackSuccess() = runBlocking { val f=Fake();f.authCleanupError=true;f.uploadError=IllegalStateException();assertTrue(f.signup().exceptionOrNull() is SignUpRollbackFailure) }
    @Test fun authOnlyRecoveryUsesSameCredentialsAndOneWelcomeTransaction() = runBlocking { val f=Fake();f.collision=true;assertEquals("existing",f.signup().getOrThrow().uid);assertTrue(f.events.indexOf("lookup:existing")<f.events.indexOf("upload:content://local/selected.png"));assertEquals(1,f.events.count { it=="commit" }) }
    @Test fun normalExistingProfileRejectsCollisionWithoutUploadOrCleanup() = runBlocking { val f=Fake();f.collision=true;f.exists=true;assertTrue(f.signup().exceptionOrNull() is SignupAuthCollision);assertFalse(f.events.any { it.startsWith("upload") || it.startsWith("delete") });assertNull(f.account) }
    @Test fun wrongCredentialsDoNotRecoverOrDeleteAccount() = runBlocking { val f=Fake();f.collision=true;f.credentialError=true;assertTrue(f.signup().exceptionOrNull() is SignupAuthCollision);assertNull(f.account);assertFalse(f.events.any { it.startsWith("lookup") || it.startsWith("delete") }) }
    @Test fun collisionLookupFailureIsNotMissingProfile() = runBlocking { val f=Fake();f.collision=true;f.lookupError=true;assertTrue(f.signup().isFailure);assertNull(f.account);assertFalse(f.events.any { it.startsWith("upload") || it.startsWith("delete") }) }
    @Test fun transactionCancellationPreservesAuthAndPhoto() = runBlocking { val f=Fake(); f.commitError=CancellationException("cancel");try { f.signup();fail() } catch (_:CancellationException) {};assertFalse(f.events.any { it.startsWith("delete") }) }
    @Test fun uploadCancellationCleansOnlyConfirmedIncompleteAccount() = runBlocking { val f=Fake();f.uploadError=CancellationException("cancel");try { f.signup();fail() }catch (_:CancellationException) {};assertEquals(listOf("delete:profile_images/new/new.png","deleteAuth:new"),f.events.takeLast(2)) }
    @Test fun concurrentSubmissionDoesNotCreateDuplicateAccountOrReward() = runBlocking { val f=Fake(); f.pauseUpload=CompletableDeferred();val workflow=FirebaseSignupWorkflow(f);val first=async { workflow.signUp("e","p","FreshName","content://x") };yield();assertTrue(workflow.signUp("e","p","FreshName","content://x").isFailure);f.pauseUpload!!.complete(Unit);first.await().getOrThrow();assertEquals(1,f.events.count { it=="create" });assertEquals(1,f.events.count { it=="commit" }) }
    @Test fun profileUpdateKeepsOldPhotoAndNeverCreatesAuthOrReward() = runBlocking { val f=Fake();f.currentUid="existing";f.exists=true;assertEquals("https://local.invalid/new.png",FirebaseSignupWorkflow(f).updateProfileImage("content://local/new.png").getOrThrow());assertFalse(f.events.any { it.startsWith("delete") || it=="create" || it=="commit" });assertNull(f.account) }
    @Test fun rejectedProfileUpdateDeletesOnlyNewPhoto() = runBlocking { val f=Fake();f.currentUid="existing";f.exists=true;f.updateError=SignupCommitRejected("rejected");assertTrue(FirebaseSignupWorkflow(f).updateProfileImage("content://x").isFailure);assertEquals("delete:profile_images/existing/new.png",f.events.last());assertFalse(f.events.any { it.startsWith("deleteAuth") }) }
    @Test fun ambiguousProfileUpdatePreservesPotentiallyReferencedNewAndOldPhotos() = runBlocking { val f=Fake();f.currentUid="existing";f.exists=true;f.updateError=IllegalStateException("network");assertTrue(FirebaseSignupWorkflow(f).updateProfileImage("content://x").isFailure);assertFalse(f.events.any { it.startsWith("delete") }) }

    @Test fun recoveredUploadFailurePreservesAuthAndDeletesOnlyThisAttemptsPhoto() = runBlocking {
        val f = Fake().apply {
            collision = true
            uploadError = IllegalStateException("upload")
            photoObjects += "profile_images/existing/old.png"
        }
        assertEquals(FirebaseSignupWorkflow.PROFILE_UPLOAD_FAILED, f.signup().exceptionOrNull()!!.message)
        assertEquals("existing", f.currentUid)
        assertEquals(setOf("profile_images/existing/old.png"), f.photoObjects)
        assertEquals(listOf("delete:profile_images/existing/new.png"), f.events.filter { it.startsWith("delete") })
        assertFalse(f.events.contains("commit"))
    }

    @Test fun recoveredRejectedCommitPreservesAuthAndDeletesOnlyThisAttemptsPhoto() = runBlocking {
        val f = Fake().apply {
            collision = true
            commitError = SignupCommitRejected(NicknamePolicy.ERROR_TAKEN)
            photoObjects += "profile_images/existing/old.png"
        }
        assertEquals(NicknamePolicy.ERROR_TAKEN, f.signup().exceptionOrNull()!!.message)
        assertEquals("existing", f.currentUid)
        assertEquals(setOf("profile_images/existing/old.png"), f.photoObjects)
        assertEquals(listOf("delete:profile_images/existing/new.png"), f.events.filter { it.startsWith("delete") })
    }

    @Test fun recoveredUnknownCommitPreservesAuthAndPotentiallyReferencedPhoto() = runBlocking {
        val f = Fake().apply {
            collision = true
            commitError = IllegalStateException("network")
            photoObjects += "profile_images/existing/old.png"
        }
        assertTrue(f.signup().exceptionOrNull()!!.message!!.contains("Account status is not confirmed"))
        assertEquals("existing", f.currentUid)
        assertEquals(setOf("profile_images/existing/old.png", "profile_images/existing/new.png"), f.photoObjects)
        assertFalse(f.events.any { it.startsWith("delete") })
    }

    @Test fun recoveredCommittedProfileProtectsAuthAndPhotoEvenOnDefiniteRejection() = runBlocking {
        val f = Fake().apply {
            collision = true
            commitMakesProfile = true
            commitError = SignupCommitRejected("already exists")
        }
        assertTrue(f.signup().isFailure)
        assertTrue(f.exists)
        assertEquals("existing", f.currentUid)
        assertEquals(setOf("profile_images/existing/new.png"), f.photoObjects)
        assertFalse(f.events.any { it.startsWith("delete") })
    }

    @Test fun recoveredCleanupLookupFailureDoesNotTreatProfileAsAbsent() = runBlocking {
        val f = Fake().apply {
            collision = true
            failedLookupNumbers = setOf(2)
            uploadError = IllegalStateException("upload")
        }
        assertTrue(f.signup().exceptionOrNull()!!.message!!.contains("Account status is not confirmed"))
        assertEquals("existing", f.currentUid)
        assertEquals(setOf("profile_images/existing/new.png"), f.photoObjects)
        assertFalse(f.events.any { it.startsWith("delete") })
    }

    @Test fun recoveredUploadCancellationPreservesAuthAndCleansOnlyNewPhoto() = runBlocking {
        val f = Fake().apply { collision = true; uploadError = CancellationException("cancel") }
        try { f.signup(); fail("Expected cancellation") } catch (_: CancellationException) { }
        assertEquals("existing", f.currentUid)
        assertTrue(f.photoObjects.isEmpty())
        assertEquals(listOf("delete:profile_images/existing/new.png"), f.events.filter { it.startsWith("delete") })
    }

    @Test fun recoveredPhotoCleanupFailureStillNeverDeletesAuth() = runBlocking {
        val f = Fake().apply {
            collision = true
            cleanupError = true
            uploadError = IllegalStateException("upload")
        }
        assertTrue(f.signup().exceptionOrNull()!!.message!!.contains("cleanup could not be confirmed"))
        assertEquals("existing", f.currentUid)
        assertEquals(setOf("profile_images/existing/new.png"), f.photoObjects)
        assertFalse(f.events.any { it.startsWith("deleteAuth") })
    }

    @Test fun recoveredAccountCanRetrySameWorkflowAfterUploadFailureWithOneWelcomeCommit() = runBlocking {
        val f = Fake().apply { collision = true; uploadError = IllegalStateException("upload") }
        val workflow = FirebaseSignupWorkflow(f)
        assertTrue(workflow.signUp("fixture@local.invalid", "fixture-password", " FreshName ", "content://local/photo.png").isFailure)
        assertEquals("existing", f.currentUid)
        f.uploadError = null
        val user = workflow.signUp("fixture@local.invalid", "fixture-password", " FreshName ", "content://local/photo.png").getOrThrow()
        assertEquals("existing", user.uid)
        assertEquals("FreshName", user.nickname)
        assertEquals(200, user.points)
        assertEquals(200, f.account!!.welcomeHistory.amount)
        assertEquals(listOf("freshname"), f.committedNicknameKeys)
        assertEquals(1, f.events.count { it == "commit" })
        assertEquals(setOf("profile_images/existing/retry-2.png"), f.photoObjects)
        assertFalse(f.events.any { it.startsWith("deleteAuth") })
    }
}
