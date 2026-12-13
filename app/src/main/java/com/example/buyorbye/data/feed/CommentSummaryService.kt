package com.example.buyorbye.data.feed

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

const val EMPTY_COMMENT_SUMMARY = "No comments to summarize yet."

interface CommentSummaryService {
    fun isCurrentUser(uid: String): Boolean
    suspend fun summarize(uid: String, wishId: String, forceRefresh: Boolean = false): String
}

enum class SummaryFailure(val userMessage: String) {
    Authentication("Please sign in to continue."),
    Permission("This wish is only visible to followers."),
    Missing("Wish not found."),
    Invalid("Invalid Wish ID."),
    Unavailable("Could not summarize the comments. Please try again."),
    Timeout("The summary request timed out."),
    Configuration("The summary service is unavailable."),
    Malformed("The summary service returned an invalid response."),
}

class CommentSummaryException(val reason: SummaryFailure) : Exception(reason.userMessage)

internal fun summaryFailure(code: String, message: String?): SummaryFailure =
    when (code) {
        "UNAUTHENTICATED" -> SummaryFailure.Authentication
        "PERMISSION_DENIED" -> SummaryFailure.Permission
        "NOT_FOUND" ->
            if (message == "Wish not found.") SummaryFailure.Missing else SummaryFailure.Configuration
        "INVALID_ARGUMENT" -> SummaryFailure.Invalid
        "UNAVAILABLE" -> SummaryFailure.Unavailable
        "DEADLINE_EXCEEDED" -> SummaryFailure.Timeout
        else -> SummaryFailure.Configuration
    }

internal class CloudFunctionsCommentSummaryService(
    private val activeSession: (String) -> Boolean,
    private val currentUid: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid },
    private val call: suspend (String, Map<String, Any>) -> Any? = { name, payload ->
        FirebaseFunctions.getInstance().getHttpsCallable(name).call(payload).await().data
    },
) : CommentSummaryService {
    override fun isCurrentUser(uid: String): Boolean =
        uid.isNotBlank() && uid == currentUid() && activeSession(uid)

    override suspend fun summarize(uid: String, wishId: String, forceRefresh: Boolean): String {
        if (!isCurrentUser(uid)) throw CommentSummaryException(SummaryFailure.Authentication)
        if (wishId.isBlank() || wishId != wishId.trim() || '/' in wishId ||
            wishId == "." || wishId == ".." || wishId.toByteArray().size > 1500 ||
            (wishId.startsWith("__") && wishId.endsWith("__"))) {
            throw CommentSummaryException(SummaryFailure.Invalid)
        }
        val data = try {
            call("summarizeWishComments", mapOf("wishId" to wishId, "forceRefresh" to forceRefresh))
        } catch (e: FirebaseFunctionsException) {
            throw CommentSummaryException(summaryFailure(e.code.name, e.message))
        }
        if (!isCurrentUser(uid)) throw CommentSummaryException(SummaryFailure.Authentication)
        return ((data as? Map<*, *>)?.get("summary") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw CommentSummaryException(SummaryFailure.Malformed)
    }
}
