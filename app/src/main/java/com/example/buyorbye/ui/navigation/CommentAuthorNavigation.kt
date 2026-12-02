package com.example.buyorbye.ui.navigation

/** An opaque UID, never a display-name lookup or a trimmed substitute identity. */
internal fun commentAuthorUid(value: String?): String? = value?.takeIf {
    it.isNotBlank() && it == it.trim() && '/' !in it && it != "." && it != ".."
}
