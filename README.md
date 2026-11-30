# Brain for Android

The native Android client for Brain (Kotlin, Jetpack Compose, Material 3).
It does what the website does, against the same server and the same data.
`BRIEF.md` says what to build and why; `DECISIONS.md` records every choice.

## Build and run on a phone

One-time setup:

1. Android Studio (for the SDK and JDK), with **Android SDK Command-line Tools**.
2. In `~/.zshrc`:
   ```bash
   export ANDROID_HOME=$HOME/Library/Android/sdk
   export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
   ```
3. `cp secrets.properties.example secrets.properties` and fill it in with
   the values from `../Website/.env.production.local`. The file is
   git-ignored.
4. On the phone, turn on Developer options and USB debugging, then connect
   it. `adb devices` should list it as `device`.

Then:

| Command | What it does |
|---|---|
| `make run` | Builds the debug app, installs it on the phone, opens it |
| `make ci` | Unit tests, lint and a debug build: the gate for every step |
| `make test` | Unit tests only |
| `make release` | A signed release APK (needs `keystore.properties`); install with `adb install -r app/build/outputs/apk/release/app-release.apk` |
| `make spec-sync` | Copies the server's `openapi.yaml` in; the next build regenerates the client |
| `make spec-check` | Says whether the copy is behind the server's |

The debug app is `com.corelearnly.brain.debug`, so it can sit next to a
release build.

## Sign-in

Google (in a Custom Tab) and email magic links both come back to
`com.corelearnly.brain://auth-callback`. That URL must be in the Supabase
project's redirect URLs. Open the magic link on the phone.

## Layout

| Path | What |
|---|---|
| `api/` | The API client, generated from `api/spec/openapi.yaml` (never edited by hand) |
| `app/.../core` | Network (bearer token, one refresh on 401), errors, ULIDs, the query cache |
| `app/.../auth` | Supabase sign-in |
| `app/.../outbox` | Capture, comment and planning outboxes (Room + WorkManager) |
| `app/.../data` | `Repo` (every read and write), device-only prefs, timers |
| `app/.../domain` | Pure rules ported from the website: days, ISO weeks, periods, labels, error sentences |
| `app/.../feature/*` | One package per screen |
| `app/.../ui` | Theme, shared components, the shell |

## Release signing

Create a keystore once (never commit it), then a git-ignored
`keystore.properties` next to this file:

```properties
storeFile=/absolute/path/to/brain-release.jks
storePassword=…
keyAlias=brain
keyPassword=…
```

```bash
keytool -genkeypair -v -keystore ~/keys/brain-release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias brain
```
