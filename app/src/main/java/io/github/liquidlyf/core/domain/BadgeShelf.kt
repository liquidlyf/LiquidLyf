package io.github.liquidlyf.core.domain

import io.github.liquidlyf.core.model.Donation
import io.github.liquidlyf.core.model.Gender
import java.time.Duration
import java.time.Instant

/**
 * D36: Profile's badges as medals. All 6 always show, earned or not: how far a count badge is, and
 * once earned, when (from the donation history). [BadgeCalculator] still decides what is earned;
 * this only describes it, so the rules (Regular stays live) don't change.
 */
data class BadgeShelf(val medals: List<Medal>, val next: NextBadge?) {
    val earnedCount: Int get() = medals.count { it.earned }
}

/** One medal. */
data class Medal(
    val badge: Badge,
    val earned: Boolean,
    /** A count badge's donations needed (1, 3, 5, 10); null for Rapid responder and Regular. */
    val needed: Int?,
    /** A count badge's donations so far, at most [needed]; 0 for the others. */
    val progress: Int,
    /**
     * When it was earned, when the history says: a count badge on its [needed]th donation, Regular
     * on the 3rd donation of the current run. Rapid responder has none (the Worker stores no date).
     */
    val earnedAt: Instant?,
)

/** The line above the medals. */
sealed interface NextBadge {
    /** 0 donations: the first earns First drop. */
    data object First : NextBadge

    /** [left] more donations to [badge]: [done] of its [needed] so far (the bar). */
    data class More(val left: Int, val badge: Badge, val done: Int, val needed: Int) : NextBadge

    /** All 6 earned: thank you. */
    data object All : NextBadge
}

/** A count badge's donations needed, as [BadgeCalculator] awards it; null for the others. */
val Badge.donationsNeeded: Int?
    get() = when (this) {
        Badge.FIRST_DROP -> 1
        Badge.LIFE_SAVER -> 3
        Badge.HERO -> 5
        Badge.LEGEND -> 10
        Badge.RAPID_RESPONDER, Badge.REGULAR -> null
    }

class BadgeShelfCalculator(private val rules: EligibilityRules = EligibilityRules()) {

    /** [earned] from [BadgeCalculator.badges] for the same [donations]. */
    fun shelf(earned: List<Badge>, donations: List<Donation>, gender: Gender?): BadgeShelf {
        val dates = donations.map { it.donatedAt }.sorted()
        val count = dates.size
        val medals = Badge.entries.map { badge ->
            val needed = badge.donationsNeeded
            val on = badge in earned
            Medal(
                badge = badge,
                earned = on,
                needed = needed,
                progress = needed?.let { minOf(count, it) } ?: 0,
                earnedAt = when {
                    !on -> null
                    needed != null -> dates.getOrNull(needed - 1)
                    badge == Badge.REGULAR -> regularSince(dates, gender)
                    else -> null
                },
            )
        }
        val next = when {
            medals.all { it.earned } -> NextBadge.All
            count == 0 -> NextBadge.First
            // 10 or more without all 6: no line (D36, no new words).
            else -> Badge.entries.firstNotNullOfOrNull { b ->
                b.donationsNeeded?.takeIf { count < it }?.let { needed -> NextBadge.More(needed - count, b, count, needed) }
            }
        }
        return BadgeShelf(medals, next)
    }

    /**
     * Regular's date: the 3rd donation of the current run. Going back from the latest, the run
     * holds the donations whose gaps are each under 2 rest periods (as [BadgeCalculator.isRegular]
     * counts them); its 3rd-oldest earned the badge. Null if the run is shorter than 3.
     */
    fun regularSince(datesOldestFirst: List<Instant>, gender: Gender?): Instant? {
        if (datesOldestFirst.isEmpty()) return null
        val window = Duration.ofDays(2L * rules.intervalDays(gender))
        var start = datesOldestFirst.lastIndex
        while (start > 0 && Duration.between(datesOldestFirst[start - 1], datesOldestFirst[start]) < window) start--
        return datesOldestFirst.getOrNull(start + BadgeCalculator.REGULAR_DONATIONS - 1)
    }
}
