package com.example.buyorbye.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Mock interactions owned by one signed-in Main session. Wishes remain in the feed repository. */
class WishInteractionState {
    var interestedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var reportedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun toggleInterested(wishId: String) {
        if (wishId in interestedIds) {
            interestedIds = interestedIds - wishId
        } else {
            hiddenIds = hiddenIds - wishId
            interestedIds = interestedIds + wishId
        }
    }

    fun hide(wishId: String) {
        interestedIds = interestedIds - wishId
        hiddenIds = hiddenIds + wishId
    }

    fun restore(wishId: String) {
        hiddenIds = hiddenIds - wishId
    }

    fun clear() {
        interestedIds = emptySet()
        hiddenIds = emptySet()
        reportedIds = emptySet()
    }

    /** Returns false for a duplicate mock report. Nothing is sent to a server. */
    fun report(wishId: String): Boolean {
        if (wishId in reportedIds) return false
        reportedIds = reportedIds + wishId
        return true
    }
}
