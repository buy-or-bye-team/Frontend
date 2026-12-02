package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.flow.Flow

/** The Backend authentication operations used by the Frontend adapters. */
interface FirebaseAuthGateway {
    suspend fun signInWithEmail(email: String, password: String): Result<UserDto>

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        nickname: String,
        profileImageUri: android.net.Uri? = null,
    ): Result<UserDto>

    suspend fun checkNickname(nickname: String): Result<Boolean>

    fun getCurrentUserId(): String?

    fun signOut()

    fun observeCurrentUser(): Flow<UserDto?>
}
