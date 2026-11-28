package com.example.buyorbye.data.feed

import java.time.Clock
import java.time.Duration
import java.time.Instant

data class CreateWishRequest(
    val authorNickname: String,
    val scope: FeedScope,
    val category: WishCategory,
    val title: String,
    val priceMinorUnits: Long,
    val currencyCode: String,
    val description: String,
    val photoUriStrings: List<String>,
    val endsAt: Instant?,
    val authorUserId: String? = null,
)

interface FeedRepository {
    val referenceTime: Instant

    fun getWishes(): List<Wish>
    fun setPurchaseStatus(wishId: String, status: PurchaseStatus)

    fun vote(wishId: String, choice: VoteChoice): List<Wish>

    fun incrementCommentCount(wishId: String): List<Wish>

    fun decrementCommentCount(wishId: String): List<Wish>

    fun createWish(request: CreateWishRequest): Wish
}

class MockFeedRepository(
    private val clock: Clock = Clock.systemUTC(),
) : FeedRepository {

    override val referenceTime: Instant get() = clock.instant()

    private var wishes = createMockWishes(referenceTime)
    private var nextCreatedWishId = 1L

    override fun setPurchaseStatus(wishId: String, status: PurchaseStatus) {
        wishes = wishes.map { if (it.id == wishId) it.copy(purchaseStatus = status) else it }
    }

    override fun getWishes(): List<Wish> = wishes

    override fun vote(wishId: String, choice: VoteChoice): List<Wish> {
        wishes = wishes.map { wish ->
            if (wish.id != wishId || wish.localVote == choice) {
                wish
            } else {
                when (wish.localVote) {
                    null -> when (choice) {
                        VoteChoice.Buy -> wish.copy(
                            buyVotes = wish.buyVotes + 1,
                            localVote = choice,
                        )

                        VoteChoice.Bye -> wish.copy(
                            byeVotes = wish.byeVotes + 1,
                            localVote = choice,
                        )
                    }

                    VoteChoice.Buy -> wish.copy(
                        buyVotes = (wish.buyVotes - 1).coerceAtLeast(0),
                        byeVotes = wish.byeVotes + 1,
                        localVote = VoteChoice.Bye,
                    )

                    VoteChoice.Bye -> wish.copy(
                        buyVotes = wish.buyVotes + 1,
                        byeVotes = (wish.byeVotes - 1).coerceAtLeast(0),
                        localVote = VoteChoice.Buy,
                    )
                }
            }
        }
        return wishes
    }

    override fun incrementCommentCount(wishId: String): List<Wish> {
        wishes = wishes.map { wish ->
            if (wish.id == wishId) {
                wish.copy(commentCount = wish.commentCount + 1)
            } else {
                wish
            }
        }
        return wishes
    }

    override fun decrementCommentCount(wishId: String): List<Wish> {
        wishes = wishes.map { wish ->
            if (wish.id == wishId) {
                wish.copy(commentCount = (wish.commentCount - 1).coerceAtLeast(0))
            } else {
                wish
            }
        }
        return wishes
    }

    override fun createWish(request: CreateWishRequest): Wish {
        val id = nextAvailableCreatedWishId()
        val wish = Wish(
            id = id,
            authorNickname = request.authorNickname,
            authorUserId = request.authorUserId,
            scope = request.scope,
            category = request.category,
            title = request.title,
            priceMinorUnits = request.priceMinorUnits,
            currencyCode = request.currencyCode,
            commentCount = 0,
            buyVotes = 0,
            byeVotes = 0,
            createdAt = clock.instant(),
            endsAt = request.endsAt,
            cardVariant = WishCardVariant.AccentContrast,
            description = request.description,
            photoUriStrings = request.photoUriStrings,
        )
        wishes = wishes + wish
        return wish
    }

    private fun nextAvailableCreatedWishId(): String {
        while (true) {
            val candidate = "new-wish-${nextCreatedWishId++}"
            if (wishes.none { it.id == candidate }) return candidate
        }
    }

    companion object {
        const val AIRPODS_ID = "airpods-pro-2"
        const val MECHANICAL_KEYBOARD_ID = "mechanical-keyboard"
        const val ROBOT_VACUUM_ID = "budget-robot-vacuum"
        const val WIRELESS_HEADPHONES_ID = "wireless-headphones"

        /**
         * The counts and timestamps below are synthetic Mock values. They preserve the
         * Figma percentages and make every sort option deterministic; they are not backend data.
         */
        internal fun createMockWishes(referenceTime: Instant): List<Wish> = listOf(
            Wish(
                id = AIRPODS_ID,
                authorNickname = "mina",
                authorUserId = "mina",
                scope = FeedScope.Public,
                category = WishCategory.Electronics,
                title = "AirPods Pro (2nd gen)",
                priceMinorUnits = 24_900,
                currencyCode = "USD",
                commentCount = 12,
                buyVotes = 62,
                byeVotes = 38,
                createdAt = referenceTime.minus(Duration.ofHours(4)),
                endsAt = referenceTime.plus(Duration.ofMinutes(150)),
                cardVariant = WishCardVariant.AccentContrast,
            ),
            Wish(
                id = MECHANICAL_KEYBOARD_ID,
                authorNickname = "alex",
                authorUserId = "mock-user-alex",
                scope = FeedScope.Public,
                category = WishCategory.Electronics,
                title = "Mechanical keyboard",
                priceMinorUnits = 8_900,
                currencyCode = "USD",
                commentCount = 6,
                buyVotes = 45,
                byeVotes = 15,
                createdAt = referenceTime.minus(Duration.ofHours(2)),
                endsAt = referenceTime.plus(Duration.ofDays(1)),
                cardVariant = WishCardVariant.AccentContrast,
            ),
            Wish(
                id = WIRELESS_HEADPHONES_ID,
                authorNickname = "sara",
                authorUserId = "mock-user-sara",
                scope = FeedScope.Friends,
                category = WishCategory.Electronics,
                title = "Wireless headphones",
                priceMinorUnits = 12_900,
                currencyCode = "USD",
                commentCount = 9,
                buyVotes = 30,
                byeVotes = 20,
                createdAt = referenceTime.minus(Duration.ofHours(3)),
                endsAt = referenceTime.plus(Duration.ofHours(12)),
                cardVariant = WishCardVariant.SoftDualTone,
            ),
            Wish(
                id = ROBOT_VACUUM_ID,
                authorNickname = "joon",
                authorUserId = "joon",
                scope = FeedScope.Friends,
                category = WishCategory.Home,
                title = "Budget robot vacuum",
                priceMinorUnits = 19_900,
                currencyCode = "USD",
                commentCount = 8,
                buyVotes = 70,
                byeVotes = 130,
                createdAt = referenceTime.minus(Duration.ofHours(1)),
                endsAt = referenceTime.plus(Duration.ofDays(3)),
                cardVariant = WishCardVariant.SoftDualTone,
            ),
        )
    }
}

fun filterAndSortWishes(
    wishes: List<Wish>,
    scope: FeedScope,
    category: FeedCategoryFilter,
    sort: FeedSortOption,
): List<Wish> = sortWishes(
    wishes = wishes.filter { wish ->
        wish.scope == scope && category.matches(wish.category)
    },
    sort = sort,
)

fun sortWishes(
    wishes: List<Wish>,
    sort: FeedSortOption,
): List<Wish> {
    val comparator = when (sort) {
        FeedSortOption.EndingSoon -> compareBy<Wish> { it.endsAt == null }
            .thenBy { it.endsAt }
        FeedSortOption.Newest -> compareByDescending<Wish> { it.createdAt }
        FeedSortOption.MostVotes -> compareByDescending<Wish> { it.totalVotes }
        FeedSortOption.FewestVotes -> compareBy<Wish> { it.totalVotes }
        FeedSortOption.PriceHighToLow -> compareByDescending<Wish> { it.priceMinorUnits }
        FeedSortOption.PriceLowToHigh -> compareBy<Wish> { it.priceMinorUnits }
    }.thenBy { it.id }

    return wishes.sortedWith(comparator)
}
