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

## 2026-11-30 · A2: core (API client, auth, outboxes, cache)

- **Kotlin 2.4.21** (was 2.2.10): supabase-kt 3.9 is built with it. Declaring
  the Kotlin JVM plugin in the root build raises AGP's built-in Kotlin to the
  same version. **compileSdk 37.1**: Compose BOM 2026.11.01 requires it.
- **API client generated into `:api`** (openapi-generator 7.14, `kotlin`,
  `jvm-retrofit2`, kotlinx.serialization, coroutines) from a vendored copy of
  the spec, `api/spec/openapi.yaml`. `make spec-sync` copies it from
  `../Server`; `make spec-check` says when it is behind. A copy, not a path
  into `../Server`, so a server change never breaks this build unannounced.
  `uuid` maps to `String`, `number` to `Double`; the generator's own
  `ApiClient` is skipped (the app builds Retrofit itself).
- **One JSON config** with `explicitNulls = false`: a field the user didn't
  change is never sent, so no accidental corrections (BRIEF §2.4). Tested.
- **401 → refresh once (OkHttp Authenticator) → second 401 signs out. 503 and
  network errors never sign out.** Tested against MockWebServer.
- **A small query layer** instead of a library: keyed reads with
  stale-while-revalidate, invalidation by name (the website's react-query
  keys), retry with backoff on retryable errors, and a disk copy of the main
  reads so the app opens offline with its last data (BRIEF §4.13).
- **Outboxes ported from the website** (`outbox/outbox.ts`): one generic
  engine, three payloads (capture, comment, planning), one Room table keyed by
  `kind`. In-process sending while the app is open; a unique WorkManager job
  (network required, exponential retry) sends with the app closed. Planned
  quick-adds wait in a Room table until Brain has made the item, then send
  `plannedDay`/`plannedWeek` through the planning outbox, never `dueAt`.
- **No DI framework**: one `AppContainer` per process.

## 2026-11-30 · A3: shell, sign-in, Today, item sheet, capture

- **Navigation: bottom bar Today · Week · Inbox · More, plus a "Capture"
  FAB** on every screen. This is the website's mobile layout. Capture is
  always one tap away (BRIEF §4.2). "More" is a sheet with the website's
  groups (Plan, Look back, Decide, Captured) and Settings. The Inbox badge
  counts unsent captures plus suggested links. The More badge is
  `plan.archived.weekTasks + missed`, with no extra request.
- **Sheets, not pages, for the item editor, capture, chooser, Plan
  tomorrow and Plan next week**. These are the website's dialogs; on a
  phone a bottom sheet keeps the place in the list underneath.
- **Toasts are Material snackbars**, with Undo where the website has it.
  A failed write shows the error code's sentence (BRIEF §7) and falls back
  to the server's message.
- **The meaning colours are only the website's tokens**: teal (scheduled),
  indigo (ranked), dashed amber (Brain's guess or proposal). Material's
  colour scheme is mapped onto them; dynamic colour is off on purpose,
  because the colours carry meaning.
- **A carried commitment row is marked on its `originalDay`**. That logic
  lives in a pure function (`occurrenceRequest`) and is unit-tested,
  because the brief calls it the easiest thing to get wrong.
- **Shared text is always one capture**, with `source: share`. Typed text
  can be split one capture per line. The unsent draft is kept on the
  device.
- **Brain's question on Today hides on this device only** (it stays in
  the Inbox). The website hides each question separately; one switch was
  simpler here and is undone from Settings.

## 2026-11-30 · A4–A7: the remaining screens

Built in parallel, one step per group, each in its own worktree, then
merged onto A3.

- **A4, Week and Month.** The Month grid shows commitments as thin teal
  bars, not names: a cell on a phone is too narrow for text, and the
  website does the same at narrow widths. Names are in the day sheet. The
  month's goals band, which sits above the grid on the website, is left out
  for now.
- **A5, Goals, Commitments, Review.** Review has a Quarter option, as on the
  website; it fits within 92 days. Hit rate comes from the server's
  `hitRate`, never worked out here.
- **A6, Inbox, Ideas, All items, Archive, Journal.** The filters are chips in
  a scrolling row. The journal pages back 90 days at a time.
- **A7, Settings, timers, reminders.**
  - A running timer is an ongoing notification with a countdown
    chronometer.
  - An exact alarm at its end posts "time's up". If exact alarms aren't
    allowed, it uses an inexact one.
  - Reminders are built from `/occurrences` for the next 7 days, in the
    user's timezone, and scheduled as alarms.
  - Those alarms are rebuilt every day by WorkManager, and after a reboot.
  - A small copy of the reminder settings lives in SharedPreferences, so a
    receiver woken from cold can trust it before DataStore has loaded.
  - The notification permission is asked for the first time a timer runs
    or reminders are turned on.

## 2026-11-30 · A8: the website's icon, a softer palette

- **Launcher icon: the website's mark** (`Website/public/favicon.svg`): two
  linked rings on ink (#1C1B22). It is redrawn as an adaptive vector, so it
  stays sharp and works as a themed (monochrome) icon. The sign-in screen
  uses the same mark.
- **The app's colours are calmer than the website's** (Ganesh: the website's
  colours are fine on a screen, too harsh on the phone).
  - The three meanings stay the same: teal is scheduled, indigo is ranked,
    dashed amber is Brain's guess.
  - Accents are less saturated.
  - Surfaces are off-white, not pure white, in light mode. In dark mode they
    are dark grey, not near-black.
  - Text is softened ink, not full black or white.
  - The Capture button is a tonal button (soft indigo), not a solid fill.
  - The window background matches, so there's no white flash at launch.

## 2026-11-30 · Phase 2 design, agreed with Ganesh

Ganesh asked for phase 2 to start once phase 1 was on his phone. These
choices are his (asked and answered), not mine.

- **Talk to add, in three places**: a mic in the capture sheet, a Quick
  Settings tile, and a launcher shortcut. The widgets' quick-add also has
  a mic.
- **Voice is "clean up, then review"**:
  - Speech becomes text on the phone (Android's on-device recognizer;
    offline where the phone supports it).
  - The text is then tidied: filler words dropped, punctuation added, and
    a spoken list split one task per line.
  - Tidying uses Gemini Nano through ML Kit's on-device Prompt API where
    the phone has it, and simple rules otherwise. The model may only tidy:
    it keeps the speaker's words and language ("kal" stays "kal"), never
    translates, and never adds meaning.
  - A model result whose words aren't the speaker's is thrown away for the
    rules' result.
  - The phone never sets type, size or due date (BRIEF §2.2). The user sees
    and can edit the text before it is captured, with `source: voice`.
- **Widgets** (Jetpack Glance), every one with a "Done" section for what
  was ticked:
  1. **This week**: Planned for today, the rest of the week with its age,
     and the week's done tasks. Its "+" opens a quick-add pop-up (text,
     day, mic). The day picked is `plannedDay`, never `dueAt`.
  2. **Habits**: each habit with today's tick box and a row of dots for
     this month's days.
  3. **Rituals & payments**: owed (carried, marked on `originalDay`)
     first, then this month's upcoming ones by date, then done.
  - Ticking from a widget is a plain request: it needs the network and
    says so when offline (BRIEF §4.13, no general offline sync).
  - Widgets refresh when the app changes data, and otherwise every 30
    minutes.

## 2026-11-30 · P3+P4: widgets and the quick-add pop-up

- **Glance widgets: This week, Habits, Rituals & payments.** Each shows its
  cached data at once and then refreshes. Ticks are plain requests, never
  queued. A failed tick is put back, and the widget says what went wrong.
- **Text in the quick-add pop-up is split one capture per line**, each
  planned to the chosen day. A planned entry follows one capture, so a
  spoken list sent as a single capture would leave most of it unplanned.
- **A moved ritual or payment counts as upcoming on its new date.** It is
  still marked on the day it fell on.
- **Refresh**: while any widget is placed, the plan, items, commitments
  and this month's occurrences are watched. Changes are redrawn after
  800 ms. There is also a 30-minute job and an alarm at the user's
  midnight. The cost is a few background refetches while a widget is on
  the home screen.

## 2026-12-01 · Fix: the app kept signing out; bigger widget text

- **Signing out was too eager.** Three causes, all fixed:
  1. On a cold start (widgets, reminder sync, background sending), requests
     went out before Supabase had loaded the saved session. They carried
     no token, got 401, and the refresh that followed found no session.
     **Every request now waits for the session to load** (`awaitInitialization`).
  2. When a token expired, several requests got 401 at once and each
     refreshed. Supabase rotates refresh tokens, so the second refresh
     spent a used token and ended the session. **Refreshes now run one at
     a time.** A request whose token another request already replaced just
     retries with the new one.
  3. Any failed refresh signed out, even a network failure. **Now only
     Supabase refusing the refresh token (`AuthRestException`) signs out.**
     A network failure, a request sent without a token, or a second 401
     after a fresh token just fails the call.
  - This narrows BRIEF §3's "if that fails, sign out" to "if Supabase says
    the session is over". It is tested against MockWebServer.
  - A 401 that paused the outboxes is resumed whenever the app comes to
    the foreground signed in.
- **Widget text is a step larger** (rows 17sp, secondary lines 14sp,
  headings 18sp), with bigger tick boxes, buttons and habit dots, and more
  room between rows. The habit dots still wrap to the widget's width.

## 2026-12-01 · Rituals & payments widget: Today, then This month

At Ganesh's request:
- **Today:** today's unresolved items, payments first, then rituals.
- **This month:** missed ones first (carried, "4 days late", marked on
  their `originalDay`), then the rest of the month's payments by date,
  then rituals by date. Each row says "Payment" or "Ritual".
- **Done:** a small Done section stays at the bottom, so ticked ones still
  "go to done" as asked when the widgets were designed.
- Within a kind, the order is the server's. The widget only groups by kind;
  it never re-ranks.
