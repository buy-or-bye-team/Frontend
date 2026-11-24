package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto

/** Adds a server-backed profile lookup for restoring an existing Firebase Auth session. */
interface FirebaseSessionGateway : FirebaseAuthGateway {
    suspend fun getCurrentUserProfile(): Result<UserDto?>
}
