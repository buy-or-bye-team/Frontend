package com.example.buyorbye.data.feed

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRepositoryTest {

    private val referenceTime = Instant.parse("2026-11-07T00:00:00Z")
    private val fixedClock = Clock.fixed(referenceTime, ZoneOffset.UTC)

    @Test
    fun mockFixturesPreserveApprovedPercentagesAndSyntheticOrderingValues() {
        val wishes = MockFeedRepository(fixedClock).getWishes()
        val airPods = wishes.first { it.id == MockFeedRepository.AIRPODS_ID }
        val keyboard = wishes.first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }
        val vacuum = wishes.first { it.id == MockFeedRepository.ROBOT_VACUUM_ID }
        val headphones = wishes.first { it.id == MockFeedRepository.WIRELESS_HEADPHONES_ID }

        assertEquals(4, wishes.size)
        assertEquals(2, wishes.count { it.scope == FeedScope.Public })
        assertEquals(2, wishes.count { it.scope == FeedScope.Friends })
        assertEquals(VotePercentages(62, 38), airPods.votePercentages())
        assertEquals(VotePercentages(75, 25), keyboard.votePercentages())
        assertEquals(VotePercentages(35, 65), vacuum.votePercentages())
        assertEquals(VotePercentages(60, 40), headphones.votePercentages())
        assertEquals(100L, airPods.totalVotes)
        assertEquals(60L, keyboard.totalVotes)
        assertEquals(200L, vacuum.totalVotes)
        assertEquals(50L, headphones.totalVotes)
        assertEquals(referenceTime.plus(Duration.ofMinutes(150)), airPods.endsAt)
        assertEquals(referenceTime.plus(Duration.ofDays(1)), keyboard.endsAt)
        assertEquals(referenceTime.plus(Duration.ofDays(3)), vacuum.endsAt)
        assertEquals(referenceTime.plus(Duration.ofHours(12)), headphones.endsAt)
        assertEquals("AirPods Pro (2nd gen)", airPods.title)
        assertEquals(24_900L, airPods.priceMinorUnits)
        assertEquals(12, airPods.commentCount)
        assertEquals("Budget robot vacuum", vacuum.title)
        assertEquals(19_900L, vacuum.priceMinorUnits)
        assertEquals(8, vacuum.commentCount)
        assertEquals("alex", keyboard.authorNickname)
        assertEquals("mina", airPods.authorUserId)
        assertEquals("mock-user-alex", keyboard.authorUserId)
        assertEquals("mock-user-sara", headphones.authorUserId)
        assertEquals("joon", vacuum.authorUserId)
        assertEquals(FeedScope.Public, keyboard.scope)
        assertEquals(WishCategory.Electronics, keyboard.category)
        assertEquals("Mechanical keyboard", keyboard.title)
        assertEquals(8_900L, keyboard.priceMinorUnits)
        assertEquals(6, keyboard.commentCount)
        assertEquals("sara", headphones.authorNickname)
        assertEquals(FeedScope.Friends, headphones.scope)
        assertEquals(WishCategory.Electronics, headphones.category)
        assertEquals("Wireless headphones", headphones.title)
        assertEquals(12_900L, headphones.priceMinorUnits)
        assertEquals(9, headphones.commentCount)
        assertEquals(WishCardVariant.AccentContrast, keyboard.cardVariant)
        assertEquals(WishCardVariant.SoftDualTone, headphones.cardVariant)
    }

    @Test
    fun scopeCategoryAndCombinedFiltersUseAndSemanticsAndActualCount() {
        val wishes = MockFeedRepository(fixedClock).getWishes()

        assertEquals(
            listOf(
                MockFeedRepository.AIRPODS_ID,
                MockFeedRepository.MECHANICAL_KEYBOARD_ID,
            ),
            filterAndSortWishes(
                wishes,
                FeedScope.Public,
                FeedCategoryFilter.All,
                FeedSortOption.EndingSoon,
            ).map { it.id },
        )
        assertEquals(
            listOf(MockFeedRepository.WIRELESS_HEADPHONES_ID),
            filterAndSortWishes(
                wishes,
                FeedScope.Friends,
                FeedCategoryFilter.Electronics,
                FeedSortOption.EndingSoon,
            ).map { it.id },
        )
        assertEquals(
            2,
            filterAndSortWishes(
                wishes,
                FeedScope.Public,
                FeedCategoryFilter.Electronics,
                FeedSortOption.EndingSoon,
            ).size,
        )
        assertEquals(
            listOf(MockFeedRepository.ROBOT_VACUUM_ID),
            filterAndSortWishes(
                wishes,
                FeedScope.Friends,
                FeedCategoryFilter.Home,
                FeedSortOption.EndingSoon,
            ).map { it.id },
        )
        assertTrue(
            filterAndSortWishes(
                wishes,
                FeedScope.Public,
                FeedCategoryFilter.Home,
                FeedSortOption.EndingSoon,
            ).isEmpty(),
        )
    }

    @Test
    fun allSixSortOptionsUseTheRequiredOrder() {
        val wishes = sortableWishes()

        assertEquals(listOf("b", "a", "c"), ids(wishes, FeedSortOption.EndingSoon))
        assertEquals(listOf("c", "b", "a"), ids(wishes, FeedSortOption.Newest))
        assertEquals(listOf("c", "a", "b"), ids(wishes, FeedSortOption.MostVotes))
        assertEquals(listOf("b", "a", "c"), ids(wishes, FeedSortOption.FewestVotes))
        assertEquals(listOf("b", "c", "a"), ids(wishes, FeedSortOption.PriceHighToLow))
        assertEquals(listOf("a", "c", "b"), ids(wishes, FeedSortOption.PriceLowToHigh))
    }

    @Test
    fun equalSortValuesUseStableWishIdTieBreaking() {
        val same = listOf(
            wish(id = "z", totalVotes = 10),
            wish(id = "a", totalVotes = 10),
        )

        FeedSortOption.entries.forEach { option ->
            assertEquals(listOf("a", "z"), sortWishes(same, option).map { it.id })
        }
    }

    @Test
    fun expiredWishesRemainInTheSortedResult() {
        val expired = wish(
            id = "expired",
            endsAt = referenceTime.minusSeconds(1),
        )
        val future = wish(
            id = "future",
            endsAt = referenceTime.plusSeconds(1),
        )

        assertEquals(
            listOf("expired", "future"),
            sortWishes(listOf(future, expired), FeedSortOption.EndingSoon).map { it.id },
        )
    }

    @Test
    fun firstBuyRepeatSwitchAndSwitchBackFollowOneLocalVoteRule() {
        val repository = MockFeedRepository(fixedClock)
        val initial = repository.getWishes().first { it.id == MockFeedRepository.AIRPODS_ID }

        val firstBuy = repository.vote(initial.id, VoteChoice.Buy).first { it.id == initial.id }
        assertEquals(63, firstBuy.buyVotes)
        assertEquals(38, firstBuy.byeVotes)
        assertEquals(101L, firstBuy.totalVotes)
        assertEquals(VoteChoice.Buy, firstBuy.localVote)

        val repeatedBuy = repository.vote(initial.id, VoteChoice.Buy).first { it.id == initial.id }
        assertEquals(firstBuy, repeatedBuy)

        val switchedToBye = repository.vote(initial.id, VoteChoice.Bye).first { it.id == initial.id }
        assertEquals(62, switchedToBye.buyVotes)
        assertEquals(39, switchedToBye.byeVotes)
        assertEquals(101L, switchedToBye.totalVotes)
        assertEquals(VoteChoice.Bye, switchedToBye.localVote)

        val switchedBack = repository.vote(initial.id, VoteChoice.Buy)
            .first { it.id == initial.id }
        assertEquals(63, switchedBack.buyVotes)
        assertEquals(38, switchedBack.byeVotes)
        assertEquals(101L, switchedBack.totalVotes)
        assertEquals(VoteChoice.Buy, switchedBack.localVote)
    }

    @Test
    fun firstByeRepeatAndSwitchToBuyFollowOneLocalVoteRule() {
        val repository = MockFeedRepository(fixedClock)
        val wishId = MockFeedRepository.AIRPODS_ID

        val firstBye = repository.vote(wishId, VoteChoice.Bye).first { it.id == wishId }
        assertEquals(62, firstBye.buyVotes)
        assertEquals(39, firstBye.byeVotes)
        assertEquals(101L, firstBye.totalVotes)

        val repeatedBye = repository.vote(wishId, VoteChoice.Bye).first { it.id == wishId }
        assertEquals(firstBye, repeatedBye)

        val switchedToBuy = repository.vote(wishId, VoteChoice.Buy).first { it.id == wishId }
        assertEquals(63, switchedToBuy.buyVotes)
        assertEquals(38, switchedToBuy.byeVotes)
        assertEquals(101L, switchedToBuy.totalVotes)
    }

    @Test
    fun votingOneWishDoesNotMutateAnotherWish() {
        val repository = MockFeedRepository(fixedClock)
        val keyboardBefore = repository.getWishes()
            .first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }

        repository.vote(MockFeedRepository.AIRPODS_ID, VoteChoice.Buy)

        val keyboardAfter = repository.getWishes()
            .first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }
        assertEquals(keyboardBefore, keyboardAfter)
    }

    @Test
    fun unknownWishVoteDoesNotChangeRepositoryState() {
        val repository = MockFeedRepository(fixedClock)
        val before = repository.getWishes()

        assertEquals(before, repository.vote("missing", VoteChoice.Buy))
    }

    @Test
    fun incrementingCommentCountIsWishSpecificAndSurvivesLaterVotes() {
        val repository = MockFeedRepository(fixedClock)

        val afterComment = repository.incrementCommentCount(MockFeedRepository.AIRPODS_ID)
        assertEquals(
            13,
            afterComment.first { it.id == MockFeedRepository.AIRPODS_ID }.commentCount,
        )
        assertEquals(
            6,
            afterComment.first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }.commentCount,
        )

        val afterVote = repository.vote(MockFeedRepository.AIRPODS_ID, VoteChoice.Bye)
        assertEquals(
            13,
            afterVote.first { it.id == MockFeedRepository.AIRPODS_ID }.commentCount,
        )
    }

    @Test
    fun missingWishCommentIncrementDoesNotMutateRepository() {
        val repository = MockFeedRepository(fixedClock)
        val before = repository.getWishes()

        assertEquals(before, repository.incrementCommentCount("missing"))
    }

    @Test
    fun zeroVotesAreSafeAndPositiveTotalsAlwaysSumToOneHundredPercent() {
        val zero = wish(id = "zero", totalVotes = 0)
        assertEquals(VotePercentages(0, 0), zero.votePercentages())

        val uneven = wish(id = "uneven", buyVotes = 1, byeVotes = 2)
        val percentages = uneven.votePercentages()
        assertEquals(100, percentages.buy + percentages.bye)
        assertTrue(percentages.buy in 0..100)
        assertTrue(percentages.bye in 0..100)

        val large = wish(
            id = "large",
            buyVotes = Int.MAX_VALUE,
            byeVotes = Int.MAX_VALUE,
        )
        assertEquals(4_294_967_294L, large.totalVotes)
        assertEquals(VotePercentages(50, 50), large.votePercentages())

        val roundingEdge = wish(id = "rounding", buyVotes = 1, byeVotes = 6)
        assertEquals(VotePercentages(14, 86), roundingEdge.votePercentages())
    }

    @Test
    fun recreatingRepositoryResetsAllLocalVotes() {
        val first = MockFeedRepository(fixedClock)
        first.vote(MockFeedRepository.AIRPODS_ID, VoteChoice.Bye)
        assertFalse(first.getWishes().all { it.localVote == null })

        val recreated = MockFeedRepository(fixedClock)
        assertTrue(recreated.getWishes().all { it.localVote == null })
        assertEquals(62, recreated.getWishes().first().buyVotes)
        assertEquals(38, recreated.getWishes().first().byeVotes)
    }

    @Test
    fun createdWishesUseStableUniqueIdsAndApprovedInitialValues() {
        val repository = MockFeedRepository(fixedClock)
        val request = CreateWishRequest(
            authorNickname = "me",
            authorUserId = "mock-user-me",
            scope = FeedScope.Public,
            category = WishCategory.Other,
            title = "A new wish",
            priceMinorUnits = 24_999,
            currencyCode = "USD",
            description = "Optional",
            photoUriStrings = listOf("content://photo"),
            endsAt = null,
        )

        val first = repository.createWish(request)
        val second = repository.createWish(request.copy(title = "Second"))

        assertEquals("new-wish-1", first.id)
        assertEquals("new-wish-2", second.id)
        assertEquals(6, repository.getWishes().size)
        assertEquals("me", first.authorNickname)
        assertEquals("mock-user-me", first.authorUserId)
        assertEquals(WishCategory.Other, first.category)
        assertEquals(0, first.buyVotes)
        assertEquals(0, first.byeVotes)
        assertEquals(0, first.commentCount)
        assertEquals(null, first.localVote)
        assertEquals(null, first.endsAt)
        assertEquals(referenceTime, first.createdAt)
        assertEquals(listOf("content://photo"), first.photoUriStrings)
    }

    @Test
    fun endingSoonPlacesNoEndTimeAfterDatedWishesWithIdTieBreaking() {
        val datedB = wish(id = "b", endsAt = referenceTime.plusSeconds(10))
        val datedA = wish(id = "a", endsAt = referenceTime.plusSeconds(10))
        val noEndZ = wish(id = "z", endsAt = null)
        val noEndC = wish(id = "c", endsAt = null)

        assertEquals(
            listOf("a", "b", "c", "z"),
            sortWishes(listOf(noEndZ, datedB, noEndC, datedA), FeedSortOption.EndingSoon)
                .map { it.id },
        )
    }

    @Test
    fun otherCategoryIsVisibleThroughAllButNotExistingSpecificFilters() {
        val other = wish(id = "other").copy(category = WishCategory.Other)
        assertEquals(
            listOf("other"),
            filterAndSortWishes(
                listOf(other), FeedScope.Public, FeedCategoryFilter.All, FeedSortOption.Newest,
            ).map { it.id },
        )
        assertTrue(
            filterAndSortWishes(
                listOf(other), FeedScope.Public, FeedCategoryFilter.Electronics, FeedSortOption.Newest,
            ).isEmpty(),
        )
    }

    @Test
    fun otherFilterCombinesWithScopeAndSortAndAllRestoresCategories() {
        val olderOther = wish(id = "older-other", createdAt = referenceTime.minusSeconds(20))
            .copy(category = WishCategory.Other)
        val newerOther = wish(id = "newer-other", priceMinorUnits = 200,
            createdAt = referenceTime.minusSeconds(10))
            .copy(category = WishCategory.Other)
        val friendOther = wish(id = "friend-other")
            .copy(scope = FeedScope.Friends, category = WishCategory.Other)
        val electronics = wish(id = "electronics").copy(category = WishCategory.Electronics)
        val wishes = listOf(olderOther, electronics, friendOther, newerOther)

        assertEquals(listOf("newer-other", "older-other"),
            filterAndSortWishes(wishes, FeedScope.Public, FeedCategoryFilter.Other,
                FeedSortOption.Newest).map { it.id })
        assertEquals(listOf("older-other", "newer-other"),
            filterAndSortWishes(wishes, FeedScope.Public, FeedCategoryFilter.Other,
                FeedSortOption.PriceLowToHigh).map { it.id })
        assertEquals(listOf("friend-other"),
            filterAndSortWishes(wishes, FeedScope.Friends, FeedCategoryFilter.Other,
                FeedSortOption.Newest).map { it.id })
        assertEquals(listOf("electronics", "newer-other", "older-other"),
            filterAndSortWishes(wishes, FeedScope.Public, FeedCategoryFilter.All,
                FeedSortOption.Newest).map { it.id })
        assertEquals(listOf("electronics"),
            filterAndSortWishes(wishes, FeedScope.Public, FeedCategoryFilter.Electronics,
                FeedSortOption.Newest).map { it.id })
    }

    private fun ids(wishes: List<Wish>, option: FeedSortOption): List<String> =
        sortWishes(wishes, option).map { it.id }

    private fun sortableWishes(): List<Wish> = listOf(
        wish(
            id = "a",
            priceMinorUnits = 100,
            totalVotes = 10,
            createdAt = referenceTime.minusSeconds(30),
            endsAt = referenceTime.plusSeconds(20),
        ),
        wish(
            id = "b",
            priceMinorUnits = 300,
            totalVotes = 5,
            createdAt = referenceTime.minusSeconds(20),
            endsAt = referenceTime.plusSeconds(10),
        ),
        wish(
            id = "c",
            priceMinorUnits = 200,
            totalVotes = 20,
            createdAt = referenceTime.minusSeconds(10),
            endsAt = referenceTime.plusSeconds(30),
        ),
    )

    private fun wish(
        id: String,
        priceMinorUnits: Long = 100,
        totalVotes: Int = 2,
        buyVotes: Int = totalVotes / 2,
        byeVotes: Int = totalVotes - buyVotes,
        createdAt: Instant = referenceTime,
        endsAt: Instant? = referenceTime.plusSeconds(60),
    ) = Wish(
        id = id,
        authorNickname = "tester",
        scope = FeedScope.Public,
        category = WishCategory.Hobby,
        title = "Wish $id",
        priceMinorUnits = priceMinorUnits,
        currencyCode = "USD",
        commentCount = 0,
        buyVotes = buyVotes,
        byeVotes = byeVotes,
        createdAt = createdAt,
        endsAt = endsAt,
        cardVariant = WishCardVariant.AccentContrast,
    )
}
