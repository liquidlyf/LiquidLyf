---
title: Privacy Policy
lang: en
permalink: /privacy
description: What data LiquidLyf collects, who can see it, how long it is kept, and how to delete it.
alternate: /bn/privacy
status: draft, needs legal review
---

<!-- DRAFT. Placeholders in [BRACKETS] are listed in docs/website-drafts/README.md.
     CHECK comments mark facts to confirm before publishing. -->

# LiquidLyf Privacy Policy

**Effective date:** [EFFECTIVE DATE]

LiquidLyf is a free app that connects blood donors with people who need blood in Bangladesh. You trust
us with your phone number and your blood group, so we collect as little as we can, show it to as few
people as we can, and explain everything here in plain words.

<div class="glance" markdown="1">

## At a glance
- Your phone number is **never shown publicly**. A requester sees it only if you offer to donate for
  their request, and you see a requester's number only after you offer, while your offer is active.
- We don't sell your data, we don't show ads, and we don't use advertising or analytics trackers.
- You can delete your account and its data at any time, in the app or by email.

</div>

[CONTENTS]

## 1. Who we are

LiquidLyf is an open-source project run by volunteers. The app is published by **[PUBLISHER]**
([COUNTRY OR POSTAL ADDRESS]), who are responsible for your data under this policy.

**Privacy contact:** [liquidlyf@gmail.com](mailto:liquidlyf@gmail.com?subject=Privacy) (please write "Privacy" in the subject).

The app's source code is public at <https://github.com/liquidlyf/LiquidLyf>, so anyone can check what
it does with your data.

## 2. What we collect

### When you create an account
<!-- C27 = b (the maintainer, 20 Nov 2026 16:14): where data goes says LiquidLyf's account or server,
     not "us", as in C26: the Google sign-in line and the device token line, approved as written. -->
- Your email address, and how you sign in (email and password, Google, or both). If you sign in with
  Google, your name, email address and profile picture link come from Google into your LiquidLyf
  account. The picture isn't shown anywhere in the app.
- Your password is handled by Google's Firebase Authentication. We never see it.
- That you are 18 or older and accepted these terms, with the date and the version you accepted.
- **If you change your email address:** it changes only once you open the link sent to the new address
  (by Google's Firebase Authentication). Until then, the app also keeps the new email address on your
  phone, to show that the change is waiting for you to confirm it. The address kept on your phone is
  deleted when the change is confirmed, when you ask to change to a different address, or when you
  sign out. Three days after you asked for the change, it's no longer shown, and it's deleted the
  first time the app opens after that.

<!-- D34 (picked 20 Nov 2026 19:03); the Bangla approved (C30 OK, 19:04), its 3-day clause then matched
     to A's commit 8a73505, in the words of C29 b. Checked there: the pending address is the app's
     DataStore file "requested_email" (the address and when Change email was asked; RequestedEmail.kt),
     excluded from backups like everything the app stores. Cleared when the change is confirmed or the
     session ends (AuthRepository.checkAccount), replaced by a newer Change email (keep() overwrites),
     cleared at any sign-out (SessionManager.forgetThisPerson). From 3 days after the request it isn't
     shown or used (freshAt), and dropIfOld() deletes it at the next app start (MainActivity). Firebase
     Authentication sends the link and holds the pending change. Re-check when Change email or the
     requested_email store changes. -->

### Your profile
- Your full name and phone number.
- Your area: division, district, and upazila or city corporation.
- Your blood group, if you add it. Donors need it.
- Your app language.

If you choose to become a donor, the app also asks for:
- Gender and birth year. We use them only to check whether you can donate and to count your rest
  period after a donation. They are never shown to other users.
- Whether you weigh at least 45 kg (yes or no).
- Whether you are available to donate, and the date of your last donation.
- Whether you chose to be listed as a donor, and when you chose it.

Until you choose to become a donor, the app doesn't ask for these. Until then, two of your settings are
simply off: being listed as a donor, and being available to donate. When you finish the donor steps,
your answers are saved to your account on LiquidLyf's server, even if you choose "Not now" at the last
step.

If you stop partway through the donor steps, the answers you gave so far are kept **only on your
phone**, so you don't have to answer again later. They aren't sent to LiquidLyf's server, and they
aren't included in your phone's backup (such as Google's). They're deleted from your phone when you
sign out, or once you finish the steps and they're saved to your account.

<!-- D1 = a (the maintainer, 17 Nov 2026 22:31): people who only ask for blood skip the donor questions.
     Fields from B (rules 92218d2, 17 Nov): everyone has name, phone, area, app language; blood group is
     optional for everyone (the app needs it to list a donor: setup_no_group_listing); available and
     showInDonorSearch are stored as false for everyone; gender, birthYear, weightOk, lastDonationAt and
     consentAt are absent until the person chooses to donate, and the rules keep a profile without them
     unlisted, unavailable and unable to offer. Nothing new is stored (no "need blood / want to donate"
     field). The page doesn't name the app's button, so it holds if A's label changes. -->

<!-- D28 + D29 (the maintainer, 20 Nov 2026), with the Bangla reviewed (C26 OK with the maintainer's
     changes, 20 Nov 2026 12:45: "LiquidLyf's server", not "us"; the "Not now" button named). Checked in
     A's commits, D28 1728a71 and D29 7bfe8c3. D28: the donor steps' answers so far stay in the app's
     DataStore file "profile_setup", for the signed-in account only (the setup choice, blood group or
     "don't know", gender, birth year, the weight answer, last donation or "never", the list-me
     answer); deleted when Become a donor is finished (BecomeDonorViewModel), at sign-out
     (MainViewModel, so at account deletion too) and at uninstall. No cloud backup or device transfer
     (allowBackup false; data_extraction_rules exclude everything). "Not now" (consent_not_now) at
     "list me" is the normal Become a donor finish: bloodGroup, gender, birthYear, weightOk and
     lastDonationAt go to the person's own users document with showInDonorSearch false, available
     false, no consentAt and no donor card. So B's note above ("absent until the person chooses to
     donate") means "until they finish the donor steps". D29 (DonorReminder.kt): WorkManager jobs on
     the phone, at most 7 (4 weekly, then 3 monthly; a Friday with an open request is skipped, not
     moved), times from the account's createdAt; only for someone not listed, who never finished
     Become a donor and isn't ruled out by the kept answers (weight no, birth year outside 18 to 60),
     with the switch on (AlertPrefs, on the phone; "Don't remind me" turns it off; sign-out cancels
     the jobs and turns it back on). Each time it reads the person's own userStats from Firestore
     (Source.DEFAULT) to skip a Friday with an open request, so §3 says only that is checked in the
     account. The switch: Profile → ⚙ Settings → Notifications, under "Reminders", shown only to
     people who aren't donors. Labels as in values/ and values-bn/. Re-check whenever the setup
     answers, the reminder or its switch change. -->

### When you use the app
- **Blood requests you post:** the patient's blood group, the blood component and number of units,
  the hospital and its area, how urgent it is, when the blood is needed, an optional condition (such as
  "surgery" or "dengue") and notes. The **contact person's name and phone number**, and optionally the
  patient's name and ward or bed, are kept separately and protected (see section 4).
- **Offers to donate:** your name as shown to others, your blood group, your phone number and an
  optional message, sent to the requester.
- **Your donation history:** date, blood component, hospital name, and whether it was confirmed through
  a request in the app.
- **Your in-app notifications,** the requests you chose to hide, and the people you blocked.
- **Badges:** "Rapid responder", if you offer to donate within 15 minutes of a request being posted.
- **Reports you send** about a request or a person: the reason and an optional note.
- **Counters** that protect against abuse, such as how many open requests you have, and the last
  donor you asked to donate (only you can see it).
- **When you last used the app,** updated at most once every 3 days.
- **Sharing a request:** the app writes a message with the blood group and how many bags are needed,
  the hospital and area, when it's needed, and a link. Neither the message nor the link has anyone's
  name or phone number, and you choose who gets it. To identify the request, the link holds only a
  random code. Browsers don't send the part of the link with the code to LiquidLyf's website (which
  runs on GitHub), and the page the link opens shows nothing about the request. If the person who gets
  it isn't signed in to the app yet, the app keeps the code only on their phone, to open the request
  once they're signed in. The code is deleted once the request is open. Three days after the link was
  tapped, it's no longer used, and it's deleted the first time the app opens after that.

<!-- D31 (the maintainer, 20 Nov 2026 15:56); the Bangla approved (C28 b 16:19, its last sentence
     C29 b 16:47). Checked in A's commit 7dbc91b (20 Nov 2026): the share text is shareText() in
     RequestDetailScreen.kt (detail_share_text, _open, _again: blood group, bags, component, hospital,
     area, needed-by, the link and the instruction; no names, phone numbers or patient details), built
     only for an OPEN request, which every Share place uses. The link is RequestLinks.of(id) =
     https://liquidlyf.github.io/r/#id. The kept ID is the DataStore file "pending_request" (the ID and
     when it was saved): kept on each link tap, taken once when the person is in the app (at once if
     signed in), and dropIfOld() deletes one older than 3 days at each app start (MainActivity).
     Re-check whenever the share text, the link or the kept ID changes. -->

### From your phone
- **Push notifications:** your phone subscribes to notification "topics" named after your area and
  blood group (for example, "Savar, B+"), through Google's Firebase Cloud Messaging. No device token
  from your phone is stored on LiquidLyf's server. You can stop alerts at any time (section 7).
- **App Check:** Google Play services checks that requests come from the genuine LiquidLyf app on a
  real phone. This helps us spot bots and fake apps.
- **Crash reports:** if the app crashes, Firebase Crashlytics receives the technical details: phone
  model, Android version, app version, what the app was doing and a random installation ID. They
  contain no names, phone numbers or blood groups.
- **Daily checks:** about once a day, the app downloads two small files from GitHub: the hospital
  list, and the details of the newest app version, so it can tell you when an update is available.
  When you tap **Check for updates**, the app downloads the new version's details right away too. As
  with any download, GitHub sees your phone's IP address. The app sends nothing else about you or
  your account with these checks. When you tap **Get the update**, the app downloads the new version
  from GitHub too, and GitHub again sees your IP address.

<!-- Daily checks: A32 item 4 = yes and D14 (the maintainer, 17 Nov 2026). Checked in A's code on 17 Nov
     2026, re-checked after A committed it (8907784): one silent daily worker does plain GETs of
     liquidlyf.github.io/data/hospitals.json (every build; only If-None-Match) and
     github.com/liquidlyf/LiquidLyf/releases/latest/download/update.json (the published prod app only),
     on the shared OkHttp client, which adds no headers; the sign-in and App Check tokens go only on the
     Worker's own calls (WorkerClient.kt). The staged-rollout number is a random ID that stays on the
     phone (never backed up or sent). Exact headers (A, 17 Nov 2026): Host, Connection,
     Accept-Encoding: gzip, User-Agent "okhttp/5.5.1" (the library's version, not LiquidLyf's); the
     hospital request adds If-None-Match with GitHub Pages' ETag (the same for every phone). No cookies,
     app version, account or rollout ID. Re-check whenever the daily check changes.
     The in-app update download ("update a", 17 Nov 2026), confirmed by A the same day: the app's own
     OkHttp client (not Android's DownloadManager, which would add the Android version and phone
     model), so the same headers and no IDs; the file comes from the release's download link, which
     redirects to GitHub's file host (release-assets.githubusercontent.com). If that ever changes,
     say so here.
     The manual check (A56, About → "Check for updates", beta.2; C37 = a, 18 Dec 2026), confirmed by A
     on 18 Dec 2026: a tap does the same plain GET of update.json (about 400 bytes) on the same client,
     with the same headers and no IDs; it doesn't refresh the hospital list, which stays daily. -->

<!-- v1.1: add when the features ship.
- **Phone verification with Telegram:** if you choose to verify your number, Telegram shares your
  phone number and Telegram user ID with our bot. We store only "verified: yes". If you're listed
  as a donor, other signed-in users see a "Phone verified" badge.
- **Approximate location:** only if you allow it, only while the app is open, to sort donors and
  requests by distance. We store a rough area (about 5 km), never your exact position, and never show
  it to others. -->

**We don't collect** your contacts, photos, files, exact location, call logs or SMS messages. We never
ask for your national ID (NID).

## 3. Why we use it

| Purpose | Data used |
|---|---|
| Finding donors for a blood request, and alerting them | Blood group, area, availability, rest period, the request |
| Letting a donor and a requester call each other | Phone numbers, only after a donor offers |
| Counting your rest period and reminding you when you can donate again | Gender, birth year, last donation date |
| If you aren't listed as a donor, the app reminds you a few times, in a notification, that you can become a donor if you want | Whether you're listed as a donor, the donor-step answers kept on your phone, and whether you have an open request (only this is checked in your account). The app makes these reminders on your phone, sends no new information to the server, and no separate information about the reminders is kept |
| Running your account and showing the app in your language | Email, sign-in method, language |
| Keeping people safe: stopping scams, fake requests and harassment | Reports, blocks, counters, App Check, flagged words such as payment requests |
| Fixing crashes | Crash reports |

We use your data only for these purposes. Your data is never used for advertising and never sold.

## 4. Who can see what

| Your data | Who can see it |
|---|---|
| Full name | You. Others see only your first name and last initial ("Rahim K.") |
| Email address | Only you |
| Phone number | Only you, **plus** the requester of a request you offered to donate for |
| Blood group and area | Other signed-in users, if you chose to be listed as a donor or when you post or offer on a request |
| Whether you're available to donate, and when you last used the app | Other signed-in users, if you chose to be listed as a donor. Find donors shows only available donors, and shows "Active this week" instead of a date |
| Gender, birth year, weight answer | Only you. Others may see "Eligible now" or "Eligible in N days" |
| Last donation date | Only you. Others see only "Eligible now" or "Eligible in N days" |
| Donation history | You see all of it. Others see only how many times you donated |
| Your badges | Only you |
| A request's blood group, units, hospital, area, urgency and notes | Signed-in users with a verified email |
| A request's contact name and phone, patient name and ward | The requester, and donors whose offer for that request is still active or who donated. A donor loses access when they withdraw the offer or the requester declines it |
| Reports you send | Only the LiquidLyf moderators. The person you report isn't told who reported them |

<!-- Confirmed with session B, 15 Nov 2026 (d6b9d74): a request shows only how many donors were asked
     (askCount), never who. The last donor you asked, and for which request, is kept in your own
     userStats, which only you and moderators can read; it is deleted with your account. -->

**Moderators** are a small number of volunteers chosen by the maintainers. They can see account
details when they need to review a report or help with a support request, and their actions are logged.

**Please share only what's needed.** When you post a request for someone else, add the patient's
name and ward only if the patient or their family agrees.

## 5. Service providers

We use a few services to run LiquidLyf. They process data for us and only on our instructions.

| Provider | What it does for LiquidLyf | Where |
|---|---|---|
| Google Firebase: Authentication, Cloud Firestore, Cloud Messaging, Crashlytics, Remote Config, App Check | Sign-in, the database, notifications, crash reports, app settings, abuse protection | The database is in Mumbai, India. Sign-in, notifications and crash reports may be processed in other countries, including the United States |
| Cloudflare Workers | Sends the request alerts to donors. When your app asks it to, it receives your user ID, the request ID, the donor's user ID for a notification about an offer or an ask, and, like any web server, your IP address. It stores none of them. A maintainer fixing a problem can watch the calls live, with the IP address and its approximate location; that live view isn't saved. To stop abuse, Cloudflare counts each user's calls for 60 seconds, then forgets them. Its technical logs contain no names, phone numbers or user IDs | Cloudflare's worldwide network |
| GitHub | Hosts the app download, this website and the source code. It sees your IP address when you visit, and when the app does its daily checks (section 2) | United States and worldwide |

<!-- Confirmed 13 Nov 2026: the production Firestore database is in asia-south1 (Mumbai).
     Confirmed with session B, 13 Nov 2026 (Worker code at 2616359), re-checked 15 Nov 2026: KV holds the
     Worker's own Google access token (expires within 1 h) and two job cursors (timestamps, and the path
     of the last cleaned request), no personal data; a live `wrangler tail` shows callers' IP and
     approximate location only while a maintainer watches, and isn't saved; rate limiting is a 60-second per-uid counter in
     Cloudflare's Rate Limiting binding (or in memory), never written to storage; the Worker's log lines
     have no uid, names, phone numbers or tokens; automatic invocation logs are off. Re-check whenever
     the Worker changes. Cloudflare's log retention isn't stated on purpose: check its docs before
     adding a number. -->

Their own privacy policies: [Google](https://policies.google.com/privacy) ·
[Firebase](https://firebase.google.com/support/privacy) ·
[Cloudflare](https://www.cloudflare.com/privacypolicy/) ·
[GitHub](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement).

Your data leaves Bangladesh when these services process it. We chose a database location close to
Bangladesh, and each provider protects data in transit and at rest.

We share data with authorities **only** when Bangladeshi law requires it, or to protect someone from
serious harm.

## 6. How long we keep it

| Data | How long |
|---|---|
| Your account and profile | Until you delete your account |
| An open request | Until it is fulfilled, cancelled or expires (one day after the "needed by" time) |
| Closed requests and offers | Visible to the people involved for 90 days. Then all contact details, donors' phone numbers, messages, notes and the reason for closing are deleted. What stays is the short names (such as "Rahim K."), blood group, area, date and outcome |
| Your donation history | Until you delete your account |
| Your past requests and offers, after you delete your account | Kept as history without your name, phone number, notes or messages, so other people's records stay complete ([details](/delete-account)) |
| In-app notifications | 60 days |
| Reports and moderators' action log | 1 year, to prevent repeat abuse |
| Crash reports | 90 days |
| Earlier versions of changed or deleted data | Up to 1 hour, readable only by the project's administrators. We keep no backups |

<!-- Backups, confirmed with session B on 15 Nov 2026 from the production admin API: none. Point-in-time
     recovery is off, there are no backup schedules or backups, and no export has ever run (exports and
     backups need billing, which Spark doesn't have). Firestore keeps earlier versions of changed or
     deleted documents for 1 hour (versionRetentionPeriod), readable only by project admins with a
     read-at-time query. The admin scripts write no files; the Apps Script backup and the Worker's KV
     hold no personal data. Re-check if billing, exports or backups are ever turned on.
     B6 answered 13 Nov 2026 (a): after 90 days closed requests keep short names, blood group, area,
     date and outcome; contact details, donor phones, messages, notes and the closing reason are deleted.
     Confirmed with session B, 15 Nov 2026: the Worker's clean-up job (backend/worker/src/retention.ts)
     is live in production, daily at 09:00 Dhaka (first run 15 Nov 2026 03:00 UTC, outcome ok, nothing
     old enough to remove yet). It handles closed requests after 90 days, inbox items after 60 days,
     reports after 1 year and, since Worker e8bc0d1d (ed89357, deployed 15 Nov 2026 04:27 UTC), the
     moderators' action log (adminLog) after 1 year. Re-check whenever the clean-up job changes. -->


## 7. Your choices and rights

- **See and correct** your profile at any time in the app.
- **Stop being listed as a donor:** Profile → ⚙ Settings → Privacy. Your donor card is removed at once, and you
  stop getting request alerts.
- **Pause alerts:** turn off "Ready to donate" on the Home screen or in Settings, or turn off
  notifications in Android settings.
- **Stop the reminders to become a donor:** tap "Don't remind me" on any reminder, or open Profile → ⚙
  Settings → Notifications and turn off "Reminders to become a donor". Once you finish the donor steps,
  they don't come any more. There are at most 7 in all, within about 4 months of creating your account,
  and then they stop.
- **Withdraw an offer** at any time before you donate. You then no longer see the request's contact
  details. The requester can still see the number you
  shared with that offer until it is deleted, 90 days after the request closes (section 6), and may
  have written it down.
- **Block someone:** you stop seeing their requests, and they can't ask you to donate or offer on
  your requests. If you block them from their offer on your request, that offer is declined too, so
  they stop seeing your request's contact details. Once their donation is recorded, the offer can't
  be declined.
- **Delete your account:** in the app under Profile → ⚙ Settings → Delete your account, or without the app at
  [liquidlyf.github.io/delete-account](/delete-account).
- **Get a copy of your data,** or ask any question about it: email [liquidlyf@gmail.com](mailto:liquidlyf@gmail.com?subject=Privacy) from the email
  address of your account. We reply within 30 days.

Bangladesh's Personal Data Protection Act, 2026 gives you rights to access, correct and erase your data,
to get a copy of it, and to withdraw consent. If you think we have handled your data wrongly, please
tell us first, so we can fix it. You can also complain to the data protection authority set up under
that Act.

<!-- CHECK the rights list and the authority's name against the official text of Act No. 63 of 2026. -->

## 8. Security

- All connections between the app, our services and Google use encryption (HTTPS/TLS).
- Database security rules decide who may read and write each piece of data. They are public in our
  source code, and automated tests check them on every change.
- App Check helps us recognise requests that don't come from the genuine app.
- Moderator access needs a special permission that only maintainers can grant.

<!-- CHECK (Phase 9): App Check runs, but isn't enforced yet: the Worker only logs a missing or invalid
     token (valid tokens in the A16 and A17 production tests, 15 Nov 2026). So section 2 says "spot" and
     this section "recognise". When the Worker and Firestore enforce App Check, they can say "stop"
     and "blocks" (EN and BN). -->

No system is perfect. If a breach puts you at risk, we will tell you in the app and by email, and
inform the authorities when the law requires it. To report a security problem, see our
[security policy](https://github.com/liquidlyf/LiquidLyf/security/policy).

## 9. Age limit

LiquidLyf is only for people aged **18 or older**. We don't knowingly collect data from children. If you
believe a child has an account, email us and we will delete it.

## 10. Changes to this policy

<!-- CHECK (session A, before the first change after launch): the app doesn't yet ask existing users to
     accept a new version (see the same note in terms.md §12). -->

When we change this policy, we update the effective date at the top. For important changes, the app
asks you to read and accept the new version. Earlier versions stay in the website's public history.

## 11. Contact

Email **[liquidlyf@gmail.com](mailto:liquidlyf@gmail.com?subject=Privacy)**, with "Privacy" in the subject. We reply within 30 days, usually much sooner.

**LiquidLyf is not an emergency service.** If someone needs blood urgently, contact the hospital or a
licensed blood bank now, or call 999.
