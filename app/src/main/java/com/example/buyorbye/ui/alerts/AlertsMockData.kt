package com.example.buyorbye.ui.alerts

enum class AlertKind { Result, Vote, Ending, Alert }

data class AlertResultDetail(
    val bought: Boolean,
    val rating: Number?,
    val review: String,
    val voteMatch: String,
    val isVoteMatch: Boolean,
) {
    val displayRating: Number? get() = rating?.takeIf { it.toDouble() > 0.0 }
}

data class AlertItem(
    val id: String,
    val kind: AlertKind,
    val message: String,
    val actorNickname: String? = null,
    val timeLabel: String,
    val initiallyUnread: Boolean = false,
    val resultDetail: AlertResultDetail? = null,
)

object AlertsMockData {
    val alerts = listOf(
        AlertItem(
            id = "result-mina",
            kind = AlertKind.Result,
            message = "@mina posted the result for AirPods Pro (2nd gen)",
            actorNickname = "@mina",
            timeLabel = "Just now",
            initiallyUnread = true,
            resultDetail = AlertResultDetail(
                bought = true,
                rating = 4,
                review = "Worth every penny. The noise cancelling is great.",
                voteMatch = "You voted Buy · matched the result",
                isVoteMatch = true,
            ),
        ),
        AlertItem(
            id = "result-joon",
            kind = AlertKind.Result,
            message = "@joon posted the result for Budget robot vacuum",
            actorNickname = "@joon",
            timeLabel = "Yesterday",
            resultDetail = AlertResultDetail(
                bought = false,
                rating = null,
                review = "Decided my old one still works fine.",
                voteMatch = "You voted Bye · matched the result",
                isVoteMatch = true,
            ),
        ),
        AlertItem(
            id = "result-theo",
            kind = AlertKind.Result,
            message = "@theo posted the result for Wireless headphones",
            actorNickname = "@theo",
            timeLabel = "3 days ago",
            resultDetail = AlertResultDetail(
                bought = true,
                rating = 5,
                review = "The sound quality was better than expected.",
                voteMatch = "You voted Bye · unmatched the result",
                isVoteMatch = false,
            ),
        ),
        AlertItem(
            id = "vote-jisoo",
            kind = AlertKind.Vote,
            message = "@jisoo voted Buy on your wish",
            actorNickname = "@jisoo",
            timeLabel = "2 days ago",
        ),
        AlertItem(
            id = "ending-wish",
            kind = AlertKind.Ending,
            message = "Your wish ends in 1 hour",
            timeLabel = "2 days ago",
        ),
    )
}
