package com.example.buyorbye.ui.navigation

/** One resource per logical Detail, retained only while a back-stack entry still owns it. */
internal class AuthorNavigationSessions<T : Any>(private val create: () -> T, private val dispose: (T) -> Unit) {
    private val entries = mutableMapOf<String, String>()
    private val resources = mutableMapOf<String, T>()
    fun retain(key: String, entryId: String): T {
        if (entries[entryId] != key) release(entryId)
        entries[entryId] = key
        return resources.getOrPut(key, create)
    }
    fun release(entryId: String) {
        val key = entries.remove(entryId) ?: return
        if (key !in entries.values) resources.remove(key)?.let(dispose)
    }
    fun clear() {
        entries.clear()
        val previous = resources.values.toList()
        resources.clear()
        previous.forEach(dispose)
    }
}
