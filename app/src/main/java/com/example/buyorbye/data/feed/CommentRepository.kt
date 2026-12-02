package com.example.buyorbye.data.feed

interface CommentRepository {
    fun getVisibleComments(wishId: String): List<WishComment>

    fun addComment(
        wishId: String,
        authorNickname: String,
        content: String,
    ): WishComment?

    fun updateOwnedComment(
        wishId: String,
        commentId: String,
        content: String,
    ): WishComment?

    fun deleteOwnedComment(wishId: String, commentId: String): DeletedCommentSnapshot?

    fun restoreDeletedComment(snapshot: DeletedCommentSnapshot): Boolean

    fun attachLocalAuthor(comment: WishComment, userId: String): WishComment =
        comment.copy(authorUserId = userId)
}

data class DeletedCommentSnapshot(
    val comment: WishComment,
    val originalIndex: Int,
)

class MockCommentRepository : CommentRepository {

    private val commentsByWishId = mutableMapOf(
        MockFeedRepository.AIRPODS_ID to mutableListOf(
            WishComment(
                id = "airpods-jisoo",
                wishId = MockFeedRepository.AIRPODS_ID,
                authorNickname = "jisoo",
                authorUserId = "jisoo",
                content = "You will use them daily, so go for it.",
            ),
            WishComment(
                id = "airpods-theo",
                wishId = MockFeedRepository.AIRPODS_ID,
                authorNickname = "theo",
                authorUserId = "theo",
                content = "Do you already have a similar pair?",
            ),
        ),
    )
    private var nextLocalCommentId = 1

    override fun getVisibleComments(wishId: String): List<WishComment> =
        commentsByWishId[wishId].orEmpty().toList()

    override fun addComment(
        wishId: String,
        authorNickname: String,
        content: String,
    ): WishComment? {
        val trimmedContent = content.trim()
        if (wishId.isBlank() || authorNickname.isBlank() || trimmedContent.isBlank()) return null

        val comment = WishComment(
            id = "$wishId-local-${nextLocalCommentId++}",
            wishId = wishId,
            authorNickname = authorNickname,
            content = trimmedContent,
            isOwnedByCurrentUser = true,
            authorUserId = "mock-user-me",
        )
        commentsByWishId.getOrPut(wishId) { mutableListOf() }.add(comment)
        return comment
    }

    override fun attachLocalAuthor(comment: WishComment, userId: String): WishComment {
        val rows = commentsByWishId[comment.wishId] ?: return comment
        val index = rows.indexOfFirst { it.id == comment.id && it.isOwnedByCurrentUser }
        if (index < 0) return comment
        return rows[index].copy(authorUserId = userId).also { rows[index] = it }
    }

    override fun updateOwnedComment(
        wishId: String,
        commentId: String,
        content: String,
    ): WishComment? {
        val trimmedContent = content.trim()
        if (trimmedContent.isBlank()) return null

        val comments = commentsByWishId[wishId] ?: return null
        val index = comments.indexOfFirst { comment ->
            comment.id == commentId && comment.isOwnedByCurrentUser
        }
        if (index < 0) return null

        return comments[index].copy(content = trimmedContent).also { updatedComment ->
            comments[index] = updatedComment
        }
    }

    override fun deleteOwnedComment(
        wishId: String,
        commentId: String,
    ): DeletedCommentSnapshot? {
        val comments = commentsByWishId[wishId] ?: return null
        val index = comments.indexOfFirst { comment ->
            comment.id == commentId && comment.isOwnedByCurrentUser
        }
        if (index < 0) return null

        return DeletedCommentSnapshot(
            comment = comments.removeAt(index),
            originalIndex = index,
        )
    }

    override fun restoreDeletedComment(snapshot: DeletedCommentSnapshot): Boolean {
        val comment = snapshot.comment
        if (!comment.isOwnedByCurrentUser) return false

        val comments = commentsByWishId.getOrPut(comment.wishId) { mutableListOf() }
        if (comments.any { existing -> existing.id == comment.id }) return false

        comments.add(snapshot.originalIndex.coerceIn(0, comments.size), comment)
        return true
    }
}
