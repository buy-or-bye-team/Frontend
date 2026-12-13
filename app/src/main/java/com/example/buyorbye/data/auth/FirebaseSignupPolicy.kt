package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.PointHistoryDto
import com.example.buyorbye.data.model.UserDto

internal const val FIREBASE_SIGNUP_REWARD_POINTS = 200

internal data class NewFirebaseAccount(val user: UserDto, val welcomeHistory: PointHistoryDto)

/** New accounts only. Login, restore and legacy document defaults never pass through here. */
internal fun newFirebaseAccount(uid: String, email: String, nickname: String, profileUrl: String,
    historyId: String, createdAt: Long): NewFirebaseAccount {
    require(uid.isNotBlank() && historyId.isNotBlank())
    return NewFirebaseAccount(
        UserDto(uid = uid, email = email, nickname = nickname.trim(), profileImageUrl = profileUrl,
            points = FIREBASE_SIGNUP_REWARD_POINTS, createdAt = createdAt),
        PointHistoryDto(historyId, FIREBASE_SIGNUP_REWARD_POINTS, "Sign-up welcome bonus", createdAt),
    )
}
