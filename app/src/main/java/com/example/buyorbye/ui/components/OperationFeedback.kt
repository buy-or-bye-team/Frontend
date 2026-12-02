package com.example.buyorbye.ui.components

import com.example.buyorbye.ui.comment.FirebaseCommentPhase
import com.example.buyorbye.ui.comment.FirebaseCommentUiState
import com.example.buyorbye.ui.follow.FirebaseFollowPhase
import com.example.buyorbye.ui.follow.FirebaseFollowTargetState
import com.example.buyorbye.ui.like.FirebaseLikePhase
import com.example.buyorbye.ui.like.FirebaseLikeWishState
import com.example.buyorbye.ui.vote.FirebaseVotePhase
import com.example.buyorbye.ui.vote.FirebaseVoteWishState

internal fun FirebaseVoteWishState.visibleFeedback(): String? = when {
    phase != FirebaseVotePhase.Success -> message
    message == "Vote saved. Points balance could not be refreshed." -> "Points balance could not be refreshed."
    else -> null
}

internal fun FirebaseCommentUiState.visibleFeedback(): String? =
    message.takeUnless { phase == FirebaseCommentPhase.Success || phase == FirebaseCommentPhase.Submitting }
internal fun FirebaseFollowTargetState.visibleFeedback(): String? = message.takeIf {
    phase == FirebaseFollowPhase.ConfirmedFailure || phase == FirebaseFollowPhase.OutcomeUnknown }
internal fun FirebaseLikeWishState.visibleFeedback(): String? = message.takeIf {
    phase == FirebaseLikePhase.ConfirmedFailure || phase == FirebaseLikePhase.OutcomeUnknown }
