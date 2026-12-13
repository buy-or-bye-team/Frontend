package com.example.buyorbye.ui.detail

import androidx.compose.ui.graphics.Color
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.components.voteButtonPresentation
import org.junit.Assert.*
import org.junit.Test

class DetailVotePresentationTest {
    @Test fun eitherVoteLeavesOnlyTheOtherDetailActionPalePink() {
        for (selected in VoteChoice.entries) {
            for (choice in VoteChoice.entries) {
                val original = voteButtonPresentation(choice, selected)
                val detail = detailVotePresentation(choice, selected)
                assertEquals(original.label, detail.label)
                assertEquals(original.contentColor, detail.contentColor)
                assertEquals(original.selected, detail.selected)
                assertEquals(if (choice == selected) original.containerColor else Color(0xFFFFE5F3), detail.containerColor)
            }
        }
    }
    @Test fun noSelectionAndHomePresentationKeepTheirExistingColors() {
        for (choice in VoteChoice.entries) assertEquals(voteButtonPresentation(choice, null), detailVotePresentation(choice, null))
        assertEquals(Color(0xFFF3F4F6), voteButtonPresentation(VoteChoice.Bye, VoteChoice.Buy).containerColor)
    }
}
