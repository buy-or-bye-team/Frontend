package com.example.buyorbye.data.feed.write

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.model.UserDto
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseWishWriteRepositoryTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private fun request(id: String = "op-1", uid: String = "user-1", photos: List<String> = emptyList(),
        price: Long = 799L) = WishWriteRequest(uid, id, "  Camera  ", price,
        WishCategory.Electronics, FeedScope.Friends, "  Description  ", photos, now.plusSeconds(3600))

    private fun repository(docs: FakeDocuments, images: FakeImages = FakeImages(),
        cleanup: WishImageCleanupGateway = WishImageCleanupGateway { _, _ -> WishImageDeleteResult.Deleted },
        diagnostics: WishWriteDiagnostics = WishWriteDiagnostics()) =
        FirebaseWishWriteRepository(docs, images, cleanup, clock, diagnostics) { uid ->
            "wish_images/$uid/00000000-0000-0000-0000-${(images.paths.size + 1).toString().padStart(12, '0')}.jpg"
        }

    @Test fun inputRejectionDiagnosticsStopBeforeTransactionAndHaveNoCleanupTarget() = runBlocking {
        val lines = mutableListOf<String>()
        val diagnostics = WishWriteDiagnostics(true, lines::add)
        val docs = FakeDocuments()
        val images = FakeImages().apply { results += WishImageUploadResult.InputRejected("bad JPEG") }
        val result = repository(docs, images, diagnostics = diagnostics)
            .submit(request(photos = listOf("content://one")))
        assertTrue(result is WishWriteResult.ImageFailure)
        assertEquals(0, docs.transactions)
        assertEquals(listOf("AttemptStarted", "ProfileConfirmed", "ImageStarted", "ObjectTracked",
            "CleanupDecision", "CleanupFinished", "AttemptFinished"),
            lines.map { it.substringAfter("event=").substringBefore(" ") })
        assertTrue(lines.any { it.contains("outcome=InputRejected") })
        assertTrue(lines.any { it.contains("cleanupStatus=NoTargets") })
        assertTrue(lines.none { it.contains("TransactionStarted") || it.contains("content://") })
    }

    @Test fun downloadFailureDiagnosticsShowConfirmedUploadCleanupAndNoTransaction() = runBlocking {
        val lines = mutableListOf<String>()
        val diagnostics = WishWriteDiagnostics(true, lines::add)
        val docs = FakeDocuments()
        val images = FakeImages().apply { results += WishImageUploadResult.DownloadUrlFailed("no URL") }
        val cleanup = RecordingCleanup()
        val result = repository(docs, images, cleanup, diagnostics)
            .submit(request(photos = listOf("content://one")))
        assertTrue(result is WishWriteResult.ImageFailure)
        assertEquals(0, docs.transactions)
        assertEquals(1, cleanup.paths.size)
        assertTrue(lines.any { it.contains("event=ObjectTracked") && it.contains("objectState=Uploaded") })
        assertTrue(lines.any { it.contains("event=CleanupObjectStarted") })
        assertTrue(lines.any { it.contains("event=CleanupObjectResult") && it.contains("outcome=Deleted") })
        assertTrue(lines.any { it.contains("event=CleanupFinished") && it.contains("cleanupStatus=Complete") })
        assertTrue(lines.none { it.contains("TransactionStarted") || it.contains("no URL") ||
            it.contains("wish_images/") })
    }

    @Test fun transactionUnknownDiagnosticsSkipCleanupAndPreserveResult() = runBlocking {
        val lines = mutableListOf<String>()
        val diagnostics = WishWriteDiagnostics(true, lines::add)
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.OutcomeUnknown("possible") }
        val cleanup = RecordingCleanup()
        val result = repository(docs, FakeImages(), cleanup, diagnostics)
            .submit(request(photos = listOf("content://one")))
        assertTrue(result is WishWriteResult.OutcomeUnknown)
        assertEquals(1, docs.transactions)
        assertTrue(cleanup.paths.isEmpty())
        assertTrue(lines.any { it.contains("event=TransactionStarted") })
        assertTrue(lines.any { it.contains("event=TransactionUnknown") })
        assertTrue(lines.any { it.contains("event=CleanupDecision") && it.contains("outcome=SkippedUnknown") })
        assertTrue(lines.none { it.contains("event=CleanupObjectStarted") })
    }

    @Test fun throwingDiagnosticSinkDoesNotChangeWriteResult() = runBlocking {
        val diagnostics = WishWriteDiagnostics(true) { throw IllegalStateException("logging failure") }
        val docs = FakeDocuments()
        val result = repository(docs, diagnostics = diagnostics).submit(request())
        assertTrue(result is WishWriteResult.Success)
        assertEquals(1, docs.transactions)
    }

    @Test fun successfulTransactionReturnsRealWishIdAndPreservesImageOrder() = runBlocking {
        val docs = FakeDocuments()
        val images = FakeImages()
        val repo = repository(docs, images)
        val result = repo.submit(request(photos = listOf("content://first", "content://second")))
        assertEquals("allocated-wish", (result as WishWriteResult.Success).wishId)
        assertEquals(listOf("url-1", "url-2"), docs.urls)
        assertEquals(listOf("content://first", "content://second"), images.uris)
        assertEquals(listOf(TrackedObjectState.UrlResolved, TrackedObjectState.UrlResolved), result.objects.map { it.state })
        assertEquals(WishWriteStage.Succeeded, repo.attempt("user-1", "op-1")?.stage)
        assertEquals(1, docs.transactions)
    }

    @Test fun noAuthOrOtherUidNeverReadsOrUploads() = runBlocking {
        val docs = FakeDocuments().apply { uid = null }
        val images = FakeImages()
        val repo = repository(docs, images)
        assertTrue(repo.submit(request(photos = listOf("content://one"))) is WishWriteResult.AuthenticationFailure)
        docs.uid = "another-user"
        assertTrue(repo.submit(request("op-2")) is WishWriteResult.AuthenticationFailure)
        assertEquals(0, docs.profileReads)
        assertEquals(0, docs.transactions)
        assertTrue(images.paths.isEmpty())
    }

    @Test fun invalidInputAndExactCentMapping() = runBlocking {
        val docs = FakeDocuments()
        val repo = repository(docs)
        assertTrue(repo.submit(request(price = 0)) is WishWriteResult.ValidationFailure)
        assertTrue(repo.submit(request("op-2", photos = List(6) { "content://$it" })) is WishWriteResult.ValidationFailure)
        assertTrue(repo.submit(request("op-3", price = WishWritePolicy.MAX_EXACT_DOUBLE_CENTS + 1)) is WishWriteResult.ValidationFailure)
        assertEquals(0, docs.profileReads)
        assertTrue(repo.submit(request("op-4")) is WishWriteResult.Success)
        assertEquals(799L, docs.wish?.priceMinorUnits)
        val fields = WishWritePolicy.wishFields("id", "user-1", "Name", "", docs.wish!!,
            emptyList(), 123L)
        assertEquals(799.0, fields["price"])
        assertEquals("USD", fields["currencyCode"])
        assertEquals("FRIENDS", fields["visibility"])
        val everyone = docs.wish!!.copy(visibility = FeedScope.Public)
        assertEquals("ALL", WishWritePolicy.wishFields("id", "user-1", "Name", "", everyone,
            emptyList(), 123L)["visibility"])
        assertEquals(123L, WishWritePolicy.pointHistoryFields("history", "Camera", 123L)["createdAt"])
        assertEquals(-30, WishWritePolicy.pointHistoryFields("history", "Camera", 123L)["amount"])
    }

    @Test fun precheckAndTransactionPointFailureRemainSeparate() = runBlocking {
        val precheck = FakeDocuments().apply { profile = profile.copy(points = 29) }
        val images = FakeImages()
        assertEquals(29, (repository(precheck, images).submit(request(photos = listOf("content://one")))
            as WishWriteResult.InsufficientPoints).balance)
        assertEquals(0, precheck.transactions)
        assertTrue(images.paths.isEmpty())
        val changed = FakeDocuments().apply { transactionResult = WishTransactionResult.InsufficientPoints(10) }
        val result = repository(changed, images).submit(request("op-2", photos = listOf("content://one")))
        assertEquals(10, (result as WishWriteResult.InsufficientPoints).balance)
        assertEquals(TrackedObjectState.UrlResolved, result.objects.single().state)
    }

    @Test fun firstAndLaterImageFailureStopBeforeTransactionAndTrackObjects() = runBlocking {
        val firstDocs = FakeDocuments()
        val firstImages = FakeImages().apply { results += WishImageUploadResult.UploadFailed("failed") }
        val first = repository(firstDocs, firstImages).submit(request(photos = listOf("content://one", "content://two")))
        assertEquals(listOf(TrackedObjectState.PossiblyCreated), (first as WishWriteResult.ImageFailure).objects.map { it.state })
        assertEquals(1, firstImages.uris.size)
        assertEquals(0, firstDocs.transactions)
        val laterDocs = FakeDocuments()
        val laterImages = FakeImages().apply { results += WishImageUploadResult.Success("first-url");
            results += WishImageUploadResult.DownloadUrlFailed("url unavailable") }
        val later = repository(laterDocs, laterImages).submit(request("op-2", photos = listOf("content://one", "content://two", "content://three")))
        assertEquals(listOf(TrackedObjectState.UrlResolved, TrackedObjectState.Uploaded),
            (later as WishWriteResult.ImageFailure).objects.map { it.state })
        assertEquals(2, laterImages.uris.size)
        assertEquals(0, laterDocs.transactions)
    }

    @Test fun confirmedFailuresNeverReportSuccessOrRetry() = runBlocking {
        for (failure in listOf(WishTransactionResult.UserMissing,
            WishTransactionResult.ConfirmedFailure("rejected"))) {
            val docs = FakeDocuments().apply { transactionResult = failure }
            val repo = repository(docs)
            assertTrue(repo.submit(request()) is WishWriteResult.TransactionFailure)
            assertTrue(repo.submit(request()) is WishWriteResult.TransactionFailure)
            assertEquals(1, docs.transactions)
        }
    }

    @Test fun unknownOutcomeBlocksAutomaticRetryForThatUid() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.OutcomeUnknown("possible-wish") }
        val repo = repository(docs)
        val first = repo.submit(request(photos = listOf("content://one"))) as WishWriteResult.OutcomeUnknown
        assertEquals("possible-wish", first.possibleWishId)
        assertEquals(TrackedObjectState.UrlResolved, first.objects.single().state)
        assertEquals(first, repo.submit(request("op-2")))
        assertEquals(1, docs.transactions)
        assertEquals(WishWriteStage.Unknown, repo.attempt("user-1", "op-1")?.stage)
    }

    @Test fun sameOperationIsInMemoryDeduplicatedAndCannotBeReusedWithOtherContent() = runBlocking {
        val docs = FakeDocuments()
        val repo = repository(docs)
        assertTrue(repo.submit(request()) is WishWriteResult.Success)
        assertTrue(repo.submit(request()) is WishWriteResult.Success)
        assertTrue(repo.submit(request(price = 800)) is WishWriteResult.ValidationFailure)
        assertEquals(1, docs.transactions)
        docs.uid = null
        assertTrue(repo.submit(request()) is WishWriteResult.CompletedForPreviousUser)
    }

    @Test fun changedUidAfterUploadDoesNotSubmitTransaction() = runBlocking {
        val docs = FakeDocuments()
        val images = FakeImages().apply { onUpload = { docs.uid = "user-2" } }
        val result = repository(docs, images).submit(request(photos = listOf("content://one")))
        assertTrue(result is WishWriteResult.AuthenticationFailure)
        assertEquals(TrackedObjectState.UrlResolved, (result as WishWriteResult.AuthenticationFailure).objects.single().state)
        assertEquals(0, docs.transactions)
    }

    @Test fun cancellationPropagatesAndBlocksAnotherSubmission() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<Unit>()
        val docs = FakeDocuments()
        val images = FakeImages().apply { onSuspendingUpload = { entered.complete(Unit); hold.await() } }
        val repo = repository(docs, images)
        val job = async { repo.submit(request(photos = listOf("content://one"))) }
        entered.await()
        assertEquals(WishWriteResult.AlreadyInProgress, repo.submit(request("op-2")))
        job.cancel()
        try { job.await() } catch (_: CancellationException) { }
        assertEquals(WishWriteStage.Unknown, repo.attempt("user-1", "op-1")?.stage)
        assertEquals(TrackedObjectState.PossiblyCreated, repo.attempt("user-1", "op-1")?.objects?.single()?.state)
        assertTrue(repo.submit(request("op-2")) is WishWriteResult.OutcomeUnknown)
        assertEquals(0, docs.transactions)
    }

    @Test fun transactionCancellationKeepsPossibleWishAndPreventsRetry() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<Unit>()
        val docs = FakeDocuments().apply { onTransaction = { entered.complete(Unit); hold.await() } }
        val repo = repository(docs)
        val job = async { repo.submit(request()) }
        entered.await()
        job.cancel()
        try { job.await() } catch (_: CancellationException) { }
        val interrupted = repo.attempt("user-1", "op-1")
        assertEquals(WishWriteStage.Unknown, interrupted?.stage)
        assertEquals("allocated-wish", interrupted?.possibleWishId)
        assertTrue(repo.submit(request("op-2")) is WishWriteResult.OutcomeUnknown)
        assertEquals(1, docs.transactions)
    }

    @Test fun successfulCreationNeverCleansUploadedImages() = runBlocking {
        val cleanup = RecordingCleanup()
        val result = repository(FakeDocuments(), FakeImages(), cleanup)
            .submit(request(photos = listOf("content://one", "content://two")))
        assertTrue(result is WishWriteResult.Success)
        assertTrue(cleanup.paths.isEmpty())
    }

    @Test fun confirmedPointFailureCleansEveryUploadedImageAndKeepsBalance() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.InsufficientPoints(10) }
        val cleanup = RecordingCleanup()
        val repo = repository(docs, FakeImages(), cleanup)
        val result = repo.submit(request(photos = listOf("content://one", "content://two")))
            as WishWriteResult.InsufficientPoints
        assertEquals(10, result.balance)
        assertEquals(2, cleanup.paths.size)
        assertEquals(cleanup.paths, result.cleanup.clearedPaths)
        assertEquals(WishCleanupStatus.Complete, result.cleanup.status)
        assertTrue(result.cleanup.remainingObjects.isEmpty())
        assertEquals(WishWriteStage.Failed, repo.attempt("user-1", "op-1")?.stage)
        assertEquals(result, repo.submit(request(photos = listOf("content://one", "content://two"))))
        assertEquals(1, docs.transactions)
        assertEquals(2, cleanup.paths.size)
    }

    @Test fun confirmedTransactionDenialCleansButKeepsOriginalReason() = runBlocking {
        val docs = FakeDocuments().apply {
            transactionResult = WishTransactionResult.ConfirmedFailure("permission denied")
        }
        val cleanup = RecordingCleanup()
        val result = repository(docs, FakeImages(), cleanup)
            .submit(request(photos = listOf("content://one"))) as WishWriteResult.TransactionFailure
        assertEquals("permission denied", result.reason)
        assertEquals(WishCleanupStatus.Complete, result.cleanup.status)
        assertEquals(1, cleanup.paths.size)
    }

    @Test fun partialUploadFailureCleansOnlyConfirmedUploadsAndRetainsUncertainObject() = runBlocking {
        val images = FakeImages().apply {
            results += WishImageUploadResult.Success("url-one")
            results += WishImageUploadResult.UploadFailed("upload uncertain")
        }
        val cleanup = RecordingCleanup()
        val docs = FakeDocuments()
        val result = repository(docs, images, cleanup)
            .submit(request(photos = listOf("content://one", "content://two"))) as WishWriteResult.ImageFailure
        assertEquals("upload uncertain", result.reason)
        assertEquals(0, docs.transactions)
        assertEquals(listOf(images.paths[0]), cleanup.paths)
        assertEquals(WishCleanupStatus.PartialFailure, result.cleanup.status)
        assertEquals(listOf(TrackedWishImage(images.paths[1], TrackedObjectState.PossiblyCreated)),
            result.cleanup.remainingObjects)
    }

    @Test fun downloadUrlFailureCleansUploadedImageWithoutUsingUrl() = runBlocking {
        val images = FakeImages().apply { results += WishImageUploadResult.DownloadUrlFailed("no URL") }
        val cleanup = RecordingCleanup()
        val result = repository(FakeDocuments(), images, cleanup)
            .submit(request(photos = listOf("content://one"))) as WishWriteResult.ImageFailure
        assertEquals(listOf(images.paths.single()), cleanup.paths)
        assertEquals(WishCleanupStatus.Complete, result.cleanup.status)
        assertTrue(result.cleanup.toString().contains("no URL").not())
    }

    @Test fun deleteFailureContinuesOtherObjectsAndPreservesOriginalFailure() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.ConfirmedFailure("denied") }
        val cleanup = RecordingCleanup { _, path ->
            if (path.endsWith("000000000001.jpg")) WishImageDeleteResult.ConfirmedFailure
            else WishImageDeleteResult.Deleted
        }
        val images = FakeImages()
        val result = repository(docs, images, cleanup)
            .submit(request(photos = listOf("content://one", "content://two"))) as WishWriteResult.TransactionFailure
        assertEquals("denied", result.reason)
        assertEquals(images.paths, cleanup.paths)
        assertEquals(WishCleanupStatus.PartialFailure, result.cleanup.status)
        assertEquals(listOf(images.paths[0]), result.cleanup.remainingObjects.map { it.objectPath })
        assertEquals(listOf(images.paths[1]), result.cleanup.clearedPaths)
    }

    @Test fun cleanupExceptionIsUnknownWithoutReplacingWriteFailureOrStoppingNextObject() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.InsufficientPoints(1) }
        val images = FakeImages()
        val cleanup = RecordingCleanup { _, path ->
            if (path.endsWith("000000000001.jpg")) throw IllegalStateException("SDK failure")
            WishImageDeleteResult.Deleted
        }
        val result = repository(docs, images, cleanup)
            .submit(request(photos = listOf("content://one", "content://two"))) as WishWriteResult.InsufficientPoints
        assertEquals(1, result.balance)
        assertEquals(images.paths, cleanup.paths)
        assertEquals(WishCleanupStatus.OutcomeUnknown, result.cleanup.status)
        assertEquals(listOf(images.paths[0]), result.cleanup.remainingObjects.map { it.objectPath })
    }

    @Test fun unknownTransactionAndChangedUidNeverCleanImages() = runBlocking {
        val unknownCleanup = RecordingCleanup()
        val unknownDocs = FakeDocuments().apply {
            transactionResult = WishTransactionResult.OutcomeUnknown("possibly-created")
        }
        assertTrue(repository(unknownDocs, FakeImages(), unknownCleanup)
            .submit(request(photos = listOf("content://one"))) is WishWriteResult.OutcomeUnknown)
        assertTrue(unknownCleanup.paths.isEmpty())

        val changedDocs = FakeDocuments()
        val changedImages = FakeImages().apply { onUpload = { changedDocs.uid = "user-2" } }
        val changedCleanup = RecordingCleanup()
        val result = repository(changedDocs, changedImages, changedCleanup)
            .submit(request(photos = listOf("content://one"))) as WishWriteResult.AuthenticationFailure
        assertEquals(WishCleanupStatus.SkippedUnsafe, result.cleanup.status)
        assertEquals(changedImages.paths, result.cleanup.remainingObjects.map { it.objectPath })
        assertTrue(changedCleanup.paths.isEmpty())
    }

    @Test fun cancellationDuringCleanupPreservesWriteFailureAndDoesNotLockNextAttempt() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<Unit>()
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.InsufficientPoints(5) }
        val cleanup = RecordingCleanup { _, _ -> entered.complete(Unit); hold.await(); WishImageDeleteResult.Deleted }
        val repo = repository(docs, FakeImages(), cleanup)
        val first = async { repo.submit(request(photos = listOf("content://one"))) }
        entered.await()
        assertEquals(WishWriteStage.CleaningUp, repo.attempt("user-1", "op-1")?.stage)
        assertEquals(WishWriteResult.AlreadyInProgress, repo.submit(request("op-2")))
        first.cancel()
        try { first.await() } catch (_: CancellationException) { }
        val retained = repo.submit(request(photos = listOf("content://one"))) as WishWriteResult.InsufficientPoints
        assertEquals(5, retained.balance)
        assertEquals(WishCleanupStatus.OutcomeUnknown, retained.cleanup.status)
        assertEquals(1, retained.cleanup.remainingObjects.size)
        assertEquals(1, docs.transactions)
        assertEquals(WishWriteStage.Failed, repo.attempt("user-1", "op-1")?.stage)
        assertTrue(repo.submit(request("op-2")) is WishWriteResult.InsufficientPoints)
    }

    @Test fun objectPolicyRejectsOtherUsersAndNonCanonicalPaths() {
        val canonical = "wish_images/user-1/00000000-0000-0000-0000-000000000001.jpg"
        assertTrue(WishImageObjectPolicy.isOwnedPath("user-1", canonical))
        assertTrue(!WishImageObjectPolicy.isOwnedPath("user-2", canonical))
        assertTrue(!WishImageObjectPolicy.isOwnedPath("user-1", "wish_images/user-1/../other.jpg"))
        assertTrue(!WishImageObjectPolicy.isOwnedPath("user-1", "https://example.com/token"))
    }

    @Test fun repeatedOrForeignObjectPathsAreNeverDeleted() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.ConfirmedFailure("denied") }
        val cleanup = RecordingCleanup()
        val repeated = "wish_images/user-1/00000000-0000-0000-0000-000000000001.jpg"
        val repo = FirebaseWishWriteRepository(docs, FakeImages(), cleanup, clock) { repeated }
        val result = repo.submit(request(photos = listOf("content://one", "content://two")))
            as WishWriteResult.TransactionFailure
        assertEquals(WishCleanupStatus.SkippedUnsafe, result.cleanup.status)
        assertEquals(2, result.cleanup.remainingObjects.size)
        assertTrue(cleanup.paths.isEmpty())

        val foreign = FirebaseWishWriteRepository(docs, FakeImages(), cleanup, clock) {
            "wish_images/user-2/00000000-0000-0000-0000-000000000002.jpg"
        }.submit(request("op-2", photos = listOf("content://one"))) as WishWriteResult.TransactionFailure
        assertEquals(WishCleanupStatus.SkippedUnsafe, foreign.cleanup.status)
        assertTrue(cleanup.paths.isEmpty())
    }

    @Test fun totalCleanupFailureKeepsAllPathsAndAlreadyAbsentCountsAsCleared() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.ConfirmedFailure("denied") }
        val images = FakeImages()
        val failed = repository(docs, images,
            RecordingCleanup { _, _ -> WishImageDeleteResult.ConfirmedFailure })
            .submit(request(photos = listOf("content://one"))) as WishWriteResult.TransactionFailure
        assertEquals(WishCleanupStatus.Failed, failed.cleanup.status)
        assertEquals(images.paths, failed.cleanup.remainingObjects.map { it.objectPath })
        assertTrue(failed.cleanup.clearedPaths.isEmpty())

        val absent = repository(docs, FakeImages(),
            RecordingCleanup { _, _ -> WishImageDeleteResult.AlreadyAbsent })
            .submit(request("op-2", photos = listOf("content://one"))) as WishWriteResult.TransactionFailure
        assertEquals(WishCleanupStatus.Complete, absent.cleanup.status)
        assertEquals(1, absent.cleanup.clearedPaths.size)
    }

    @Test fun preparedFormatPathIsTrackedAndCleanedWithoutChangingOrderOrChargingOnFailure() = runBlocking {
        val docs = FakeDocuments().apply { transactionResult = WishTransactionResult.ConfirmedFailure("rejected") }
        val images = FakeImages().apply { extension = "png" }
        val cleanup = RecordingCleanup()
        val result = repository(docs, images, cleanup).submit(request(photos=listOf("content://one", "content://two"))) as WishWriteResult.TransactionFailure
        assertEquals(listOf("content://one", "content://two"), images.uris)
        assertTrue(images.paths.all { it.endsWith(".png") })
        assertEquals(images.paths, cleanup.paths)
        assertEquals(listOf("url-1", "url-2"), docs.urls)
        assertEquals(1,docs.transactions)
        assertEquals(WishCleanupStatus.Complete,result.cleanup.status)
    }
    @Test fun formatRejectionBeforeUploadDoesNotCreateObjectOrWishTransaction() = runBlocking {
        val docs=FakeDocuments();val images=FakeImages().apply { rejectFormat=true };val cleanup=RecordingCleanup()
        assertTrue(repository(docs,images,cleanup).submit(request(photos=listOf("content://not-image"))) is WishWriteResult.ImageFailure)
        assertTrue(images.paths.isEmpty());assertTrue(cleanup.paths.isEmpty());assertEquals(0,docs.transactions)
    }

    private class FakeDocuments : WishDocumentWriteGateway {
        var uid: String? = "user-1"
        var profile = UserDto(uid = "user-1", nickname = "Tester", points = 100)
        var profileReads = 0
        var transactions = 0
        var urls = emptyList<String>()
        var wish: ValidatedWishWrite? = null
        var transactionResult: WishTransactionResult? = null
        var onTransaction: (suspend () -> Unit)? = null
        override val authenticatedUserId get() = uid
        override fun newWishId() = "allocated-wish"
        override suspend fun loadServerProfile(userId: String): Result<UserDto> {
            profileReads++
            return Result.success(profile)
        }
        override suspend fun createWish(userId: String, author: UserDto, wish: ValidatedWishWrite,
            imageUrls: List<String>, wishId: String): WishTransactionResult {
            transactions++
            onTransaction?.invoke()
            urls = imageUrls
            this.wish = wish
            return transactionResult ?: WishTransactionResult.Success(wishId)
        }
    }

    private class FakeImages : WishImageUploadGateway {
        var extension: String? = null
        var rejectFormat = false
        override fun prepareObjectPath(userId: String, objectPath: String, uriString: String): Result<String> =
            if (rejectFormat) Result.failure(IllegalArgumentException("Please choose an image file."))
            else Result.success(extension?.let { objectPath.substringBeforeLast('.') + "." + it } ?: objectPath)
        val paths = mutableListOf<String>()
        val uris = mutableListOf<String>()
        val results = ArrayDeque<WishImageUploadResult>()
        var onUpload: (() -> Unit)? = null
        var onSuspendingUpload: (suspend () -> Unit)? = null
        override suspend fun upload(userId: String, objectPath: String, uriString: String): WishImageUploadResult {
            paths += objectPath
            uris += uriString
            onUpload?.invoke()
            onSuspendingUpload?.invoke()
            return if (results.isEmpty()) WishImageUploadResult.Success("url-${uris.size}") else results.removeFirst()
        }
    }

    private class RecordingCleanup(
        private val answer: suspend (String, String) -> WishImageDeleteResult =
            { _, _ -> WishImageDeleteResult.Deleted },
    ) : WishImageCleanupGateway {
        val paths = mutableListOf<String>()
        override suspend fun deleteOwnedImage(userId: String, objectPath: String): WishImageDeleteResult {
            paths += objectPath
            return answer(userId, objectPath)
        }
    }
}
