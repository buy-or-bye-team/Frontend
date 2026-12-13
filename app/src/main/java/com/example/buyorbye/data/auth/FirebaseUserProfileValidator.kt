package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.CancellationException

internal class InvalidUserProfileException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/** Validate raw required fields before DTO defaults can mask a missing Firestore value. */
internal object FirebaseUserProfileValidator {
    const val INVALID_POINTS = "User profile points are missing or invalid."
    const val INVALID_PROFILE = "User profile is incomplete."

    fun fromDocument(
        rawPoints: Any?,
        expectedUid: String,
        decode: () -> UserDto?,
    ): UserDto {
        if (!isCompatibleInt(rawPoints)) throw InvalidUserProfileException(INVALID_POINTS)

        val profile = try {
            decode()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw InvalidUserProfileException(INVALID_PROFILE, error)
        }

        if (expectedUid.isBlank() || profile == null || profile.uid != expectedUid || profile.nickname.isBlank()) {
            throw InvalidUserProfileException(INVALID_PROFILE)
        }
        return profile
    }

    private fun isCompatibleInt(value: Any?): Boolean {
        if (value !is Number) return false
        val numeric = value.toDouble()
        return numeric.isFinite() && numeric >= Int.MIN_VALUE && numeric <= Int.MAX_VALUE && numeric % 1.0 == 0.0
    }
}
