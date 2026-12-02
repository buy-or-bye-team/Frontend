package com.example.buyorbye.data.social

import com.example.buyorbye.data.feed.read.ReadSnapshot
import kotlinx.coroutines.flow.Flow

/** List exclusion only: deliberately separate from Wish access/Locked policy. */
fun isByReportedAuthor(authorId: String?, viewerId: String?, reportedUserIds: Set<String>): Boolean =
    !authorId.isNullOrBlank() && authorId != viewerId && authorId in reportedUserIds

/** Required server-confirmed state; implementations must not replace read errors with an empty set. */
interface ReportedUsersReadGateway {
    fun observeReportedUserIds(userId: String): Flow<ReadSnapshot<Set<String>>>
}
