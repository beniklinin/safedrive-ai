# SafeDrive AI – Claude Code guide

Hebrew voice assistant for drivers (Android MVP): reads incoming messages aloud, replies only after
explicit voice confirmation, and takes notes. Two developers: Beni and a partner, both using Claude Code.

> Setup in progress (branch `feature/setup`). Some paths below (`docs/`, `backend/`, hooks, CI,
> test scripts) are created in later setup stages; this file is updated as each stage lands.

## Working rules (non-negotiable)

1. **One question at a time.** Work in Plan Mode: plan first, get approval, then execute.
2. **Don't guess.** If a requirement, API or decision is unclear or missing, stop and ask
   instead of inventing an answer.
3. **MVP only, per the spec.** No features or extras beyond `docs/SPEC.md` without explicit approval.
4. **Fixed stack:** Supabase is the database only, the backend is a separate Node.js + TypeScript
   server on Railway, and the app is native Android (Kotlin + Jetpack Compose). Don't change the
   stack without approval.
5. **Every stage ends with tests passing and a commit pushed to GitHub.** Don't move to the next
   stage until all tests pass.
6. **Every feature is built off `dev`** and reaches `main` only after full regression tests.
7. **At the end of every stage, update the docs** (`docs/PROGRESS.md`, `docs/DECISIONS.md`) and this file.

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
| `backend/` | partner | Node + TS proxy server on Railway. |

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
| Backend | `cd backend && npm run lint && npm run typecheck && npm test` |
| Full regression | `scripts/test-all.ps1` (Windows) / `scripts/test-all.sh` (macOS/Linux) |

CI (GitHub Actions) runs Android lint/unit/build, backend lint/typecheck/test, and gitleaks on every
PR and push to `dev` and `main`.

## Where things live

| Document | Purpose |
| --- | --- |
| `docs/SPEC.md` | Product spec – the source of truth. |
| `docs/DECISIONS.md` | Decision log, one entry per decision. |
| `docs/PROGRESS.md` | Progress log by date, newest first. |
| `docs/README.md` | Obsidian vault home page (`docs/` is opened as its own vault). |
| `README.md` | Project overview and how to run. |
