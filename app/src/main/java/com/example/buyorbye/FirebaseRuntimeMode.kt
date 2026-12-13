package com.example.buyorbye

/** The distribution default takes precedence over optional development launch requests. */
internal object FirebaseRuntimeMode {
    fun isEnabled(
        isDebuggable: Boolean,
        requested: Boolean,
        firebaseByDefault: Boolean = false,
    ): Boolean = firebaseByDefault || (isDebuggable && requested)
}
