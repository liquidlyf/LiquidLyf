# Beta checklist

The beta runs for 1–2 weeks before v1.0, with 15–20 real people in Jashore and Dhaka (D5). Testers get
**betas** (`v1.0.0-beta.1`, `v1.0.0-beta.2`, …) with the **same app ID and signing key** as v1.0, so
they update straight into v1.0 and keep their accounts. Betas are published as **normal** GitHub
releases, not pre-releases (A52, 3 Dec 2026): `releases/latest`, which the app's update check and the
download links use, skips pre-releases. The release's name still says beta.

Copy this into a GitHub issue and tick it there ([how](README.md)).

## Before the first beta

- [ ] 👤 The release identity is done: the signing key, its fingerprints in Firebase, and the
      `production-android` environment ([launch checklist, step 1](launch-checklist.md#1-release-identity)).
      Never give testers a build signed with any other key.
- [ ] The release notes are committed **before the tag**, as `docs/release-notes/<tag>.md`, in English
      and Bangla, with the Bangla meaning-checked and reviewed ([how](../release-notes/README.md)).
- [ ] A `v1.0.0-beta.N` tag (`v1.0.0-beta.1`, spelled exactly like its notes file) makes a **draft**
      release with `LiquidLyf.apk`, `SHA256SUMS.txt`, `update.json` and a build attestation, and CI's
      fingerprint check passes. The draft shows the notes file, not the "Release notes to come"
      placeholder.
- [ ] A maintainer installs the draft's APK on a real phone, checks sign-in and notifications, then
      publishes it as a **normal release** (not a pre-release).
- [ ] `https://liquidlyf.github.io/.well-known/assetlinks.json` is live with the release key's
      fingerprint (a website build after the key exists), so request links open in the app.
- [ ] The beta districts' hospitals are in the app's built-in hospital list.
- [ ] 👤 1–2 moderators are ready: `setAdmin.mjs` gives them the `admin` claim
      ([admin scripts](../../backend/admin-scripts/README.md)). After signing out and in, their Settings
      shows "Moderation" and their phone gets new-report alerts.
- [ ] Feedback channels are ready: a feedback form, a WhatsApp group for testers, and the
      [GitHub issue forms](../../.github/ISSUE_TEMPLATE/).
- [ ] Testers are found: 15–20 real users in Jashore and Dhaka, from the university, blood-donor clubs
      and family.
- [ ] Every tester is told:
  - it's a test, and the app may change;
  - **never pay for blood**, and report anyone who asks for money;
  - **LiquidLyf is not an emergency service**: in an emergency, contact the hospital or a blood bank,
    or call 999.

## Giving testers the app

- The website still says "Coming soon" until v1.0, so send testers
  `https://github.com/liquidlyf/LiquidLyf/releases/latest`, which always shows the newest beta, or
  the direct file link `https://github.com/liquidlyf/LiquidLyf/releases/latest/download/LiquidLyf.apk`.
- Obtainium finds the beta without **Include prereleases**, because it's a normal release.
- Anyone who had a debug-signed test build must **uninstall it once** before installing the
  release-signed beta: Android won't update an app signed with a different key. Only data on the
  phone is lost; the account and its data come back after sign-in.
- The install steps are the same as the download page's guide (`docs/website-drafts/en/download.md`
  and `bn/download.md`), which goes on the website only at v1.0. Send testers its text, or walk them
  through it.

## While the beta runs

- [ ] **Every day:**
  - free quotas: Firestore reads and writes, Worker requests, App Check calls
    ([limits](operations.md#the-free-quotas));
  - the reports queue (Settings → Moderation);
  - crash reports;
  - the testers' group and the feedback form.
- [ ] **Fix with a new beta** (`-beta.2`, …), each with its own notes file. The `versionCode`
      comes from the tag, so each beta's is higher than the last. Android can't install a lower
      version, so there is no rollback: fix forward.
- [ ] **App Check:** switch it to **enforce** once its metrics show that almost all requests come
      from the real app.

## Ready for v1.0 when

- [ ] A week of beta use stays under **70% of every free quota**.
- [ ] No crashes during a 2-day test with 3–5 people.
- [ ] At least **one real donation** was completed through the app in a beta district.
- [ ] Every bug that blocks a request, an offer or a donation is fixed, and the fixes were tested in
      a beta.

Then go on with the [launch checklist](launch-checklist.md).
