# Brain for Android: the brief

Written 2026-11-30, from the Server at `brain-server:46ef8a1` (Brain 0.12.0)
and the Website at W8 (`dcc043a`). If this file and the code disagree, the
code is right: re-read the sources named here and fix this file.

**Goal of phase 1:** a native Android app that does everything the website
does, against the same live server, with the same data. **Phase 2** adds
what only a phone can do (voice, widget, quick-capture tile, …). Phase 2
does not start until phase 1 is at parity and in daily use.

---

## 1. What Brain is, in one screen

You dump anything into it ("pay rent 22k on the 4th", "after updating the
resume apply to 5 jobs", "idea: …"). The server turns each capture into an
item, reads its type, size, due date and category, links what depends on
what, and ranks what is left. The app shows:

- **Today**: one big task (Brain proposes, you confirm or swap), your
  **commitments** (habits, rituals, payments, time blocks: scheduled by you,
  never ranked), what you **planned** for today and this week, and Brain's
  **ranked** list.
- Everything else (goals, review, journal, ideas, archive) supports that.

The four repos:

| Repo | Role | Path |
|---|---|---|
| Brain | Swift package. Understands a capture, ranks the graph. No I/O. | `../Brain` |
| Server | HTTP API, Postgres, auth. Links Brain. | `../Server` |
| Website | React PWA. The reference client for this app. | `../Website` |
| **Android** | This app. | here |

Build order is always **BRAIN → SERVER → WEB/ANDROID**. Android never gets a
feature the server doesn't have, and never works around one it lacks.

---

## 2. Rules (the same ones every client follows)

1. **The spec is the contract.** `../Server/Sources/API/openapi.yaml`.
   Never guess an endpoint, field, status or error code; read the spec,
   and when it is unclear read the handler (`../Server/Sources/App/`).
   Generate the API client from the spec; never hand-write the models.
2. **The client never ranks, scores, classifies or schedules.** It draws
   what the server returns, in the server's order. No re-sorting a ranked
   list, no computing a commitment's days, no computing a week task's age,
   no deciding something is "archived" or "missed". (The website keeps a
   small port of Brain's rules **only inside its mock server**; the screens
   never use it.)
3. **Who decided a value is always visible.** Every classified field has
   `decidedBy`: `t0`/`t1`/`t2` are Brain's guesses (show as a guess: dashed,
   amber, lighter), `user` and `t3` are yours (plain, solid). A model's
   size guess (`t1`, `t2`) says "guess" in words.
4. **Changing a classified field is a correction** and Brain learns from it.
   So never send a field the user didn't change, and never set one "for"
   the user. Planning (`plannedWeek`, `plannedDay`) is NOT a correction;
   `dueAt` IS one. Never write `dueAt` to mean "I plan to do it then".
5. **A capture is never lost.** It is stored on the device first, then
   sent; it leaves the device only when the server answers 200/201.
6. **Commitments and ranked items never look like one list.** Commitments:
   teal, checkboxes. Ranked: indigo, numbered. Planned (week tasks): teal,
   scheduled, unnumbered.
7. **Counts are things, never money.** Nothing adds up amounts. A note like
   "22k" on a payment is just text.
8. **No secrets in the repo.** The Supabase URL and publishable key are
   public by design but still live in a local, git-ignored properties file
   (see §5), never in source.
9. **Plan first, small reviewable steps, stop at the gate**, write every
   real decision in `DECISIONS.md` (dated, with the why), and commit or
   deploy only when Ganesh says so. Commits as `GaneshPatil22`, prefix
   `A<n>:` (A1, A2, …).

---

## 3. The server

- **Base URL:** `https://brain-api.corelearnly.com` (the API host). The
  same API also answers at `https://brain.corelearnly.com/v1/…` (the
  website's origin). A native app has no CORS problem, so use the API host.
- **Auth:** every request needs `Authorization: Bearer <Supabase access
  token>`.
  - 401: the token is missing or bad. Refresh it once; if that fails, sign
    the user out.
  - **503 never signs out.** It means the server can't reach Supabase's keys
    for a moment: retry.
- **Errors** are `{ code, message }` (`Problem`). Show a sentence for the
  `code` (table in §7), and fall back to `message`.
- **Ids:** the client makes ULIDs for what it creates (captures, goals,
  commitments, comments, marks, edges). Sending the same create twice is
  safe: the server returns what it stored, with 200. This is what makes
  offline queues safe.
- **Another user's id behaves like a missing one:** 404, never 403.
- **Time:** `GET /v1/me` has the user's IANA timezone. "Today", the plan's
  `day`, and every `Day` (`YYYY-MM-DD`) are in that zone, never the
  phone's. A `Week` is ISO (`2026-W49`, Monday to Sunday, ISO year: 1 Jan
  2027 is `2026-W53`).

### Endpoints (all under `/v1`)

| Area | Calls |
|---|---|
| Me | `GET /me`, `PATCH /me` (timezone) |
| Captures | `POST /captures` (idempotent on id), `GET /captures` (paged), `GET /captures/{id}` |
| Items | `GET /items` (paged), `GET /items/{id}`, `PATCH /items/{id}` |
| Plan | `GET /plan` |
| Archive | `GET /archive` |
| Questions | `GET /questions`, `POST /questions/{id}/answer` |
| Edges (links) | `GET /edges`, `POST /edges`, `POST /edges/{id}/confirm`, `POST /edges/{id}/reject` |
| Goals | `GET/POST /goals`, `PATCH /goals/{id}` |
| Count marks | `GET/POST /goals/{id}/marks`, `PATCH/DELETE /goals/{id}/marks/{markId}` |
| Comments | `GET /comments?itemId|goalId|commitmentId`, `POST /comments`, `PATCH/DELETE /comments/{id}` |
| Commitments | `GET/POST /commitments`, `GET/PATCH/DELETE /commitments/{id}` |
| Occurrences | `GET /occurrences?from&through`, `PUT/DELETE /commitments/{id}/occurrences/{day}` |
| Journal | `GET /journal?from&through`, `PUT/DELETE /journal/{day}` |
| Big task | `GET /daily-plans?from&through`, `PUT /daily-plans/{day}` |
| Review | `GET /review?from&through` |

That is every path in the spec at the time of writing (41 operations).
Ranges are at most 92 days. Read each operation's description in the spec:
they carry the behaviour (e.g. "mark a carried row on its `originalDay`").

---

## 4. Phase 1: feature parity with the website

The website is the reference: run it (`cd ../Website && make dev`, mock
data, no sign-in) and look at each screen. Its source shows exactly what
each screen asks for and how it handles each answer.

### 4.1 Sign-in
- Google sign-in and email magic link, through Supabase (the website uses
  `supabase-js`: `signInWithOAuth({provider:'google'})` and
  `signInWithOtp`). The token is refreshed automatically.
- **Needs a decision at the first gate:** how Google sign-in works on
  Android. Options: Supabase's Kotlin client with a native Google ID token
  (Credential Manager), or OAuth in a Custom Tab with an app deep link. Any
  redirect URL must be added in the Supabase project by Ganesh.

### 4.2 Capture (the most important screen)
- A box that is always one tap away (FAB / top bar). Opens empty after a
  send; keeps an unsent draft.
- **A long dump becomes one capture per line** (the website's
  `features/capture/split.ts`), with a toggle to keep it as one. A shared
  page is always one capture.
- **Outbox:** written to the device (Room) first, then sent; ULID per
  capture; retry with backoff **500 ms doubling, ±25% jitter, 30 s cap**;
  a 400 is kept as "rejected" for the user to see and discard; 401 pauses
  the queue until sign-in. Use WorkManager so it sends with the app closed.
  Max 20,000 characters.
- After sending, the capture enriches on the server: poll `GET /captures`
  every ~1.5 s while any capture is `raw` or `enriching`, then refresh the
  graph (plan, items, edges, questions).
- **Share into Brain** from any app (Android share sheet → Capture). This
  is phase 1, because the website's PWA already does it.

### 4.3 Today
In this order (see `Website/src/features/today/TodayPage.tsx`):
1. **Brain's question**, if any (§4.6), compact and hideable.
2. **Big task**: `plan.bigTask` if confirmed, else `plan.next` as Brain's
   proposal (looks like a guess). "Make it today's big task" sends
   `PUT /daily-plans/{day}` with **both** `itemId` and `proposedItemId`;
   choosing another item is a swap (Brain learns from it). The chooser
   lists `plan.plannedToday` first (unnumbered), then `plan.ranked`
   (numbered). Errors: `item_not_actionable`, `planned_for_another_day`.
   "Done" marks the item done.
3. **This week** card: "Planned for today" (`plan.plannedToday`), then the
   rest of `plan.week.tasks` (oldest first, as sent), each with the
   server's `weeksOld` as "1 week old" / "2 weeks old". Tick to mark done
   (with Undo). One-row quick add (§4.5). Links to This week / Next week
   on the Week screen, and "Plan next week" (§4.5).
4. **Ranked by Brain**: tabs Next up (`ranked`, capped at 5 with "show
   all"), Quick wins (`quickWins`), Waiting (`blocked`, with what each
   waits for). Numbered. Each row: title, `reason`, size chip, plan chip,
   start timer, done.
5. **Committed**: `plan.commitments`, checkboxes. Mark done / undo, and
   Move or Skip (a dialog). Moved-in rows say "moved from …". Header: "N of
   M commitments done · X still committed" (`committedMinutes`, which the
   server already computed).
   - **Carried rows** (`originalDay` + `daysLate` set): an earlier day's
     payment or ritual, still unresolved. Show apart, under "Still owed",
     as "Rent · 4 days late (due 26 Nov)". They have no state. **Done,
     Skip ("Let it go") and Move PUT `/commitments/{id}/occurrences/{originalDay}`,
     never today.** This is the easiest thing to get wrong; test it.
6. **Journal**: today's 3-line entry, `PUT /journal/{day}`.
7. **Plan tomorrow** (dialog): tomorrow's commitments
   (`GET /occurrences` for tomorrow), "Planned for tomorrow" with a quick
   add, and choosing tomorrow's big task (`PUT /daily-plans/{tomorrow}`).

Pull to refresh. Today rolls over at the user's midnight (their timezone).

### 4.4 Items
- **Item sheet** (tap any item): the original capture with highlighted
  spans (`evidence`, UTF-16 offsets), title, type, size, due, goal,
  category, each showing who decided it; Save sends only changed fields.
  Links ("Waits for", "Must finish before", "Related to"; Brain's
  suggestions show as guesses with Confirm/Dismiss), Drop, Mark done /
  Reopen, "Make it a task" for ideas, the plan chip, and the comment thread.
- **Size chip**: one tap to change size, from any row and from the big task.
- **All items**: every item, filters, including a Notes filter.
- **Inbox**: recent captures and their status, plus Brain's questions.
- **Ideas**: open ideas newest first, with goal and age; "Make it a task"
  (`PATCH type: task`) and Drop (with Undo). An idea's sheet leads with its
  comment thread, titled "Research notes".

### 4.5 Planning (week tasks)
- **Plan chip** on every plannable row (not ideas or notes) and in the item
  sheet: Today · Plan for this week · Plan for next week · Pick a day · Keep
  the week, no day · Not planned. Shows "Today", "Tomorrow", "Wed 2 Dec",
  "This week", "Next week", "Week of 14 Dec".
- Sends `PATCH /items/{id}` with `plannedWeek`, `plannedDay`, or
  `clear: ["plannedWeek"]` / `["plannedDay"]`. A day alone sets its week.
  Errors: `week_in_past`, `day_in_past`, `day_outside_week`,
  `invalid_week`, `conflicting_clear`. Nothing is clamped by the client.
- Planning changes go through a **planning outbox** (like captures; a PATCH
  of absolute values is safe to resend).
- **Plan next week** sheet: one-row quick add, "Already in next week", then
  this week's tasks, Brain's ranking and waiting items to tick; one PATCH
  each (no batch endpoint).
- **Quick add** (one row: text, optional day, Add) on Today's card, the Week
  screen and the Plan next week sheet: it is a normal capture, kept on the
  device with its target week or day; once the server has made the item,
  the app sends `plannedWeek` or `plannedDay`. It never sets the type.
- **Plan tomorrow's add** works the same way with `plannedDay = tomorrow`.
  **Never `dueAt`.**

### 4.6 Questions (T3)
- `GET /questions`: Brain asks when it can't tell an item's type
  (`What is "…"?`, options task/idea/note/reminder/link). One tap answers:
  `POST /questions/{id}/answer` → 204. Errors: 400 `not_an_option`, 409
  `already_answered`, 404. Setting the type on the item also closes it.
- On Today (compact, hideable on this device) and in Inbox.

### 4.7 Calendar
- **Week**: Monday to Sunday, arrows, "This week". Per day: big task,
  dated commitments (checkboxes), a "N of M daily" bar for daily habits,
  items due that day, and **planned tasks on their day**. A "Planned this
  week" band on top: "Any day" tasks and a one-row quick add with a day
  picker. Tap a day for its detail (journal, all commitments).
- **Month**: the month grid with the same per-day summary.

### 4.8 Commitments
- List grouped by kind: Habits, Rituals, Payments, Time blocks. Each shows
  the server's `ruleText`, minutes, streak (habits), next date. Pause/resume.
- **Form**: what, kind, when, minutes, note, and under "More" goal,
  category, start and end. Rules: every day · every week on a weekday ·
  **days of the week** (`weeklyOnDays`: 7 toggles Monday first, Weekdays and
  Weekends shortcuts, sends only `weekdays`) · monthly on a day (29–31 mean
  "or the last day") · monthly on the nth weekday · quarterly on the nth
  weekday. Server error: `invalid_rule`.
- Delete ends it today and keeps its history.
- A comment thread in its sheet.

### 4.9 Goals and count circles
- Goals by period (month `2026-11` or quarter `2026-Q4`, or none), with
  roll-up from a month to its quarter. Achieved / Let go / Reopen.
- **Count goals** (opt-in "Count it", target 1–1000): circles under the
  goal, "2 of 6 · November 2026". Tap an empty circle to fill it (optional
  day, not in the future, and note); tap a filled one to see or edit its
  note, or empty it. Above 40, a bar with "Fill one". When all are full:
  "All N done · Mark achieved?" as its own tap. Errors: `in_future`,
  `not_a_count_goal`, 409 `target_reached` ("All N done. Raise the target
  to add more."), `target_below_done`, `invalid_target`, `empty_note`,
  `note_too_long`.
- A comment thread in its sheet.

### 4.10 Comments
- On items, goals and commitments; oldest first; never sent to a model (the
  header says so). Add (through a **comment outbox**, ULID, max 2,000
  characters), edit ("edited"), delete with a confirm. A comment still on
  the device shows "Saved on this device, sending…" even if the thread
  failed to load. Errors: `empty_body`, `body_too_long`, `one_target`, 404.
- No counts on rows (no batch endpoint).

### 4.11 Review, Journal, Archive
- **Review**: a week or a month: each commitment's done/expected, hit rate
  and streak; goals with their counts. Counts only.
- **Journal**: past entries; edit any day.
- **Archive**: `GET /archive`. Missed payments and rituals (more than 15
  days, a year back): "Bring back" = PUT `moved` with `movedTo` today;
  "Let it go" = PUT `skipped`. Old week tasks (3+ weeks): "Bring back" =
  PATCH `plannedWeek` to `plan.week.week` (age starts over). Nothing is
  deleted. The nav badge is `plan.archived.weekTasks + missed`: no extra
  request.

### 4.12 On the device only (not synced; the website keeps these in local storage too)
- **Timers**: focus, break and quick timers, several at once, each listed
  with its own clock, pause/resume/stop. "Focus" from a ranked row or the
  big task. On Android, a running timer belongs in an ongoing notification.
- **Reminders**: off by default. A morning digest at a set time (default
  08:00) of the day's commitments, and the evening before each payment
  (default 20:00), built from `GET /occurrences` for the next days, in the
  user's timezone. Use exact alarms / WorkManager; they must fire with the
  app closed.
- **Optional 1-3-5 board** view of Today's ranked list (a view only; never
  changes an item or Brain's order). Off by default.
- **Settings**: account (sign out), timezone (`PATCH /me`), Today options
  (timer, 1-3-5 board), reminders, appearance (system / light / dark).

### 4.13 Offline behaviour
- The app opens offline and shows the last data it had (cache the last
  successful responses).
- Captures, comments and planning changes queue on the device and send
  later, in order, through WorkManager.
- Everything else (ticking a commitment, editing an item) is a plain request
  that fails visibly offline. Don't build a general offline sync: the server
  has no delta sync, and that is a non-goal.

---

## 5. Suggested stack (decide at the first gate)

- Kotlin, **Jetpack Compose**, Material 3, one Activity, Navigation Compose.
- **Generated API client** from `openapi.yaml` (`openapi-generator`, kotlin
  + kotlinx.serialization + OkHttp or Ktor). Regenerate when the spec
  changes; commit the generator config, not hand edits.
- **Room** for the outboxes (captures, comments, planning) and the planned
  quick-add entries; **WorkManager** to send them; **DataStore** for
  settings and device-only prefs.
- **Supabase auth**: the Supabase Kotlin client (`supabase-kt`) or a thin
  auth client; the token goes on every request through an OkHttp
  interceptor, and 401 refreshes once.
- ULIDs: a small Kotlin ULID library or a tested generator.
- `minSdk`: decide at the gate (26+ covers nearly all phones and keeps
  java.time without desugaring).
- Build types: `debug` (can point at a local server) and `release` signed
  with Ganesh's own keystore (never committed). A release APK installs on
  his phone with `adb install` and does not expire.
- Local, git-ignored `local.properties` or `secrets.properties`:
  `BRAIN_API_BASE_URL`, `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` (values
  as in `../Website/.env.production.local`; ask Ganesh, never commit them).
- Tests: unit tests for the outboxes, the carried-row PUT using
  `originalDay`, Plan tomorrow sending `plannedDay` and never `dueAt`, the
  capture splitter, error texts; Compose UI tests for the main flows. A
  `make ci`-style single command that runs them all.
- A **fake server for tests and screenshots** is allowed, but it must copy
  the real server's behaviour (the website's `src/api/mock/` is a faithful
  port to read), or it will mislead the design.

---

## 6. Phase 2: phone-only add-ons (after parity)

In rough order of value; each one is its own planned step:

1. **Home-screen widget**: today's big task and quick capture.
2. **Quick Settings tile** and launcher shortcut for capture.
3. **Voice capture** (`source: "voice"`): speech-to-text on the device,
   sent as a normal capture.
4. **Reminders as real scheduled notifications** with actions (Done,
   Snooze) where the API allows it.
5. **Lock-screen / notification capture** (reply-from-notification).
6. Wear OS, later and only if wanted.

Server push notifications do not exist yet; don't plan around them.

---

## 7. Error codes → what to tell the user

Use these sentences (they are the website's, `src/domain/errors.ts`); fall
back to the server's `message` for a code not listed.

| Code | Sentence |
|---|---|
| `not_scheduled` | That commitment doesn't fall on that day. |
| `in_future` | That day hasn't come yet. |
| `invalid_move` | Pick a different day to move it to. |
| `invalid_window` | The end date can't be before the start date. |
| `invalid_rule` | That repeat pattern isn't complete. Check the days you picked. |
| `invalid_range` | That range is too long. Brain looks at up to 92 days at a time. |
| `day_out_of_range` | The big task can only be set for yesterday, today or tomorrow. |
| `item_not_open` | That item is already finished, so it can't be the big task. |
| `item_not_actionable` | Ideas and notes aren't planned. Make it a task first. |
| `planned_for_another_day` | This is planned for another day. Move its day to today to make it the big task. |
| `week_in_past` | That week has already ended. Plan it for this week or a later one. |
| `day_in_past` | That day has already passed. Pick today or a later day. |
| `day_outside_week` | That day isn't in the week you picked. |
| `invalid_week` | That isn't a real week. |
| `invalid_rollup` | A month goal can only roll up into a goal for the quarter that contains that month. |
| `conflicting_clear` | A field was both changed and cleared. Try again. |
| `not_an_option` | Pick one of the answers offered. |
| `already_answered` | You already answered this one. To change it, edit the item. |
| `one_target` | A comment belongs to exactly one item, goal or commitment. |
| `empty_body` | Write something first. |
| `body_too_long` | That's over 2,000 characters. Split it into two comments. |
| `empty_note` | Write a note, or leave it out. |
| `note_too_long` | A circle's note can be at most 500 characters. |
| `invalid_target` | A count is a whole number from 1 to 1,000. |
| `not_a_count_goal` | This goal isn't counted. Turn on "Count it" to give it circles. |
| `target_reached` | All N done. Raise the target to add more. |
| `target_below_done` | More circles are filled than that. Empty some first. |
| `duplicate_edge` | These two are already linked that way. |
| `cycle` | That would make a loop: each would wait on the other. |
| `self_link` | An item can't be linked to itself. |
| `invalid_period` | A period is a month (2026-11) or a quarter (2026-Q4). |
| `invalid_timezone` | That timezone isn't one Brain knows. |

---

## 8. Non-goals (don't build)

- Delta sync or a general offline database of the whole graph.
- Any ranking, scoring, classifying or scheduling on the device.
- Client-side "archived" or "missed" state (both are derived on the server).
- Comment counts on rows; counts on tasks; adding up money.
- Features the server doesn't have yet (push notifications, a batch
  planning endpoint, a "create item" endpoint: everything enters as a
  capture).
- Running Brain's Swift package on the phone. That is a separate, later
  decision (it would need the Swift SDK for Android and the NDK).

---

## 9. Where to look

| Question | Read |
|---|---|
| What an endpoint does | `../Server/Sources/API/openapi.yaml`, then `../Server/Sources/App/` |
| Why the server works the way it does | `../Server/DECISIONS.md` (dated entries) |
| How Brain thinks (ranking, planner, week tasks) | `../Brain/docs/` (`02-scoring-spec.md`, `15-planner.md`) |
| How a screen looks and behaves | `../Website/src/features/<screen>/`, and run the site in mock mode |
| Every UI and client decision so far | `../Website/DECISIONS.md` (W1–W8) |
| Error sentences | `../Website/src/domain/errors.ts` |
| The outbox design | `../Website/src/outbox/` |

---

## 10. First session: what to do

1. Check the toolchain (`adb version`, `sdkmanager --list_installed`, an
   emulator, Ganesh's phone in `adb devices`). Setup steps: Ganesh has the
   checklist.
2. Read §2, the spec, and run the website in mock mode once.
3. Write a **plan** for the project skeleton and the first slice (sign-in →
   capture with outbox → Today read-only), with the open decisions:
   package name, minSdk, Google sign-in approach, API client generator,
   module layout. **Stop at that gate** and wait for Ganesh's answers.
4. Then build in small steps, each with tests, each recorded in
   `DECISIONS.md`.
