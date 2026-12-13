package com.example.buyorbye.data.model

data class UserDto(
    val uid: String = "",
    val email: String = "",
    val nickname: String = "",
    val profileImageUrl: String = "",
    val points: Int = 100, // Legacy missing-field default. New signup sets its reward explicitly.
    val followingIds: List<String> = emptyList(),
    val followerIds: List<String> = emptyList(),
    val fcmToken: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** nicknames/{nicknameKey}: reserves a nickname (case-insensitive) for a single user. */
data class NicknameDto(
    val uid: String = "",
    val nickname: String = "", // Display form as entered by the user
    val createdAt: Long = System.currentTimeMillis()
)
