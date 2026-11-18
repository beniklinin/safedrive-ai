# SafeDrive AI – Claude Code guide

Hebrew voice assistant for drivers (Android MVP): reads incoming messages aloud, replies only after
explicit voice confirmation, and takes notes. Two developers: Beni and a partner, both using Claude Code.

> Lean setup (2026-11-17/18). Deferred until after the 20.11 notification prototype: docs-reminder
> hook, local pre-commit + Claude security gate, backend skeleton, UI skills. See `docs/DECISIONS.md`.

## Working rules (non-negotiable)

1. **No code without a plan.** Plan in Plan Mode and get Beni's approval before writing any code.
2. **Don't assume.** When something is unclear, ask, one question at a time.
3. **Basic MVP first, no extras.** Nothing beyond `docs/SPEC.md` without explicit approval.
4. **Fixed stack:** Supabase is the database only. The backend is Node.js + TypeScript on Railway.
   The app is Kotlin (Android, Jetpack Compose).
5. **Every stage transition = commit + tests + regression.** Don't move on until all of them pass.
6. **Branches:** `feature/*` → `dev` through a PR → `main` only after tests.
7. **After every significant change, update `CLAUDE.md` and `docs/`** (`PROGRESS.md`, `DECISIONS.md`).

Language: documentation in `docs/` is in Hebrew. `CLAUDE.md`, code comments and commit messages are in English.

## Architecture: three layers

```
Android app  ──HTTPS──▶  Backend (Node + TS, Railway)  ──▶  Supabase (database)
                                                      └──▶  AI providers (STT, LLM, TTS)
```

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
| `.../system/` | Beni | Notification listener, sending replies (RemoteInput), Bluetooth, Drive Mode. |
| `.../ui/` | Beni | Compose screens. |
| `.../voice/` | partner | Speech-to-text, text-to-speech, barge-in. Implements `Voice`. |
| `.../brain/` | partner | Intent detection, dialog engine, reply drafting, notes. Implements `Brain`. |
| `backend/` | partner | Node + TS proxy server on Railway. No code yet (skeleton deferred). |

Don't edit files in the other developer's folders without coordinating.

## Branches

`feature/<name>` → PR to `dev` → PR to `main`.

- Branch every feature off `dev`. Merge into `dev` through a Pull Request once CI is green.
- `dev` → `main` only after the full regression suite passes locally (including emulator tests).
- Never commit directly to `dev` or `main`.

## Tests

| What | Command |
| --- | --- |
| Android unit tests | `./gradlew testDebugUnitTest` |
| Android lint + build | `./gradlew lint assembleDebug` |
| Compose UI tests (emulator/device connected) | `./gradlew connectedAndroidTest` |
| Full regression | `scripts/test-all.ps1` (Windows) / `scripts/test-all.sh` (macOS/Linux) |

The regression scripts exit 2 when no device/emulator is connected (UI tests skipped); that is not
a pass for `dev` → `main`. Backend tests are added when the backend skeleton lands.

CI (`.github/workflows/ci.yml`) runs Android lint + unit tests + debug build, and gitleaks, on every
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
