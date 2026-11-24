package com.example.buyorbye

/** An explicit launch request can enable authentication QA only in a debuggable APK. */
internal object FirebaseRuntimeMode {
    fun isEnabled(isDebuggable: Boolean, requested: Boolean): Boolean = isDebuggable && requested
}
