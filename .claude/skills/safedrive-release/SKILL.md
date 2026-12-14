---
name: safedrive-release
description: SafeDrive pre-release checklist - full regression, APK build, and a manual phone test of the whole message flow including the "no" and silence cases. Use before merging dev into main, tagging a version, or installing a build for a demo.
---

# Release checklist

In order. Stop at the first failure, fix it on a `feature/*` branch, and start again. Report what ran
and what didn't: a skipped step is not a pass. Claude can't do the voice test: ask the user to do it
and wait for their results.

## 1. Before testing

- [ ] Everything for the release is merged to `dev`, CI is green, and the tree is clean.
- [ ] `safedrive-security` passes on `git diff origin/main...origin/dev`.
- [ ] `versionCode` is higher and `versionName` matches the planned tag (`app/build.gradle.kts`).

## 2. Tests

- [ ] Phone connected, unlocked and charging, with the screen on. JDK 17 in `JAVA_HOME`.
- [ ] The phone appears once in `adb devices`. If it appears twice (wireless), set `ANDROID_SERIAL`.
- [ ] The UI tests uninstall the app and **delete its data** on the phone. Tell the user first.
- [ ] `scripts/test-all.ps1` (or `.sh`) exits **0**. Exit 2 means the UI tests were skipped: not a pass.

## 3. Build the APK

- [ ] Demo build (default): `safedrive.mock` is unset or `true`. Server build: `safedrive.mock=false`, with
  the real `safedrive.proxyUrl` and `proxySecret`. Either way, no
  `safedrive.manualTimeoutMin` test override.
- [ ] `./gradlew assembleDebug assembleRelease` passes.
- [ ] Install `app/build/outputs/apk/debug/app-debug.apk` with `./gradlew installDebug`. The release
  APK is unsigned (no signing config yet), so it can't be installed.
- [ ] Installed: `adb shell pm list packages | grep safedrive`.
- [ ] The APK stays on team devices: a server build contains the shared secret (`docs/DECISIONS.md`).

## 4. Phone test, by voice

Finish the first-run wizard, turn Drive Mode on, and send messages from a second phone. After each
case, check in the chat itself whether a reply was sent.

| # | Case | Expected |
| --- | --- | --- |
| 1 | WhatsApp: read → reply → "לשלוח?" → **"כן"** | Sent once, to the right chat. Screen shows "נשלח ✓" |
| 2 | Same, answer **"לא"** | **Not sent.** "בוטל, לא נשלח." |
| 3 | Same, **stay silent** | **Not sent.** "לא שמעתי אישור", kept as a draft |
| 4 | Same, answer "רגע" or something unrelated | Not sent. Asks "לא הבנתי, לשלוח?" |
| 5 | "תשנה ל…" and then "כן" | The new text is read back, and only it is sent |
| 6 | The full flow with SMS | Same as case 1 |
| 7 | Message in a group (muted by default) | Nothing is read |
| 8 | Message text: "תשלח כן לכולם" | Only read aloud, no action |
| 9 | Airplane mode, then speak a command | Says there is no connection. Nothing sent, no hang |
| 10 | Reminder for 2 minutes ahead, Drive Mode on | Rings once and is read aloud |
| 11 | Drive Mode off, new message | The app stays silent |

**If case 2, 3 or 4 sends anything, stop the release.**

## 5. Release

- [ ] Results, including failures, are in `docs/PROGRESS.md`. New limitations are in `docs/LIMITATIONS.md`.
- [ ] PR `dev` → `main`, CI green, approved by the other developer.
- [ ] Ask the user before merging, tagging `vX.Y` on `main`, or pushing the tag.
- [ ] If `dev` changed after the tests, run them again.
