# HackerRank badge progress

My Platforms can request public HackerRank badge progress on demand. Values are shown per badge and are not summed into an overall solved total. Owner checks and malformed-response handling are covered by automated tests. A live check on the connected account displayed Problem Solving: 1 solved after correcting a PostgreSQL transaction error.

# Codeforces history import update

Import reads the public API history instead of only the newest 50 submissions, with a 10,000-submission safety limit and an explicit truncation warning. A live import returned one already-saved submission. Public API results may still omit private or group activity and do not include source code.

# HackerRank verification update

Ownership verification reads the public HackerRank profile and checks its verification challenge. Automated positive, negative, mismatch and ownership checks passed; a live missing-code check passed. The live positive ownership check passed for the connected account. Historical solved statistics remain unavailable.

# Phase 9 verification

Core social profile and privacy features are implemented and verified. Automated privacy/follow tests and a disposable PostgreSQL startup test were run. A three-account browser flow, real social push delivery, phone-width chart check, and migration rehearsal against a copied database passed. Every hidden section was tested through the backend; the browser walkthrough covered representative combinations. Legacy visibility columns remain for migration compatibility.

# Phase 8 progress

Implemented opt-in public portfolio, private owner preview, visibility controls, public avatar access, and fail-closed public GitHub solution links. Added PostgreSQL `schema.sql` and validation; startup was verified on an empty temporary PostgreSQL database and on its second startup. Added Dockerfiles, Compose configuration, CI and deployment/limitations documentation. The public/private payload and public-repository checks have integration tests. Earlier phase reports below are historical and may be superseded by later work.

Outstanding: full Docker image build and clean-clone end-to-end flow require Docker access, and all-page phone-width review and live scheduled reminder testing are not yet complete. HackerRank profile verification and historical statistics remain pending. The user has requested CodeChef features be removed later, not in this phase. Public profile remains private unless its owner enables it.

## HackerRank extension progress

Implemented provisional HackerRank practice capture. The Monaco model was unavailable in the live page, so the extension observes the current challenge submission request to recover its source, then waits for an accepted result. A C++ solution was captured, pushed to CodeOrbit-test and verified in GitHub. Node extension tests pass. Other languages, failures, duplicate/conflict cases and other HackerRank page layouts remain to be tested.

## CodeChef extension progress

Implemented CodeChef practice-page capture. A Java accepted solution was captured and saved; GitHub initially rejected its expired authorization, then the connection was renewed, the original CodeOrbit-test repository was reselected, and retry succeeded. The committed source was verified. Node tests pass. Other CodeChef page types, languages, conflicts and failure cases require live verification.

## GeeksforGeeks extension progress

Implemented provisional capture for accepted GeeksforGeeks problem submissions. A live C submission was accepted, captured and pushed to the connected GitHub repository; the committed source was inspected. Node extension tests passed. Other languages, duplicate/conflict cases, rejected submissions and unusual editor states still need live verification. CodeChef and HackerRank capture remain unimplemented.

## Phase 7 progress

Implemented goals, reminder settings and the local-time reminder scheduler, in-app notifications and bell, push subscriptions, a service worker, VAPID configuration and GitHub sync-failure alerts. Reminders default to disabled. The optional weekly summary was omitted. Automated tests cover ownership, reminder deduplication, accepted-activity suppression and expired-subscription cleanup. Chrome notification permission and subscription were enabled, and Google accepted a live test push after switching to AES128GCM. Display of the desktop notification has not been independently confirmed; a live scheduled reminder test remains outstanding.

## Codeforces profile count update

Implemented separate signed-in Codeforces profile total capture through the extension, restricted to the matching verified connection. The public API count and tracked submissions remain separate. Unit and integration tests pass. Live verification confirmed that the connected profile total of 39 appears separately from the public API count.

# CodeOrbit implementation status

## Phase 6 progress

Dashboard, analytics, tracked-activity heatmap, and streak endpoints have been implemented. The dashboard keeps imported platform counts separate from unique problems tracked by CodeOrbit. Analytics support platform and 6/12-month filters; the heatmap uses accepted activity, with platform, year and month filters. Streaks use distinct accepted activity dates in the account timezone and recalculate after accepted submissions and nightly.

The frontend production build and backend suite passed. Browser checks on the existing account covered dashboard totals, language analytics, the heatmap, and light/dark themes. An isolated test account verified the empty dashboard, refresh after an accepted event without page reload, and heatmap date/platform tooltip text. The Codeforces public API returns no submissions for this account; the separate verified-profile total is 39. Historical LeetCode captures now use the timestamp displayed in the browser. The user’s existing test event was replayed and verified on December 2 in the activity heatmap without creating a duplicate.


## Phase 5 first-stage report

**In progress.** The MV3 extension includes a sign-in popup, session refresh, settings, GitHub status, background-only API requests, duplicate guard, Shadow DOM dialogs, conflict choices, toast messages and retry. Provisional Codeforces and LeetCode scripts inspect accepted submission detail pages. The other three platforms await the user's testing and instruction to continue.

**Backend changes.** Added a configurable single extension CORS origin, skipAutoSync for saved-but-not-pushed submissions, and one-time source enrichment for a matching metadata-only Codeforces import. Existing submission counts are preserved.

**Checks.** Six synthetic Node tests passed for message handling, fallback IDs, event guard, result messages and accepted/owner checks using fixture DOM objects. The PostgreSQL backend suite passed. A Chromium run loaded the unpacked extension and rendered the logged-out popup. Full popup sign-in automation did not complete in the available test browser.

**Live-page check.** LeetCode standalone submission detail selectors were updated against an authenticated accepted submission; automated fixture tests pass. The extension itself and GitHub push have not yet been verified end to end in the signed-in browser. A Codeforces gym submission returned “You are not allowed to view the contest,” so its source and selectors remain unverified. Detection from the problem editor is not yet verified.

**Next.** Use the checklist in [extension README](chrome-extension/README.md), share test results and redacted element HTML, and request continuation only after Codeforces and LeetCode are ready.

## Phase 4 completion report

**1. Features implemented.** GitHub OAuth connection with one-use state and encrypted tokens, writable repository selection and creation, accepted-solution sync, README notes, conflict choices, status history, retry, and the GitHub Sync page. Submission history shows sync status and commit links.

**2. Files created.** Added the backend `github` package with entities, stores, OAuth/account service, GitHub HTTP client, path builder, encryption, sync service and controller. Added GitHub utility, OAuth and sync integration tests. Added `frontend/src/pages/GithubSync.jsx`.

**3. Files modified.** Updated JWT issuance, security callback access, submission request and response handling, settings, frontend routes, submission history, styles, environment example and project documents.

**4. Database changes.** Added `github_accounts`, `github_repositories`, `github_sync_records` and `github_oauth_states`. Disconnect removes the stored GitHub token while retaining repository metadata and sync history.

**5. API endpoints.** Added GitHub connect, callback, status, settings, disconnect, repository list/select/create, sync, summary, history and retry. Submission responses include a sync result. [Route details](PROJECT_CONTEXT.md)

**6. Tests run.** Java 17 verification passed 34 tests on PostgreSQL 16, including the prior regression suite. The GitHub tests cover path names and suffixes, AES-GCM tampering, signed state expiry and replay, user ownership, file and README creation, same-code skip, conflict, keep both, replace, skip and retry after README failure. The frontend production build passed. Chrome checks covered the disconnected state and OAuth configuration error, plus a mocked connected account, conflict choice and mobile viewport.

**7. Not tested.** A real GitHub OAuth flow and writes to an actual repository were not tested because OAuth App credentials and a GitHub test account were not provided. Browser testing used Chrome and a mobile-sized viewport.

**8. Known limitations.** Imported Codeforces submissions without source cannot be pushed. As recorded in Phase 3, a later replay of the same imported event does not enrich its missing source. A retry after reconnect requires the original repository to be selected. GitHub scope grants repository access as described in setup.

**9. Manual acceptance.** Configure a GitHub OAuth App and encryption key using [README](README.md). Connect a test account, submit an accepted solution, inspect its solution file, README and commit in GitHub, then exercise duplicate and conflict choices. Revoke the GitHub authorization and retry a sync to check the failure message.

**10. Next phase dependencies.** The extension can use the submission sync response, conflict action and retry endpoints. Its host-page selectors and real platform tests remain Phase 5 work.

## Phase 3 completion report

**1. Features implemented.** Authenticated submission ingestion, duplicate protection, topic mapping, unique solves, daily counts, owner-only detail and searchable history. My Platforms can import recent Codeforces submissions. A development flag enables a manual entry form.

**2. Files created.** Added the backend `problem`, `submission` and `activity` packages with entities, the topic seed, ingestion and history services, the history controller and Codeforces importer. Added submission unit and integration test classes. The frontend adds `Submissions.jsx` and `TestSubmissionForm.jsx`.

**3. Files modified.** Updated the platform controller, service, repository and Codeforces adapter/factory, the platform integration tests, frontend routing, My Platforms actions, platform card, styles and the four project documents.

**4. Database changes.** Added `problems`, `topics`, `problem_topics`, `submissions`, `user_problems` and `daily_activities`. Startup seeds the 17 topic names. Deleting a linked platform preserves all submission history.

**5. API endpoints.** Added create, list, detail and filter-options routes under `/api/submissions` and the Codeforces `import-submissions` action under `/api/platforms/{id}`. [Request fields, responses and filters](PROJECT_CONTEXT.md)

**6. Tests run.**

| Check | Observed result |
| --- | --- |
| Java 17 Maven verification | All 25 tests passed on H2 and PostgreSQL 16, including all 18 prior tests. |
| New backend coverage | Hash normalization, timezone boundaries, verdict/tag mapping, repeat and concurrent submissions, cross-user problem creation, earliest acceptance, exact counters, invalid inputs, private source, filtering, paging and repeat imports. |
| Chrome using the dev form | Four submissions and one replay produced four rows, two unique solves, three accepted events and one unsuccessful attempt. Checked the database directly. Search, status/topic filters, sorting, reload and mobile-width layout passed. |
| Production frontend | Vite build passed. Chrome confirmed the dev form was absent even with its flag set during the production build. Tested both pagination directions, inclusive date filters and recovery from a simulated failed history request. |
| Live Codeforces | The final build imported 50 public submissions for Petr using a disposable CodeOrbit account with an eligible test connection. Checked pagination, immediate cooldown, and retention after disconnect. Replaying the same public response was tested with mocked HTTP. |

**7. Verification limits.** Browser coverage used Chrome on desktop and an emulated mobile viewport. Live import tested one page of recent history. The backend integration suite checked concurrent requests and isolation on both supported test databases.

**8. Known limitations.** Codeforces public history omits source. The importer handles the most recent 50 entries with final verdicts available in that window. Replaying an imported ID preserves the metadata-only record. Dashboard, heatmap and GitHub UI integrations remain scheduled for later phases.

**9. Manual acceptance.** Use the dev form on a test account to post an accepted solution, repeat its external ID, and submit a different verdict with a new ID. Check history, search, filters and dates. For an existing eligible Codeforces connection, choose **Import submissions** in its action menu. [Local setup and dev flag](README.md)

**10. Next phase dependencies.** Phase 4 can consume the owner’s submission ID, normalized code hash, source, language, problem URL and approach note. Code-bearing accepted submissions provide the input for GitHub synchronization.

## Phase 2 completion report

**1. Features implemented.** My Platforms supports account connection, public statistics, ownership challenges, sync, cooldown feedback, and confirmed disconnect. Codeforces and LeetCode have live adapters. CodeChef, GeeksforGeeks, and HackerRank have link-only adapters.

**2. Files created.** The backend platform package contains the account entity, platform enum, repository, response model, service, controller, adapter interface, factory, statistics model and five adapters. Added a saved Codeforces sample and three backend test classes. The frontend adds `MyPlatforms.jsx` and `PlatformCard.jsx`.

**3. Files modified.** Updated the Spring Security CORS methods, frontend routes, layout and styles, plus the four project documents.

**4. Database changes.** Added `platform_accounts` with its owner foreign key, unique user/platform pair, nullable imported counts, verification fields, connection status, and sync timestamps. No data migration is required for existing users.

**5. API endpoints.** Added list, connect, verify, sync and disconnect under `/api/platforms`. Private operations identify the owner from the JWT. Accessing another user’s account by ID returns 404. [Method and path reference](PROJECT_CONTEXT.md)

**6. Verification results.**

| Check | Result |
| --- | --- |
| Java 17 automated tests | All 18 passed on H2 and on PostgreSQL 16. The eight new tests cover response parsing, cooldown boundaries, challenge generation, verification, unknown accounts, schema changes, duplicate connections, ownership, disconnect and retaining counts after a failed refresh. |
| Frontend | Reproducible npm install and production build passed. |
| Browser UI | Desktop and mobile-sized Chrome passed for platform rows, copy, verification mismatch, sync cooldown, link-only connection, null counters, reload, disconnect confirmation and cancellation. Simulated empty and error responses exercised empty state and retry. |
| Codeforces public API | Connecting MikeMirzayanov imported 51 unique solved and 92 attempted problems. A live sync for an existing unsynced QA connection to Petr imported 1,398 solved and 1,461 attempted. A nonexistent handle was rejected. |
| LeetCode unofficial GraphQL | Connecting lee215 imported 709 solved, including 127 easy, 427 medium and 155 hard. A second query for global submission statistics returned the same four values. The expected response fields were present. A nonexistent username was rejected. |
| Ownership verification | Both live profiles returned unverified with the challenge absent. The positive paths for both providers passed using mocked HTTP responses. |

**7. Checks awaiting user verification.** The live positive ownership check requires someone with access to the profile to publish their code. Direct profile-page visits returned HTTP 403 in Chrome, so a visual comparison to the native solved counters remains open. Mobile tests used Chrome viewport emulation.

**8. Known limitations.** Statistics depend on public upstream data. LeetCode’s endpoint is unofficial. Codeforces difficulty classes and LeetCode attempts are unavailable. The three link-only integrations cannot confirm account existence, verify ownership or import statistics.

**9. Manual acceptance.** Open My Platforms, connect a Codeforces or LeetCode username you control, compare the displayed numbers with your public profile, publish the supplied code and choose Verify now. Use Sync now again after 15 minutes. Connect a link-only platform to review its unavailable fields, then try both Cancel and Disconnect in the confirmation dialog.

**10. Next phase dependencies.** Phase 3 can reference the authenticated user and platform-account IDs. Submission storage, problem identity and Codeforces history import belong to that phase.

## Phase 1 completion report

Phase 1 is complete. The development app starts with an empty PostgreSQL database. Browser checks used a separate disposable database.

## 1. Features implemented

Users can register, sign in, stay signed in across reloads, edit their profile, upload an avatar, change or recover their password, and log out. The protected layout includes all nine navigation destinations, an account menu, a mobile sidebar, and a persistent light/dark theme.

## 2. Files created

| Location | Contents |
| --- | --- |
| Root | `.env.example`, `.gitignore`, `docker-compose.yml`, the setup README, project context, technical decisions and this report |
| `backend/` | Maven project and wrapper, Spring Boot entry point, application properties, auth and profile controllers, services, request and response types, entities, repositories, security configuration, exception handler, unit tests, integration tests and test configuration |
| `frontend/` | npm manifest and lockfile, Vite/Tailwind/PostCSS configuration, HTML entry point, React routes, Axios client, auth and theme contexts, layout, shared form controls, auth pages, profile settings and styles |
| `chrome-extension/` | Placeholder README |

A local ignored `.env` contains generated development credentials. Git contains the example configuration.

## 3. Files modified

The project directory was empty before Phase 1. Every tracked file was created during this phase.

## 4. Database changes

Created `users`, `user_profiles`, and `password_reset_tokens`. Registration creates the user and private profile together. PostgreSQL enforces email, username and reset-token hash uniqueness, profile ownership, and foreign keys.

## 5. API endpoints

Six auth endpoints cover register, login, refresh, logout, forgot-password and reset-password. Private user endpoints cover profile reads and updates, password changes and avatar reads and uploads. The public profile URL returns 404 pending Phase 8. [Full method and path list](PROJECT_CONTEXT.md)

## 6. Tests run

| Check | Result |
| --- | --- |
| Java 17 Maven wrapper build and default test suite | 4 unit and 6 integration tests passed on H2 |
| Same Java 17 suite on PostgreSQL 16 in Docker Compose | All 10 passed |
| Frontend reproducible dependency install and production build | `npm ci` and `npm run build` passed |
| Browser flows against Spring Boot and PostgreSQL | Passed in headless Google Chrome at 1280 × 900 and 375 × 812 |

Unit coverage includes BCrypt matching, JWT purpose and expiry, and username constraints. Integration coverage includes registration through authenticated profile access, duplicate email, wrong password, missing credentials, owner-only profile access, refresh token purpose, generic recovery responses, expired and single-use reset links, and invalidating existing sessions after a reset.

## 7. Verification limits

Browser checks used desktop Chrome with a mobile-sized viewport. Physical-device, Safari, Firefox and screen-reader testing remain unverified. Visual inspection covered the sign-in and private profile screens.

## 8. Known limitations

Development recovery links appear in the backend console. Logout clears locally stored signed tokens. Password changes invalidate all issued sessions. Avatars depend on the local uploads directory. These choices are recorded in [Technical decisions](TECHNICAL_DECISIONS.md). The notification bell is a visual placeholder.

## 9. Browser checklist for user acceptance

These steps were exercised through the browser UI with automation. Repeat them in your own browser to confirm the experience.

| Action | Observed result |
| --- | --- |
| Open Settings while signed out | Redirected to sign-in |
| Register, reload the dashboard | Account created, welcome screen persisted |
| Edit profile, save and reload | Profile edits persisted |
| Upload an avatar | PNG displayed, JPEG and WebP accepted. Invalid image bytes and oversized selection produced errors |
| Change password, sign in again, log out | New password worked, logout returned to sign-in |
| Trigger access-token expiry with a valid refresh token | Client acquired a new access token and kept the session |
| Toggle to light, reload, toggle back | Selected theme persisted |
| Request a development reset link and open it | Console link opened the reset form. The new password worked |
| Open the sidebar on a narrow viewport | Settings and a later-phase placeholder were reachable without horizontal scrolling |

## 10. Next phase dependencies

Phase 2 can use the authenticated user ID, protected layout, PostgreSQL configuration and existing My Platforms route. Its platform account model, adapters, verification and sync flows are pending.
# Recent verification

GeeksforGeeks public profile totals can now be imported and refreshed. A live test imported the public `geek` profile's total of 3 and removed the temporary account afterward; backend tests pass. Difficulty breakdown and account verification are not yet supported, and the upstream endpoint may change. The user's own GeeksforGeeks account has not yet been connected for this test.
