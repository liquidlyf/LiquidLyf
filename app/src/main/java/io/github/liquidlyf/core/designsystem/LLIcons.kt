package io.github.liquidlyf.core.designsystem

import io.github.liquidlyf.R

/**
 * App icons: Material Symbols Rounded, 24dp (Apache-2.0), as vector drawables in
 * res/drawable. Use with Icon(painterResource(LLIcons.Home), contentDescription).
 * Add new icons from https://fonts.google.com/icons (Android, Rounded, weight 400).
 */
object LLIcons {
    // Navigation (outlined when not selected, filled when selected)
    val Home = R.drawable.ic_home
    val HomeFilled = R.drawable.ic_home_filled
    val Requests = R.drawable.ic_bloodtype
    val RequestsFilled = R.drawable.ic_bloodtype_filled
    val Donors = R.drawable.ic_person_search
    val DonorsFilled = R.drawable.ic_person_search_filled
    val Profile = R.drawable.ic_person
    val ProfileFilled = R.drawable.ic_person_filled
    val Notifications = R.drawable.ic_notifications
    val NotificationsFilled = R.drawable.ic_notifications_filled
    val NotificationsOff = R.drawable.ic_notifications_off

    // Actions
    val ArrowBack = R.drawable.ic_arrow_back
    val ChevronRight = R.drawable.ic_chevron_right
    /** D31: the waiting line ("the blood request you were sent"). */
    val Mail = R.drawable.ic_mail
    val Settings = R.drawable.ic_settings
    val Add = R.drawable.ic_add
    val Refresh = R.drawable.ic_refresh
    /** Plan 9.4: the update card and the Please update screen. */
    val Download = R.drawable.ic_download
    val Check = R.drawable.ic_check
    val Visibility = R.drawable.ic_visibility
    val Lock = R.drawable.ic_lock
    val VisibilityOff = R.drawable.ic_visibility_off
    val Palette = R.drawable.ic_palette
    val Language = R.drawable.ic_language

    // States
    val Error = R.drawable.ic_error
    val Warning = R.drawable.ic_warning
    val Inbox = R.drawable.ic_inbox
    val WifiOff = R.drawable.ic_wifi_off
    val BloodDrop = R.drawable.ic_water_drop

    // Urgency
    val PriorityHigh = R.drawable.ic_priority_high
    val Schedule = R.drawable.ic_schedule
    val Event = R.drawable.ic_event

    // Request and offer status
    val HourglassTop = R.drawable.ic_hourglass_top
    val CheckCircle = R.drawable.ic_check_circle

    /** A rule not met yet (D24: "○ At least 8 characters"); [CheckCircle] once it is. */
    val Circle = R.drawable.ic_circle
    val Cancel = R.drawable.ic_cancel
    val History = R.drawable.ic_history
    val Block = R.drawable.ic_block
    val VolunteerActivism = R.drawable.ic_volunteer_activism
    val Verified = R.drawable.ic_verified
    val Favorite = R.drawable.ic_favorite
    val Undo = R.drawable.ic_undo

    // Requests and contact (Phase 4)
    val Call = R.drawable.ic_call
    val Copy = R.drawable.ic_content_copy
    val Share = R.drawable.ic_share
    val MoreVert = R.drawable.ic_more_vert
    val Location = R.drawable.ic_location_on
    val Hospital = R.drawable.ic_local_hospital
    val Map = R.drawable.ic_map
    val Edit = R.drawable.ic_edit
    val Close = R.drawable.ic_close
    val Flag = R.drawable.ic_flag
    val Group = R.drawable.ic_group
    val Remove = R.drawable.ic_remove
    val Info = R.drawable.ic_info
    val Shield = R.drawable.ic_shield
    val Delete = R.drawable.ic_delete
    val Logout = R.drawable.ic_logout
    val Key = R.drawable.ic_key
    val Help = R.drawable.ic_help

    // Badges and tags: each its own icon (COLOR-01)
    val Bolt = R.drawable.ic_bolt
    val Premium = R.drawable.ic_workspace_premium
    val EventRepeat = R.drawable.ic_event_repeat
    val ActiveDot = R.drawable.ic_active_dot

    /** A list bullet (the same filled dot), where a check would look already ticked (FORM-03). */
    val Bullet = R.drawable.ic_active_dot
}
