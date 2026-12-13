package com.example.buyorbye.ui.profile

data class UserProfileWishUiData(
    val id: String,
    val name: String,
    val summary: String,
    val isVoted: Boolean,
    val feedWishId: String? = null,
)

data class UserProfileReviewUiData(
    val id: String,
    val productName: String,
    val purchaseStatus: String,
    val review: String,
)

data class UserProfileUiData(
    val userId: String,
    val nickname: String,
    val bio: String,
    val avatarLabel: String?,
    val wishesCount: Int,
    val followersCount: Int,
    val followingCount: Int,
    val wishes: List<UserProfileWishUiData>,
    val reviews: List<UserProfileReviewUiData>,
    val profileImageUrl: String? = null,
)
