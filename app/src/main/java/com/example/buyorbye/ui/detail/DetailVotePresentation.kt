package com.example.buyorbye.ui.detail

import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.components.voteButtonPresentation
import com.example.buyorbye.ui.theme.BalanceCardBackground

internal fun detailVotePresentation(choice: VoteChoice, current: VoteChoice?) =
    voteButtonPresentation(choice, current).let { base ->
        if (current != null && !base.selected) base.copy(containerColor = BalanceCardBackground) else base
    }
