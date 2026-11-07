package com.example.buyorbye.data.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentRepositoryTest {

    @Test
    fun airPodsHasTwoDeterministicExamplesAndOtherWishesStartEmpty() {
        val repository = MockCommentRepository()

        assertEquals(
            listOf("airpods-jisoo", "airpods-theo"),
            repository.getVisibleComments(MockFeedRepository.AIRPODS_ID).map { it.id },
        )
        assertEquals(
            listOf("jisoo", "theo"),
            repository.getVisibleComments(MockFeedRepository.AIRPODS_ID)
                .map { it.authorNickname },
        )
        assertTrue(
            repository.getVisibleComments(MockFeedRepository.MECHANICAL_KEYBOARD_ID).isEmpty(),
        )
        assertTrue(
            repository.getVisibleComments(MockFeedRepository.WIRELESS_HEADPHONES_ID).isEmpty(),
        )
        assertTrue(
            repository.getVisibleComments(MockFeedRepository.ROBOT_VACUUM_ID).isEmpty(),
        )
    }

    @Test
    fun blankCommentsAreRejectedAndValidCommentsAreTrimmedUniqueAndWishSpecific() {
        val repository = MockCommentRepository()

        assertNull(repository.addComment(MockFeedRepository.AIRPODS_ID, "me", "   "))
        assertEquals(2, repository.getVisibleComments(MockFeedRepository.AIRPODS_ID).size)

        val first = repository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "  Great choice.  ",
        )!!
        val second = repository.addComment(
            MockFeedRepository.MECHANICAL_KEYBOARD_ID,
            "me",
            "Nice switches.",
        )!!

        assertEquals("Great choice.", first.content)
        assertTrue(first.isOwnedByCurrentUser)
        assertEquals(MockFeedRepository.AIRPODS_ID, first.wishId)
        assertEquals(MockFeedRepository.MECHANICAL_KEYBOARD_ID, second.wishId)
        assertNotEquals(first.id, second.id)
        assertEquals(3, repository.getVisibleComments(MockFeedRepository.AIRPODS_ID).size)
        assertEquals(
            listOf(second),
            repository.getVisibleComments(MockFeedRepository.MECHANICAL_KEYBOARD_ID),
        )
    }

    @Test
    fun recreatingRepositoryResetsLocalCommentsAndIdSequence() {
        val firstRepository = MockCommentRepository()
        val firstComment = firstRepository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "First process comment",
        )!!

        val recreatedRepository = MockCommentRepository()
        val recreatedComment = recreatedRepository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "New process comment",
        )!!

        assertEquals(firstComment.id, recreatedComment.id)
        assertEquals(3, recreatedRepository.getVisibleComments(MockFeedRepository.AIRPODS_ID).size)
    }

    @Test
    fun onlySessionOwnedCommentsCanBeEditedAndBlankOrMissingEditsAreRejected() {
        val repository = MockCommentRepository()
        val owned = repository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "Original",
        )!!

        val updated = repository.updateOwnedComment(
            MockFeedRepository.AIRPODS_ID,
            owned.id,
            "  Updated text  ",
        )!!

        assertEquals(owned.id, updated.id)
        assertEquals(owned.wishId, updated.wishId)
        assertEquals("Updated text", updated.content)
        assertNull(
            repository.updateOwnedComment(
                MockFeedRepository.AIRPODS_ID,
                owned.id,
                "   ",
            ),
        )
        assertNull(
            repository.updateOwnedComment(
                MockFeedRepository.AIRPODS_ID,
                "airpods-jisoo",
                "Not allowed",
            ),
        )
        assertNull(
            repository.updateOwnedComment(
                MockFeedRepository.AIRPODS_ID,
                "missing",
                "Not found",
            ),
        )
        assertEquals("Updated text", repository.getVisibleComments(owned.wishId).last().content)
    }

    @Test
    fun deleteAndRestorePreserveIdentityOwnershipOrderAndAreIdempotent() {
        val repository = MockCommentRepository()
        val owned = repository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "Delete me",
        )!!
        val otherWish = repository.addComment(
            MockFeedRepository.MECHANICAL_KEYBOARD_ID,
            "me",
            "Keep me",
        )!!

        val deleted = repository.deleteOwnedComment(owned.wishId, owned.id)!!
        assertEquals(owned, deleted.comment)
        assertEquals(2, deleted.originalIndex)
        assertNull(repository.deleteOwnedComment(owned.wishId, owned.id))
        assertNull(
            repository.deleteOwnedComment(
                MockFeedRepository.AIRPODS_ID,
                "airpods-jisoo",
            ),
        )
        assertNull(repository.deleteOwnedComment(owned.wishId, "missing"))
        assertEquals(2, repository.getVisibleComments(MockFeedRepository.AIRPODS_ID).size)
        assertEquals(
            listOf(otherWish),
            repository.getVisibleComments(MockFeedRepository.MECHANICAL_KEYBOARD_ID),
        )

        repository.addComment(owned.wishId, "me", "Added after deletion")
        assertTrue(repository.restoreDeletedComment(deleted))
        assertFalse(repository.restoreDeletedComment(deleted))
        val restored = repository.getVisibleComments(owned.wishId)
        assertEquals(owned, restored[2])
        assertTrue(restored[2].isOwnedByCurrentUser)
        assertEquals("Added after deletion", restored[3].content)
    }

    @Test
    fun sequentialDeletesCanRestoreInDeterministicOriginalOrder() {
        val repository = MockCommentRepository()
        val first = repository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "First local",
        )!!
        val second = repository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "Second local",
        )!!

        val firstDeletion = repository.deleteOwnedComment(first.wishId, first.id)!!
        val secondDeletion = repository.deleteOwnedComment(second.wishId, second.id)!!
        assertEquals(2, repository.getVisibleComments(first.wishId).size)

        assertTrue(repository.restoreDeletedComment(secondDeletion))
        assertTrue(repository.restoreDeletedComment(firstDeletion))
        assertEquals(
            listOf("airpods-jisoo", "airpods-theo", first.id, second.id),
            repository.getVisibleComments(first.wishId).map { it.id },
        )
    }
}
