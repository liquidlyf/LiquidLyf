package io.github.liquidlyf.core.domain

import io.github.liquidlyf.core.model.BloodComponent
import io.github.liquidlyf.core.model.Donation
import io.github.liquidlyf.core.model.DonationSource
import io.github.liquidlyf.core.model.Gender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** D36: what each medal shows, its date, and the line above them. The earning rules stay [BadgeCalculator]'s. */
class BadgeShelfTest {
    private val now = Instant.parse("2026-12-18T06:00:00Z")
    private val calc = BadgeCalculator()
    private val shelves = BadgeShelfCalculator()

    private fun daysAgo(days: Long) = now.minus(Duration.ofDays(days))

    private fun donation(daysAgo: Long) = Donation(
        id = "d-$daysAgo", donatedAt = daysAgo(daysAgo), component = BloodComponent.WHOLE_BLOOD, hospitalName = null,
        requestId = null, verified = false, source = DonationSource.SELF, createdAt = daysAgo(daysAgo),
    )

    /** One donation every [gapDays], the latest [latestDaysAgo] days ago, newest first (as Profile holds them). */
    private fun every(gapDays: Long, count: Int, latestDaysAgo: Long = 10) = (0 until count).map { donation(latestDaysAgo + it * gapDays) }

    private fun shelf(donations: List<Donation>, rapid: Boolean = false) =
        shelves.shelf(calc.badges(donations, Gender.MALE, rapid, now), donations, Gender.MALE)

    private fun BadgeShelf.medal(b: Badge) = medals.single { it.badge == b }

    @Test
    fun `all 6 medals always show, in the profile's order`() {
        assertEquals(Badge.entries.toList(), shelf(emptyList()).medals.map { it.badge })
        assertEquals(Badge.entries.toList(), shelf(every(100, 12), rapid = true).medals.map { it.badge })
    }

    @Test
    fun `the count thresholds are the calculator's`() {
        // Spread wide, so Regular stays out of it.
        for (n in 0..12) {
            val donations = every(400, n)
            val earnedByCalc = calc.badges(donations, Gender.MALE, false, now).filter { it.donationsNeeded != null }
            val earnedByNeed = Badge.entries.filter { b -> b.donationsNeeded?.let { n >= it } == true }
            assertEquals("$n donations", earnedByCalc, earnedByNeed)
        }
    }

    @Test
    fun `an earned count medal is dated by its own donation, counting the history by date`() {
        // 5 donations, newest first; oldest is 1610 days ago.
        val s = shelf(every(400, 5))
        assertEquals(daysAgo(1610), s.medal(Badge.FIRST_DROP).earnedAt) // the 1st
        assertEquals(daysAgo(810), s.medal(Badge.LIFE_SAVER).earnedAt) // the 3rd
        assertEquals(daysAgo(10), s.medal(Badge.HERO).earnedAt) // the 5th
        assertEquals(5, s.medal(Badge.HERO).needed)
        assertNull(s.medal(Badge.LEGEND).earnedAt)
    }

    @Test
    fun `the order the history comes in doesn't change the dates`() {
        val donations = every(400, 5)
        assertEquals(shelf(donations), shelf(donations.shuffled(java.util.Random(7))))
    }

    @Test
    fun `a count medal not earned yet shows how far, never past its number`() {
        val s = shelf(every(400, 3))
        assertFalse(s.medal(Badge.HERO).earned)
        assertEquals(3, s.medal(Badge.HERO).progress)
        assertEquals(5, s.medal(Badge.HERO).needed)
        assertEquals(3, s.medal(Badge.LEGEND).progress)
        assertEquals(10, shelf(every(400, 12)).medal(Badge.LEGEND).progress)
        assertEquals(0, shelf(emptyList()).medal(Badge.FIRST_DROP).progress)
    }

    @Test
    fun `Rapid responder has no count and no date`() {
        val s = shelf(emptyList(), rapid = true)
        val rapid = s.medal(Badge.RAPID_RESPONDER)
        assertTrue(rapid.earned)
        assertNull(rapid.needed)
        assertEquals(0, rapid.progress)
        assertNull(rapid.earnedAt)
        // Still 0 donations: the line names the first badge.
        assertEquals(NextBadge.First, s.next)
    }

    @Test
    fun `Regular is dated by the 3rd donation of the current run`() {
        // The gallery's history: 420, 200 and 40 days ago (gaps 220 and 160, under 240).
        val s = shelf(listOf(donation(40), donation(200), donation(420)))
        assertTrue(s.medal(Badge.REGULAR).earned)
        assertEquals(daysAgo(40), s.medal(Badge.REGULAR).earnedAt)
    }

    @Test
    fun `Regular's run starts after a long gap, not at the first donation`() {
        // 1000 → 700 is 300 days (2 rest periods = 240: the run breaks); then 700, 500, 300, 100.
        val donations = listOf(donation(100), donation(300), donation(500), donation(700), donation(1000))
        val s = shelf(donations)
        assertTrue(s.medal(Badge.REGULAR).earned)
        // The run's 3rd donation, not the history's 3rd (500 days ago).
        assertEquals(daysAgo(300), s.medal(Badge.REGULAR).earnedAt)
        assertEquals(daysAgo(500), s.medal(Badge.LIFE_SAVER).earnedAt)
    }

    @Test
    fun `Regular grey again is not earned, with no date and no count`() {
        // A run of 3, but the latest is over 8 months ago: the calculator says not Regular any more.
        val s = shelf(listOf(donation(300), donation(450), donation(600)))
        val regular = s.medal(Badge.REGULAR)
        assertFalse(regular.earned)
        assertNull(regular.earnedAt)
        assertNull(regular.needed)
        assertEquals(0, regular.progress)
    }

    @Test
    fun `the run's date needs 3 in the run`() {
        val dates = listOf(daysAgo(900), daysAgo(200), daysAgo(40)) // 900 → 200: the run breaks
        assertNull(shelves.regularSince(dates, Gender.MALE))
        assertNull(shelves.regularSince(emptyList(), Gender.MALE))
        assertEquals(daysAgo(40), shelves.regularSince(listOf(daysAgo(400), daysAgo(200), daysAgo(40)), Gender.MALE))
    }

    @Test
    fun `the line above the medals`() {
        assertEquals(NextBadge.First, shelf(emptyList()).next)
        assertEquals(NextBadge.More(left = 2, badge = Badge.LIFE_SAVER, done = 1, needed = 3), shelf(every(400, 1)).next)
        assertEquals(NextBadge.More(left = 1, badge = Badge.LIFE_SAVER, done = 2, needed = 3), shelf(every(400, 2)).next)
        assertEquals(NextBadge.More(left = 2, badge = Badge.HERO, done = 3, needed = 5), shelf(every(400, 3)).next)
        assertEquals(NextBadge.More(left = 1, badge = Badge.HERO, done = 4, needed = 5), shelf(every(400, 4)).next)
        assertEquals(NextBadge.More(left = 5, badge = Badge.LEGEND, done = 5, needed = 10), shelf(every(400, 5)).next)
        assertEquals(NextBadge.More(left = 1, badge = Badge.LEGEND, done = 9, needed = 10), shelf(every(400, 9)).next)
        // 10 or more without all 6 (no Rapid responder): no line.
        assertNull(shelf(every(100, 10)).next)
        assertNull(shelf(every(400, 12), rapid = true).next)
        // All 6: thank you.
        val all = shelf(every(100, 10), rapid = true)
        assertEquals(6, all.earnedCount)
        assertEquals(NextBadge.All, all.next)
    }

    @Test
    fun `the earned count`() {
        assertEquals(0, shelf(emptyList()).earnedCount)
        assertEquals(3, shelf(listOf(donation(40), donation(200), donation(420))).earnedCount)
    }
}
