package com.example.buyorbye.ui.profile

object UserProfileMockData {
    fun forUserId(userId: String): UserProfileUiData? = when (userId) {
        mina.userId -> mina
        else -> null
    }

    // Base Mock counts and rows are independent of Feed; the viewer's Follow delta is applied at display time.
    val mina = UserProfileUiData(
        userId = "mina",
        nickname = "@mina",
        bio = "Gadget lover. I always ask before I buy.",
        avatarLabel = null,
        wishesCount = 18,
        followersCount = 124,
        followingCount = 87,
        wishes = listOf(
            UserProfileWishUiData(
                id = "profile-airpods",
                feedWishId = com.example.buyorbye.data.feed.MockFeedRepository.AIRPODS_ID,
                name = "AirPods Pro (2nd gen)",
                summary = "Buy 62% · 2 comments",
                isVoted = false,
            ),
            UserProfileWishUiData(
                id = "profile-vacuum",
                feedWishId = com.example.buyorbye.data.feed.MockFeedRepository.ROBOT_VACUUM_ID,
                name = "Budget robot vacuum",
                summary = "Bye 65% · 0 comments",
                isVoted = true,
            ),
        ),
        reviews = listOf(
            UserProfileReviewUiData(
                id = "profile-review-airpods",
                productName = "AirPods Pro (2nd gen)",
                purchaseStatus = "Bought",
                review = "Great sound and noise cancelling.",
            ),
            UserProfileReviewUiData(
                id = "profile-review-vacuum",
                productName = "Budget robot vacuum",
                purchaseStatus = "Did not buy",
                review = "I decided to wait for a quieter model.",
            ),
        ),
    )
}
