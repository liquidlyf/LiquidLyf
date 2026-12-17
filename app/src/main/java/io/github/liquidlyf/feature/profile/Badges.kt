package io.github.liquidlyf.feature.profile

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.liquidlyf.R
import io.github.liquidlyf.core.designsystem.LLIcons
import io.github.liquidlyf.core.designsystem.LiquidLyfTheme
import io.github.liquidlyf.core.designsystem.Spacing
import io.github.liquidlyf.core.designsystem.StatusTone
import io.github.liquidlyf.core.designsystem.colors
import io.github.liquidlyf.core.designsystem.components.SheetDragHandle
import io.github.liquidlyf.core.designsystem.components.isLargeText
import io.github.liquidlyf.core.designsystem.dateText
import io.github.liquidlyf.core.domain.Badge
import io.github.liquidlyf.core.domain.BadgeShelf
import io.github.liquidlyf.core.domain.Medal
import io.github.liquidlyf.core.domain.NextBadge

/*
 * D36 (the maintainer, 18 Dec 2026, from D's ui-audit/badges.html): Profile's badges as medals with
 * ribbons, all 6 always shown, above "Donation history". Earned ones are filled red with a ✓ and
 * "Earned"; the others are a dashed grey ring with "Not yet" or "3 of 5", so colour is never the
 * only signal. A tap opens a sheet with when it was earned or how far it is, and what it means.
 */

/** The section: "Badges" with "3 of 6 earned", the next-badge line, then the 6 medals. */
@Composable
internal fun BadgesSection(shelf: BadgeShelf, onOpen: (Badge) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        BadgesHeader(shelf.earnedCount)
        shelf.next?.let { NextBadgeLine(it) }
        MedalGrid(shelf.medals, onOpen)
    }
}

/** One heading for TalkBack ("Badges, 3 of 6 earned"); at large text the count goes under the title, whole. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgesHeader(earned: Int) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.profile_badges_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = true),
        )
        Text(
            stringResource(R.string.badges_earned_count, earned, Badge.entries.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = false,
        )
    }
}

/** The goal you can see: the first badge, the next count badge (with a bar), or thanks. Read once by TalkBack. */
@Composable
private fun NextBadgeLine(next: NextBadge) {
    val text = when (next) {
        NextBadge.First -> stringResource(R.string.badges_next_first)
        is NextBadge.More -> pluralStringResource(R.plurals.badges_next_more, next.left, next.left, stringResource(next.badge.nameRes))
        NextBadge.All -> stringResource(R.string.badges_all_earned)
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(if (next == NextBadge.All) LLIcons.Favorite else LLIcons.Flag),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (next is NextBadge.More) BadgeBar(next.done.toFloat() / next.needed, Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** 3 columns; 2 with large text, so no name breaks mid-word. */
@Composable
private fun MedalGrid(medals: List<Medal>, onOpen: (Badge) -> Unit) {
    val columns = if (isLargeText()) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        medals.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                row.forEach { m -> MedalButton(m, onOpen, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The whole medal is one button. TalkBack reads "{name}, earned. {what it means}" or "{name}, not
 * earned yet, 3 of 5", and adds "Double-tap to see details" itself from the click label.
 */
@Composable
private fun MedalButton(medal: Medal, onOpen: (Badge) -> Unit, modifier: Modifier = Modifier) {
    val name = stringResource(medal.badge.nameRes)
    val progress = medal.progressText()
    val spoken = when {
        medal.earned -> stringResource(R.string.badge_talk_earned, name, stringResource(medal.badge.descriptionRes))
        progress != null -> stringResource(R.string.badge_talk_not_yet_progress, name, progress)
        else -> stringResource(R.string.badge_talk_not_yet, name)
    }
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(R.string.action_see_details), role = Role.Button) { onOpen(medal.badge) }
            .semantics { contentDescription = spoken }
            .heightIn(min = Spacing.minTouchTarget)
            .padding(vertical = Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            MedalArt(medal, big = false, behind = MaterialTheme.colorScheme.background)
            Text(name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            Text(
                if (medal.earned) stringResource(R.string.badge_earned) else progress ?: stringResource(R.string.badge_not_yet),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (medal.earned) FontWeight.SemiBold else null,
                color = if (medal.earned) LiquidLyfTheme.extendedColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * The disc with its icon and two ribbon tails under it. Earned: a red ring on a light red fill, a
 * red icon, red tails and a ✓; not yet: a dashed grey ring, a grey icon and pale tails.
 * [behind] is the colour around it, for the ✓'s rim.
 */
@Composable
private fun MedalArt(medal: Medal, big: Boolean, behind: Color) {
    val scheme = MaterialTheme.colorScheme
    val disc = if (big) 96.dp else 64.dp
    val tailsWidth = if (big) 56.dp else 40.dp
    val tailsHeight = if (big) 25.dp else 18.dp
    Box(Modifier.width(disc + CHECK_OVERHANG * 2).height(disc + tailsHeight - TAILS_UNDER_DISC)) {
        Canvas(Modifier.align(Alignment.BottomCenter).size(tailsWidth, tailsHeight)) {
            ribbonTails(if (medal.earned) scheme.primary else scheme.outlineVariant)
        }
        Box(Modifier.align(Alignment.TopCenter).size(disc)) {
            val ring = if (medal.earned) {
                Modifier.background(scheme.primaryContainer, CircleShape).border(3.dp, scheme.primary, CircleShape)
            } else {
                Modifier.background(behind, CircleShape).dashedRing(scheme.outline)
            }
            Box(Modifier.size(disc).then(ring), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(medal.badge.icon),
                    contentDescription = null,
                    tint = if (medal.earned) scheme.primary else scheme.outline,
                    modifier = Modifier.size(if (big) 44.dp else 30.dp),
                )
            }
            if (medal.earned) Check(big, behind, Modifier.align(Alignment.BottomEnd).offset(x = CHECK_OVERHANG, y = 2.dp))
        }
    }
}

@Composable
private fun Check(big: Boolean, behind: Color, modifier: Modifier) {
    val size: Dp = if (big) 28.dp else 22.dp
    Box(
        modifier
            .size(size)
            .background(behind, CircleShape)
            .padding(2.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(LLIcons.Check), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size - 8.dp))
    }
}

private fun Modifier.dashedRing(color: Color): Modifier = drawBehind {
    val width = 2.dp.toPx()
    drawCircle(
        color = color,
        radius = size.minDimension / 2 - width / 2,
        style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/** Two ribbon tails, from the picture's 40 × 18 drawing. */
private fun DrawScope.ribbonTails(color: Color) {
    val sx = size.width / 40f
    val sy = size.height / 18f
    fun tail(vararg xy: Float) = Path().apply {
        moveTo(xy[0] * sx, xy[1] * sy)
        for (i in 2 until xy.size step 2) lineTo(xy[i] * sx, xy[i + 1] * sy)
        close()
    }
    drawPath(tail(9f, 0f, 18f, 0f, 14f, 18f, 9f, 14f, 4f, 18f), color)
    drawPath(tail(22f, 0f, 31f, 0f, 36f, 18f, 31f, 14f, 26f, 18f), color)
}

/** How far, filled to donations ÷ the badge's number. Silent for TalkBack: the words say it. */
@Composable
private fun BadgeBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant)
            .clearAndSetSemantics {},
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

/** The app's usual bottom sheet: the big medal, its name (a heading), where it stands, and what it means or how to earn it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BadgeSheet(medal: Medal, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), dragHandle = { SheetDragHandle() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.md).padding(bottom = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.clearAndSetSemantics {}) { MedalArt(medal, big = true, behind = BottomSheetDefaults.ContainerColor) }
            Text(
                stringResource(medal.badge.nameRes),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = Spacing.xs).semantics { heading() },
            )
            SheetStatus(medal)
            val needed = medal.needed
            if (!medal.earned && needed != null && medal.progress > 0) {
                BadgeBar(medal.progress.toFloat() / needed, Modifier.padding(top = Spacing.md))
            }
            Text(
                stringResource(if (medal.earned) R.string.badge_what_it_means else R.string.badge_how_to_earn),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.md, bottom = Spacing.xxs),
            )
            Text(stringResource(medal.howText()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** "Earned on … · your 3rd donation", "Earned on …" (Regular), "Earned" (Rapid responder), "3 of 5 · 2 more to go" or "Not yet". */
@Composable
private fun SheetStatus(medal: Medal) {
    val date = medal.earnedAt?.let { dateText(it) }
    val needed = medal.needed
    val progress = medal.progressText()
    val text = when {
        medal.earned && date != null && needed != null ->
            stringResource(R.string.badge_earned_on_nth, date, stringResource(ordinalRes(needed)))
        medal.earned && date != null -> stringResource(R.string.badge_earned_on, date)
        medal.earned -> stringResource(R.string.badge_earned)
        progress != null && needed != null -> progress + " · " + stringResource(R.string.badge_to_go, needed - medal.progress)
        else -> stringResource(R.string.badge_not_yet)
    }
    val tone = (if (medal.earned) StatusTone.Success else StatusTone.Neutral).colors()
    Surface(shape = MaterialTheme.shapes.small, color = tone.container, contentColor = tone.content) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            if (medal.earned) Icon(painterResource(LLIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** "3 of 5" for a count badge with a start, else nothing ("Not yet"). */
@Composable
private fun Medal.progressText(): String? {
    val needed = needed ?: return null
    return if (!earned && progress > 0) stringResource(R.string.badge_progress, progress, needed) else null
}

/** Earned: what it means; not yet: how to earn it. Regular's line says how to keep it, too. */
@StringRes
private fun Medal.howText(): Int = when {
    badge == Badge.REGULAR -> R.string.badge_regular_how
    !earned && badge == Badge.RAPID_RESPONDER -> R.string.badge_rapid_responder_how
    else -> badge.descriptionRes
}

@StringRes
private fun ordinalRes(donation: Int): Int = when (donation) {
    1 -> R.string.badge_ordinal_1
    3 -> R.string.badge_ordinal_3
    5 -> R.string.badge_ordinal_5
    else -> R.string.badge_ordinal_10
}

internal val Badge.nameRes: Int
    @StringRes get() = when (this) {
        Badge.FIRST_DROP -> R.string.badge_first_drop
        Badge.LIFE_SAVER -> R.string.badge_life_saver
        Badge.HERO -> R.string.badge_hero
        Badge.LEGEND -> R.string.badge_legend
        Badge.RAPID_RESPONDER -> R.string.badge_rapid_responder
        Badge.REGULAR -> R.string.badge_regular
    }

private val Badge.descriptionRes: Int
    @StringRes get() = when (this) {
        Badge.FIRST_DROP -> R.string.badge_first_drop_desc
        Badge.LIFE_SAVER -> R.string.badge_life_saver_desc
        Badge.HERO -> R.string.badge_hero_desc
        Badge.LEGEND -> R.string.badge_legend_desc
        Badge.RAPID_RESPONDER -> R.string.badge_rapid_responder_desc
        Badge.REGULAR -> R.string.badge_regular_desc
    }

/** Each badge its own icon (COLOR-01). */
private val Badge.icon: Int
    @DrawableRes get() = when (this) {
        Badge.FIRST_DROP -> LLIcons.BloodDrop
        Badge.LIFE_SAVER -> LLIcons.Favorite
        Badge.HERO -> LLIcons.Shield
        Badge.LEGEND -> LLIcons.Premium
        Badge.RAPID_RESPONDER -> LLIcons.Bolt
        Badge.REGULAR -> LLIcons.EventRepeat
    }

/** How far the ✓ reaches past the disc's edge. */
private val CHECK_OVERHANG = 4.dp

/** How much of the tails sits behind the disc. */
private val TAILS_UNDER_DISC = 8.dp
