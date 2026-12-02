# CodeOrbit implementation status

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
