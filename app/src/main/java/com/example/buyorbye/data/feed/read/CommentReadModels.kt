package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.WishComment
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

data class CommentReadDocument(
    val documentId: String,
    val fields: Map<String, Any?>,
    val hasPendingWrites: Boolean = false,
)
data class CommentReadItem(
    val comment: WishComment,
    val authorUserId: String?,
    val authorProfileUrl: String?,
    val createdAtMillis: Long,
    val voteChoice: VoteChoice?,
)

sealed interface CommentReadState {
    data object Loading : CommentReadState
    data class Content(
        val items: List<CommentReadItem>,
        val rejectedDocumentCount: Int,
        val hasPendingWrites: Boolean = false,
    ) : CommentReadState
    data class Error(val source: WishReadSource) : CommentReadState
}

interface CommentReadGateway {
    val authenticatedUserId: String?
    fun observeComments(wishId: String): Flow<ReadSnapshot<List<CommentReadDocument>>>
}

/** Backend CommentDto fields, without its generated-current-time fallback. */
object CommentReadMapper {
    fun map(document: CommentReadDocument, parentWishId: String, viewerUid: String): CommentReadItem? {
      return try {
        val f = document.fields
        val storedId = f["commentId"]
        if (storedId != null && storedId !is String) return null
        val id = (storedId as? String)?.takeIf { it.isNotBlank() } ?: document.documentId
        if (id.isBlank() || id != document.documentId) return null
        val storedWishId = f["wishId"]
        if (storedWishId != null && storedWishId !is String) return null
        val wishId = (storedWishId as? String)?.takeIf { it.isNotBlank() } ?: parentWishId
        if (wishId != parentWishId || wishId.isBlank()) return null
        val content = (f["content"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val created = (f["createdAt"] as? Number)?.let { BigDecimal(it.toString()).longValueExact() }
            ?.takeIf { it >= 0 } ?: return null
        val authorId = f["authorId"]
        if (authorId != null && authorId !is String) return null
        val nickname = f["authorNickname"]
        if (nickname != null && nickname !is String) return null
        val profileUrl = f["authorProfileUrl"]
        if (profileUrl != null && profileUrl !is String) return null
        val rawVote = f["voteChoice"]
        if (rawVote != null && rawVote !is String) return null
        val vote = when ((rawVote as? String)?.trim()?.uppercase()) {
            null, "" -> null
            "BUY" -> VoteChoice.Buy
            "BYE" -> VoteChoice.Bye
            else -> return null
        }
        val authorUid = (authorId as? String)?.takeIf { it.isNotBlank() }
        CommentReadItem(
            comment = WishComment(id, wishId, (nickname as? String)?.ifBlank { "Anonymous" } ?: "Anonymous",
                content, isOwnedByCurrentUser = authorUid != null && authorUid == viewerUid),
            authorUserId = authorUid,
            authorProfileUrl = (profileUrl as? String)?.takeIf { it.isNotBlank() },
            createdAtMillis = created,
            voteChoice = vote,
        )
      } catch (_: IllegalArgumentException) { null }
        catch (_: ArithmeticException) { null }
    }
}
