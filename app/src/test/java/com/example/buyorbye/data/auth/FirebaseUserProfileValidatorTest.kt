package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseUserProfileValidatorTest {
    private val uid = "actual-uid"

    @Test
    fun validStoredNumericPointsArePreserved() {
        for ((raw, actual) in listOf(100 to 100, 250L to 250, 0.0 to 0, -15L to -15)) {
            val dto = UserDto(uid = uid, nickname = "qa_user", points = actual)
            assertSame(dto, FirebaseUserProfileValidator.fromDocument(raw, uid) { dto })
            assertEquals(actual, dto.points)
        }
    }

    @Test
    fun missingPointsCannotBecomeDtoDefaultHundred() {
        var decoded = false

        val failure = runCatching {
            FirebaseUserProfileValidator.fromDocument(null, uid) {
                decoded = true
                UserDto(uid = uid, nickname = "qa_user")
            }
        }.exceptionOrNull()

        assertTrue(failure is InvalidUserProfileException)
        assertEquals(FirebaseUserProfileValidator.INVALID_POINTS, failure?.message)
        assertFalse(decoded)
    }

    @Test
    fun wrongOrUnrepresentablePointsTypesFailBeforeDtoConversion() {
        for (raw in listOf("100", Double.NaN, 1.5, Int.MAX_VALUE.toLong() + 1)) {
            var decoded = false
            val failure = runCatching {
                FirebaseUserProfileValidator.fromDocument(raw, uid) {
                    decoded = true
                    UserDto(uid = uid, nickname = "qa_user")
                }
            }.exceptionOrNull()
            assertTrue(failure is InvalidUserProfileException)
            assertFalse(decoded)
        }
    }

    @Test
    fun uidMismatchAndBlankNicknameFailWithoutChangingLegacyNicknameRules() {
        for (profile in listOf(
            UserDto(uid = "other-uid", nickname = "qa_user"),
            UserDto(uid = uid, nickname = " "),
        )) {
            val failure = runCatching {
                FirebaseUserProfileValidator.fromDocument(100L, uid) { profile }
            }.exceptionOrNull()
            assertTrue(failure is InvalidUserProfileException)
        }
        val legacy = UserDto(uid = uid, nickname = "legacy nickname", points = 100)
        assertSame(legacy, FirebaseUserProfileValidator.fromDocument(100L, uid) { legacy })
    }

    @Test
    fun deserializationFailureIsClassifiedAsInvalidProfile() {
        val mappingError = IllegalArgumentException("Cannot map points")
        val failure = runCatching {
            FirebaseUserProfileValidator.fromDocument(100L, uid) { throw mappingError }
        }.exceptionOrNull()

        assertTrue(failure is InvalidUserProfileException)
        assertSame(mappingError, failure?.cause)
    }

    @Test
    fun deserializationCancellationStillPropagates() {
        val cancellation = CancellationException("Cancelled")
        val failure = runCatching {
            FirebaseUserProfileValidator.fromDocument(100L, uid) { throw cancellation }
        }.exceptionOrNull()

        assertSame(cancellation, failure)
    }
}
