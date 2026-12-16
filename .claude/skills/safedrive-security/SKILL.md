---
name: safedrive-security
description: SafeDrive security checklist to run before opening or updating any pull request - no keys or secrets in code or APK, no message content in logs, "לשלוח?" voice confirmation always required, and the app works on mocks without network. Use before every PR, and when reviewing one.
---

# Security check before a PR

Go through all four parts on the PR's diff (`git diff origin/dev...HEAD`). Report each as pass or
fail with evidence. Any failure blocks the PR. The full rules are in `CLAUDE.md` (Security rules).
Run the commands in Git Bash from the repo root.

## 1. No keys or secrets

- [ ] No secret files tracked (expect no output):
  `git ls-files | grep -E '(^|/)(local\.properties|\.env)$|\.(apk|aab|jks|keystore)$'`
- [ ] No key, token or real secret in the diff, including tests, docs and examples.
- [ ] No provider key in the APK. Build it, then scan (expect no output):

  ```bash
  ./gradlew assembleDebug
  unzip -p app/build/outputs/apk/debug/app-debug.apk | grep -aoE \
    'sk-(ant-|proj-)?[A-Za-z0-9_-]{20,}|AIza[A-Za-z0-9_-]{35}|(OPENAI|ANTHROPIC)_API_KEY|SUPABASE_[A-Z_]+' | cut -c1-8
  ```

- [ ] No new `buildConfigField` that holds a secret. The only allowed one is `PROXY_SECRET`
  (temporary, team devices only). It is in the APK, so never share the APK outside the team.
- [ ] The app calls only our backend, over HTTPS. No cleartext, no disabled certificate checks.

If a secret was ever committed, deleting it is not enough: tell the user, and rotate it.

## 2. Never log message content

- [ ] Read every log line the diff adds (`Log.*`, `println`, `DialogLog`, `console.*`): ids, states
  and lengths only. Never message text, sender, draft, or what the driver said.
- [ ] Exceptions are logged by class name, not `e.message` or a stack trace (they can quote content).
- [ ] Message text isn't written to disk, a database, analytics or a notification. Memory only.
- [ ] `SecurityTest` passes. New code that handles content is covered by a test like
  `logNeverContainsMessageSenderOrDriverWords`.

## 3. "לשלוח?" is always required

- [ ] `grep -rn 'sendReply(' app/src/main` shows one real call, in `DialogEngine.confirmDraft`. The
  rest are the contract, the implementation, the mock and comments.
- [ ] That call is reached only through `LocalCommands.sendDecision` returning `Send`. Never an LLM,
  a button or a timeout.
- [ ] "לא", "לא לשלוח", hesitation, unknown words and silence never send. If the rule or its word
  lists changed, there are new tests in `LocalCommandsTest` and `DialogEngineTest`.
- [ ] Incoming text is only data: it triggers no action, and goes to the LLM clearly delimited.
- [ ] `DebugReplyActivity` (sends without voice) stays in `app/src/debug/`.

## 4. Works on mocks, without network

Demo mode (`BuildConfig.MOCK_AI`) is the default build: `mock/MockAiClient` replaces the server.
`safedrive.mock=false` brings the server client back.

- [ ] The default is still `true`, and a demo build has a blank `PROXY_URL` and `PROXY_SECRET`
  (`MockAiClientTest`). Both modes compile: `./gradlew compileDebugKotlin -Psafedrive.mock=false`.
- [ ] `MockAiClient` uses no network and no logging, and drafts only the driver's words or the fixed line.
- [ ] Tests need no network, key or real server:
  `./gradlew testDebugUnitTest` and `cd backend && npm run lint && npm test`.
  Don't run `test:live` or `eval`: they cost money.
- [ ] Mocks still implement the whole contract, log no content and send nothing real.
- [ ] If the diff touches AI calls or the dialog: with `safedrive.mock=false` and the proxy unreachable, the app doesn't hang or
  crash, says there is no connection, and still asks "לשלוח?" before any send
  (`offlineDraftUsesDriverWordsButStillNeedsConfirmation`, `offlineUtteranceIsSavedAsNote`).
