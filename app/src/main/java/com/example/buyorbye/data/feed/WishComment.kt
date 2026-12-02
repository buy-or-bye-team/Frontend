package com.example.buyorbye.data.feed

data class WishComment(
    val id: String,
    val wishId: String,
    val authorNickname: String,
    val content: String,
    val isOwnedByCurrentUser: Boolean = false,
    val authorUserId: String? = null,
) {
    init {
        require(id.isNotBlank()) { "Comment id must not be blank" }
        require(wishId.isNotBlank()) { "Wish id must not be blank" }
        require(authorNickname.isNotBlank()) { "Author nickname must not be blank" }
        require(content.isNotBlank()) { "Comment content must not be blank" }
    }
}
