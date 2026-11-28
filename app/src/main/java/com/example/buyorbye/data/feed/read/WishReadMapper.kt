package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.WishCategory
import java.math.BigDecimal
import java.time.Instant
import kotlin.math.roundToLong

/** Invalid documents are rejected by the repository and counted, never logged with payloads. */
object WishReadMapper {
    fun map(document: WishReadDocument, currentUserId: String, localVote: VoteChoice?): WishReadItem? {
        return try {
        val f = document.fields
        val storedId = f["wishId"]
        if (storedId != null && storedId !is String) return null
        val id = (storedId as? String)?.takeIf { it.isNotBlank() } ?: document.documentId
        if (id.isBlank() || id != document.documentId) return null
        val authorId = (f["authorId"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val title = (f["title"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val scope = WishVisibilityNormalizer.normalize(f["visibility"] as? String) ?: return null
        val priceNumber = f["price"] as? Number ?: return null
        val priceDouble = priceNumber.toDouble()
        if (!priceDouble.isFinite() || priceDouble < 0.0) return null
        val priceDecimal = BigDecimal(priceNumber.toString())
        if (priceDecimal > BigDecimal.valueOf(Long.MAX_VALUE)) return null
        val createdAt = nonnegativeLong(f["createdAt"]) ?: return null
        val deadline = if (f.containsKey("deadlineMillis")) nonnegativeLong(f["deadlineMillis"]) ?: return null else 0L
        val buyCount = count(f, "buyCount") ?: return null
        val byeCount = count(f, "byeCount") ?: return null
        val commentCount = count(f, "commentCount") ?: return null
        val urgent = optional<Boolean>(f, "isUrgent") ?: if (f.containsKey("isUrgent")) return null else false
        val images = imageUrls(f) ?: return null
        val likedIds = stringList(f, "likedUserIds") ?: if (f.containsKey("likedUserIds")) return null else null
        val status = when (f["status"]) {
            null -> if (f.containsKey("status")) return null else WishReadStatus.Voting
            "VOTING" -> WishReadStatus.Voting
            "BOUGHT" -> WishReadStatus.Bought
            "NOT_BOUGHT" -> WishReadStatus.NotBought
            else -> return null
        }
        val rating = (f["satisfactionRating"] as? Number)?.toFloat()?.takeIf { it.isFinite() }
        if (f.containsKey("satisfactionRating") && rating == null) return null
        val aiUpdated = if (f.containsKey("aiSummaryUpdatedAt")) nonnegativeLong(f["aiSummaryUpdatedAt"]) ?: return null else null
        val wish = Wish(
            id = id,
            authorNickname = optional<String>(f, "authorNickname")?.ifBlank { "Anonymous" } ?: "Anonymous",
            scope = scope,
            category = category(optional(f, "category")),
            title = title,
            priceMinorUnits = priceDouble.roundToLong(),
            currencyCode = optional<String>(f, "currencyCode")?.ifBlank { "USD" } ?: "USD",
            commentCount = commentCount,
            buyVotes = buyCount,
            byeVotes = byeCount,
            createdAt = Instant.ofEpochMilli(createdAt),
            endsAt = deadline.takeIf { it > 0 }?.let(Instant::ofEpochMilli),
            cardVariant = if (urgent) WishCardVariant.AccentContrast else WishCardVariant.SoftDualTone,
            description = optional<String>(f, "description") ?: "",
            photoUriStrings = images,
            localVote = localVote,
            authorUserId = authorId,
            purchaseStatus = status,
            isLikedByCurrentUser = likedIds?.contains(currentUserId) == true,
        )
        WishReadItem(wish, WishReadMetadata(
            authorProfileUrl = optional<String>(f, "authorProfileUrl")?.takeIf { it.isNotBlank() },
            likeCount = likedIds?.size,
            isLiked = likedIds?.contains(currentUserId),
            status = status,
            satisfactionRating = rating,
            purchaseReview = optional<String>(f, "purchaseReview")?.takeIf { it.isNotBlank() },
            aiCommentSummary = optional<String>(f, "aiCommentSummary")?.takeIf { it.isNotBlank() },
            aiSummaryUpdatedAtMillis = aiUpdated?.takeIf { it > 0 },
        ))
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Null means invalid, not an absent vote. */
    fun vote(document: VoteReadDocument, currentUserId: String): VoteChoice? {
        if (document.documentId.isBlank()) return null
        val userId = document.fields["userId"]
        if (userId != null && (userId !is String || (userId.isNotBlank() && userId != currentUserId))) return null
        return when ((document.fields["choice"] as? String)?.trim()?.uppercase()) {
            "BUY" -> VoteChoice.Buy
            "BYE" -> VoteChoice.Bye
            else -> null
        }
    }

    private inline fun <reified T> optional(fields: Map<String, Any?>, key: String): T? {
        val value = fields[key] ?: return null
        require(value is T)
        return value
    }

    private fun nonnegativeLong(value: Any?): Long? = try {
        (value as? Number)?.let { BigDecimal(it.toString()).longValueExact() }?.takeIf { it >= 0 }
    } catch (_: ArithmeticException) { null } catch (_: NumberFormatException) { null }

    private fun count(fields: Map<String, Any?>, key: String): Int? =
        if (!fields.containsKey(key)) 0 else nonnegativeLong(fields[key])?.takeIf { it <= Int.MAX_VALUE }?.toInt()

    private fun stringList(fields: Map<String, Any?>, key: String): List<String>? {
        val values = fields[key] as? List<*> ?: return null
        if (values.any { it !is String }) return null
        return values.filterIsInstance<String>()
    }

    private fun imageUrls(fields: Map<String, Any?>): List<String>? {
        val urls = if (fields.containsKey("imageUrls")) stringList(fields, "imageUrls") ?: return null else emptyList()
        val usable = urls.filter { it.isNotBlank() }.take(5)
        if (usable.isNotEmpty()) return usable
        val legacy = optional<String>(fields, "imageUrl")
        return legacy?.takeIf { it.isNotBlank() }?.let(::listOf) ?: emptyList()
    }

    private fun category(raw: String?): WishCategory = when (raw?.trim()?.lowercase()) {
        "electronics", "전자" -> WishCategory.Electronics
        "beauty", "뷰티", "화장품" -> WishCategory.Beauty
        "fashion", "패션", "옷" -> WishCategory.Fashion
        "home", "홈", "인테리어" -> WishCategory.Home
        "food", "음식", "식품" -> WishCategory.Food
        "hobby", "취미" -> WishCategory.Hobby
        else -> WishCategory.Other
    }
}
