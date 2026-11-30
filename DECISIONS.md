# Decisions

Dated, newest last. Each says what was decided and why. Ganesh delegated the
first-gate choices on 2026-11-30 ("do yourself"); revisit any of them here.

## 2026-11-30 · A1: project skeleton

- **Package `com.corelearnly.brain`.** Matches the server's domain. Debug
  builds use the suffix `.debug`, so a debug and a release build can sit on
  the phone side by side.
- **minSdk 26 (Android 8.0), compile/target SDK 37.** 26 gives `java.time`
  without desugaring (BRIEF §5), and every phone in use is above it. 37 is
  the only platform installed on this Mac.
- **Toolchain: AGP 9.5.3, Gradle 9.6.0, Kotlin 2.2.10, Compose BOM
  2026.02.01.** These are the versions Android Studio 2026.2 already uses on
  this Mac, so nothing new needs downloading, and AGP 9's built-in Kotlin
  means no separate Kotlin Android plugin.
- **Single Activity, Jetpack Compose, Material 3.** As BRIEF §5 suggests.
- **Secrets come from git-ignored `secrets.properties`** (template:
  `secrets.properties.example`) into `BuildConfig`. Its values were taken
  from `../Website/.env.production.local`. The API base URL defaults to
  `https://brain-api.corelearnly.com` when it is not set.
- **Release signing from git-ignored `keystore.properties`** (`storeFile`,
  `storePassword`, `keyAlias`, `keyPassword`). Without that file, release
  builds are unsigned. The keystore itself is never committed.
- **`make ci`** runs unit tests, lint and a debug build: the single green
  gate for every step. `make run` installs and opens the app on the phone.
- **The colors are named for what they mean** (`BrainColors.Ranked` indigo,
  `Committed` teal, `Guess` amber), so screens can't mix up ranked items and
  commitments (BRIEF §2.3, §2.6).

## 2026-11-30 · Choices for the next steps (decided now, built later)

- **Google sign-in: OAuth in a Custom Tab, with an app deep link**
  (`com.corelearnly.brain://auth-callback`), through `supabase-kt` Auth.
  Why: the same redirect also finishes the email magic link. It needs one
  setting in Supabase (adding that redirect URL), whereas native Credential
  Manager sign-in also needs an Android OAuth client per signing key in
  Google Cloud. Native sign-in can be added later without changing the rest.
- **API client: `openapi-generator` (Gradle plugin), `kotlin` generator,
  `jvm-okhttp4` + `kotlinx_serialization`, in its own `:api` module**,
  generated at build time from `../Server/Sources/API/openapi.yaml`. Only the
  generator config is committed. If 3.1 features in the spec defeat the
  generator, fall back to a thin, tested hand mapping and record why here.
- **Modules: `:app` + `:api`.** Split further only when build times or
  boundaries call for it.

## Plan for the first slice

| Step | What | Done when |
|---|---|---|
| A1 | Skeleton: Compose app, secrets, signing, `make ci`, runs on the phone | ✅ 2026-11-30 |
| A2 | `:api` generated from the spec; OkHttp with the auth interceptor (401 refresh once, 503 retry, never sign out); `Problem` → sentence table (BRIEF §7) with tests | `make ci` green; error table tested |
| A3 | Sign-in: Google (Custom Tab) and magic link, session persisted, sign out; `GET /v1/me` shown | signs in on the phone against the live server |
| A4 | Capture with an outbox: Room + ULID + WorkManager; backoff 500 ms doubling, ±25% jitter, 30 s cap; 400 kept as rejected; 401 pauses; line splitter; share sheet | outbox and splitter tests; a capture from the phone shows on the website |
| A5 | Today, read-only: `GET /v1/plan` drawn in the server's order (big task, week, ranked, commitments with carried rows apart), last response cached | matches the website's Today for the same account |
