# Brain for Android

Native Android client (Kotlin, Jetpack Compose) for Brain. **Read
`BRIEF.md` first**: what to build, the rules, the API, every screen, and
what not to build.

Working rules for every session here:

- **The API spec is the contract:** `../Server/Sources/API/openapi.yaml`.
  Never guess an endpoint, field or error code. `../Server`, `../Brain` and
  `../Website` are read-only from this repo.
- The client never ranks, classifies or schedules; it draws what the server
  returns, in the server's order.
- Plan first, then small reviewable steps; stop at each gate and wait for
  Ganesh. Record decisions in `DECISIONS.md` (dated, with the why).
- No secrets in git: API base URL and Supabase values come from a
  git-ignored properties file; the release keystore is never committed.
- Tests green before calling anything done.
- Commit or push only when Ganesh asks. Commits as `GaneshPatil22`, message
  prefix `A<n>:` (A1, A2, …).
- Ganesh installs builds on his own phone with `adb install`; no Play Store
  for now.
