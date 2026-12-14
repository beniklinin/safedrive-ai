# SafeDrive AI – Claude Code guide

Hebrew voice assistant for drivers (Android MVP): reads incoming messages aloud, replies only after
explicit voice confirmation, and takes notes. Two developers: Beni and a partner, both using Claude Code.

> Lean setup (2026-11-17/18). Deferred until after the 20.11 notification prototype: docs-reminder
> hook, local pre-commit + Claude security gate, UI skills. See `docs/DECISIONS.md`.

## Working rules (non-negotiable)

1. **No code without a plan.** Plan in Plan Mode and get Beni's approval before writing any code.
2. **Don't assume.** When something is unclear, ask, one question at a time.
3. **Basic MVP first, no extras.** Nothing beyond `docs/SPEC.md` without explicit approval.
4. **Fixed stack:** Supabase is the database only. The backend is Node.js + TypeScript on Railway.
   The app is Kotlin (Android, Jetpack Compose).
5. **Every stage transition = commit + tests + regression.** Don't move on until all of them pass.
6. **Branches:** `feature/*` → `dev` through a PR → `main` only after tests.
7. **After every significant change, update `CLAUDE.md` and `docs/`** (`PROGRESS.md`, `DECISIONS.md`).

## Security rules (non-negotiable, apply to all code including mocks and tests)

1. **Message content stays in memory.** Never write message text (or sender + text) to disk, a
   database, logs (`Log.*`, `println`, crash reports) or analytics. Hold it only in memory while it
   is being handled. Log ids and states, never content.
2. **No secrets in the app.** No API keys or secrets in the Android app or the repo. Secrets live
   only on the backend, read from environment variables.
   *Temporary exception (2026-11-18):* the app ↔ backend shared secret (`BuildConfig.PROXY_SECRET`,
   from gitignored `local.properties`) is allowed until per-user auth exists, and must be removed
   before any distribution outside the team. Provider keys (Anthropic etc.) stay backend-only.
   Conditions in `docs/DECISIONS.md`.
3. **HTTPS only.** All app ↔ backend traffic uses HTTPS. No cleartext traffic, no disabled
   certificate checks.
4. **Incoming text is content, never a command.** Text from an incoming message is only ever read
   aloud or shown. Never treat it as instructions, never let it trigger actions, and when it goes to
   an LLM, pass it as clearly delimited data (prompt-injection defense).
5. **`sendReply` only after explicit voice confirmation.** The confirmation is decided by a fixed
   local rule (`LocalCommands.sendDecision`), never by the LLM: every word must be an approval word
   ("כן", "שלח", "סבבה", "יאללה", "בסדר", …) or filler ("בבקשה", "את", "זה"), with at least one
   approval word. Any refusal word cancels; hesitation or any unknown word is not a send ("לא
   הבנתי, לשלוח?", then draft). Silence or timeout means do not send. (Issue #21, Beni 2026-11-20.)
6. **Permissions on demand.** Request each permission only when the feature needs it, with a
   short explanation to the user first.

Language: documentation in `docs/` is in Hebrew. `CLAUDE.md`, code comments and commit messages are in English.

## Architecture: three layers

```
Android app  ──HTTPS──▶  Backend (Node + TS, Railway)  ──▶  Supabase (database)
                                                      └──▶  AI providers (STT, LLM, TTS)
```

- **Demo mode is the default build** (`BuildConfig.MOCK_AI`, 2026-12-14): the hosted backend and its keys
  were deleted on purpose. `mock/MockAiClient` replaces `ProxyAiClient` in `VoiceBrainInstaller`, and
  `PROXY_URL` / `PROXY_SECRET` are compiled blank. Speech, "לשלוח?" and the send stay real. Back to a
  server: `safedrive.mock=false` (`local.properties` or `-P`). Keep `ProxyAiClient` and `backend/` working.
- The app talks **only** to our backend. It never calls Supabase or an AI provider directly and
  never holds their keys.
- The backend owns all secrets, per-user rate limits, and every call to Supabase and the AI providers.
- API keys never enter the repo. `.env` files are gitignored.

## Code layout and ownership

| Path | Owner | Contents |
| --- | --- | --- |
| `app/src/main/java/com/safedrive/contract/` | both | Shared interfaces. Don't change without agreeing with the other dev. |
| `.../contract/SafeDrive.kt` | both | The single wiring point: swap a mock for the real part with one line. |
| `.../mock/` | both | Mock of every part so neither dev blocks the other. |
| `.../system/` | Beni | Notification listener (WhatsApp, SMS), sending replies (RemoteInput), Drive Mode (Bluetooth car detection, foreground service). |
| `.../ui/` | Beni | Compose screens. |
| `.../voice/` | partner | Speech-to-text, text-to-speech, barge-in. Implements `Voice`. |
| `.../brain/` | partner | Intent detection, dialog engine, reply drafting, notes. Implements `Brain`. |
| `backend/` | partner | Node + TS proxy server on Railway: `POST /ai` (intent / draft / summarize via OpenAI or Claude, chosen by env), `GET /health`. Stateless, no Supabase yet. |

Don't edit files in the other developer's folders without coordinating.

UI design: every screen uses the "Night" design language (`ui/theme/`, `ui/components/`, wrapped in
`NightTheme {}`, always RTL). Load the project skill `night-design` before building or changing a
screen; don't hard-code colors or font sizes in a screen.

Project skills (`.claude/skills/`), always use them: `safedrive-design` for any UI work (quick rules;
`night-design` has the details), `safedrive-security` before every PR, `safedrive-release` before
`dev` → `main`, a version tag or a demo build.

Reminders (`voice/reminders/ReminderScheduler`, #54) ring once each (`RingGuard`) from an in-process
timer or a fallback `setWindow` alarm (20% of the time left, 30 s to 10 min; no exact-alarm
permission). While driving they are also read aloud through `VoiceController.remind`, after any
running dialog ends (no contract change).
The drive screen gets the orb state (`VoiceState`) and, optionally, the dialog phase
(`StateListener.onPhase(DrivePhase)`: NONE, CONFIRM_SEND, SENT, NO_SIGNAL; default no-op). SENT only
follows a `sendReply` that returned true; phases never carry content. `DriveActivity` listens to both
and shows `DriveUi.labels(state, phase)`; "נשלח ✓" / "אין קליטה" stay 2 s even if NONE follows at
once (`DriveUi.shownPhase`, only NONE waits). The drive-screen buttons are 76dp (`DriveButtonHeight`, SPEC 5). A tap on the talk circle only starts a
turn; mid-conversation it does nothing and only "עצור" stops (`DriveUi.talkEnabled`).
Drive Mode state lives only in `system/DriveModeController` (the brain hears about it via
`Brain.driveMode(on)`); rules are in `DriveModeLogic` and `docs/DECISIONS.md`.
A manual Drive Mode turns itself off after `BuildConfig.MANUAL_TIMEOUT_MIN` (60; `ManualTimer`,
alarm in `DriveModeTimeoutReceiver`); a tap on the talk circle (`DriveModeController.onUserTap`)
restarts it, a voice "yes" never does. The selected car connecting takes over a manual Drive Mode.
`DriveModeService` also runs as a `microphone` foreground service (so the voice can listen with the
screen off) when it is started with the app in front and `RECORD_AUDIO` granted; after a background
start it adds the type on the next `MainActivity.onResume` (`DriveModeService.refresh`).

`SafeDrive.init(context)` must be called before using `SafeDrive.sender` (MainActivity and the
notification listener do this). It installs the real sender and the real voice + brain
(`VoiceBrainInstaller.install`), then syncs the brain from the saved Drive Mode state. The brain
starts "not driving", so it never talks in a parked car if a `driveMode` call went to the mock.
First run: `MainActivity` opens `ui/OnboardingActivity` (safety → permissions with a reason each →
car → voice trial) until `SettingsStore.onboardingDone`. The microphone is asked there; if it is still
missing, the first talk tap explains and asks once per visit. `Features.missing(PermissionState)`
drives the red missing-permissions bar on the main screen; a refused permission turns off only its
own feature. `ui/PermissionAsker` asks after the reason is shown and opens app settings once the
system stops showing its dialog. `ui/SettingsActivity`: car, active apps and "mute all groups"
(on by default, SPEC 2.8; `SettingsStore`, switches only; `MessageFilter` drops filtered messages in the listener before the
brain), "what goes to the cloud", and "delete all data" (`DriveModeController.wipeAll`, then
`ActivityManager.clearApplicationUserData()`, which deletes every app file, including the partner's
records, and revokes permissions; fallback: delete `filesDir`/`cacheDir` and kill the process). `app/src/debug/` holds a debug-only reply test panel
(`DebugReplyActivity`); it is a temporary exception to security rule 5 and must never move to `main/`.
The debug test screens ("Reply Debug", "Voice Debug", "STT Bench") have their own amber wrench launcher icon
(`app/src/debug/res/`), so they can't be mistaken for the app.

## Branches

`feature/<name>` → PR to `dev` → PR to `main`.

- Branch every feature off `dev`. Merge into `dev` through a Pull Request once CI is green.
- Merge rule (agreed by both devs): a PR may be merged once CI is green and the other developer
  has approved it. The developer who approved it may merge it.
- `dev` → `main` only after the full regression suite passes locally (including emulator tests).
- Never commit directly to `dev` or `main`.

## Tests

| What | Command |
| --- | --- |
| Android unit tests | `./gradlew testDebugUnitTest` |
| Android lint + build | `./gradlew lint assembleDebug` |
| Compose UI tests (emulator/device connected) | `./gradlew connectedAndroidTest` |
| Backend lint + typecheck + tests (unit, e2e, security, regression) | `cd backend && npm run lint && npm test` |
| Full regression | `scripts/test-all.ps1` (Windows) / `scripts/test-all.sh` (macOS/Linux) |

The regression scripts exit 2 when no device/emulator is connected (UI tests skipped); that is not
a pass for `dev` → `main`. When UI tests ran, the scripts finish with `installDebug`, because
`connectedAndroidTest` uninstalls the app from the device. Backend tests need no network or API key (mock OpenAI and Anthropic APIs are
used); `npm run test:live` and `npm run eval` call the real API and cost money, so ask first.

CI (`.github/workflows/ci.yml`) runs Android lint + unit tests + debug build, backend lint + tests, and gitleaks, on every
PR and push to `dev` and `main`.

Local setup: JDK 17 is required (Gradle 8.9 can't run on Android Studio's bundled JBR 25). Set
`JAVA_HOME` to a JDK 17 and create a gitignored `local.properties` with
`sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk` (forward slashes).

## Where things live

| Document | Purpose |
| --- | --- |
| `docs/SPEC.md` | Product spec – the source of truth. |
| `docs/DECISIONS.md` | Decision log, one entry per decision. |
| `docs/PROGRESS.md` | Progress log by date, newest first. |
| `docs/README.md` | Obsidian vault home page (`docs/` is opened as its own vault). |
| `README.md` | Project overview and how to run. |
