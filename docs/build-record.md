# Phase 1 build record

30 November 2026

| Check | Environment | Result |
| --- | --- | --- |
| `./scripts/check.sh` from a fresh source copy | Java 21.0.13.1, Maven Wrapper 3.9.12, Node 24.22.3 | API compiled and packaged. npm clean install, ESLint, two Vitest tests and the Vite production build passed. |
| API startup with Flyway | Disposable local PostgreSQL 16.15 | Flyway detected an empty schema, created its history table and applied migration V1. |
| `./scripts/smoke.sh` | Local Nginx 1.30.0, compiled React assets, Spring Boot, PostgreSQL 16.15, Chrome 158 | Passed. Through Nginx the browser rendered all five database-backed cards. The API reported healthy and returned 403 for an unlisted route and a write request. The local Nginx test substituted loopback addresses and the build output directory for their container equivalents. |
| `docker compose config --quiet` and registry manifest checks | Docker Compose CLI and Docker Hub | Passed. The model validated and image digests were resolved. |
| `docker compose up --build --wait` | Workspace Docker daemon | Blocked by permission to access the Docker daemon socket. The Docker build and startup gate is configured in [.github/workflows/ci.yml](../.github/workflows/ci.yml). |
| Manifest validation | Local JSON check | Passed. The Manifest V3 shell declares zero host or extension permissions. Chrome installation and submission collection are outside this smoke test. |
| Official Codeforces `user.info` and `user.status` | Live public provider, read-only | Both returned `OK`. The [provider matrix](provider-capabilities.md) distinguishes observed response fields from documented and unknown capabilities. |

The repository was supplied without usable Git metadata. The Maven Wrapper and npm lockfile are present in the source tree. Remote CI execution and Git commit status remain unverified.

## Phase 2 verification · 30 November 2026

| Check | Observed result |
| --- | --- |
| Flyway on local PostgreSQL 16.15 | Upgraded the Phase 1 database from V1 to V2. Hibernate schema validation passed. |
| `./scripts/check.sh` using the dedicated test database | Java compilation and packaging, two Java tests, npm clean install, lint, two Vitest cases and the production web build passed. Signed-token tests covered issuer, audience, signature, algorithm and expiry. PostgreSQL integration tests covered expired extension grants and expired parent sessions. |
| `./scripts/smoke.sh` through Nginx | Both browser tests passed. Verified registration, automatic login, profile editing, case-equivalent username conflict, two users' isolated connections, replacement IDs, cross-owner denial, CSRF header enforcement, refresh rotation, replay rejection and logout revocation. |
| `npm --prefix web run test:extension` | An unpacked extension in Chrome for Testing paired with the local dashboard, read the correct username after popup reload and lost access after revocation. |
| Docker Compose | Configuration validation passed. Runtime verification was blocked by daemon socket permissions. The PostgreSQL tests used the external test-database setting. The Testcontainers startup path and hosted CI run remain unverified here. |

Browser checks used disposable accounts and local services. No coding-provider imports or external account permissions were involved.

## Phase 3 verification · 30 November 2026

- A fresh PostgreSQL 16.15 database applied Flyway V1–V3. Five Java tests, two Vitest tests, ESLint, Java packaging and the production web build passed with `./scripts/check.sh`.
- PostgreSQL fixture checks exercised six concurrent deliveries, a replay, two accepted submissions for one problem, two topics, a rejection, an absent submission ID, date-only evidence and overlapping imports and observations. Older aggregate samples and newer partial scans preserved the correct lifetime snapshot. A simulated outage retained the saved data and its successful sync time.
- Three browser tests passed through local Nginx using `CODEORBIT_LIVE_HANDLE=tourist ./scripts/smoke.sh`. In the live journey a newly registered local account linked the public handle and explicitly imported 50 recent submissions. The dashboard returned rating 3408, 38 identified solo accepted submissions and 34 distinct problems within the imported data. These values describe this run.
- The unpacked Chrome extension pairing and revocation regression passed. Live coding-site observation remains a later phase. This run exercised local processes; Docker Compose execution and hosted CI remain unverified.

## Phase 4 verification · 30 November 2026

- Flyway upgraded PostgreSQL 16.15 to V4. Java packaging, five Java tests, ESLint, two Vitest tests and the production web build passed.
- A disposable SQL fixture produced two distinct platform problems and 21 accepted submissions. The dashboard API and browser agreed. Two JavaScript accepts for Pair Sum produced one solve, two activity entries, and one solve under each of two topics. Native difficulty 900 was preserved. A compatible fixture catalog showed 25% with its denominator of four problems.
- The dashboard browser test used a 360-pixel viewport with touch enabled. Enter opened a focused breakdown, a tap opened another, and the page fit without horizontal scrolling. History returned 20 entries on the first page and one on the second. The test covered the user time zone, a date-only event, stale data and an earlier refresh failure.
- All four browser checks passed through local Nginx. The live Codeforces journey yielded 34 identified solves across 38 accepted submissions in the scanned history. The unpacked extension pairing and revocation regression passed separately. Hosted CI and the Compose runtime were not exercised in this run.

## Phase 5 verification · 1 December 2026

- The local PostgreSQL 16.15 build applied migrations through V5. Six Java tests, two Vitest cases, ESLint and both production builds passed. Grant tests covered explicit connection scope, exact account matching, provider evidence, duplicate delivery, disconnect and revocation.
- The unpacked extension browser fixtures covered pending, rejected, wrong-account, accepted, duplicate, stale-document and re-pairing cases. The test reviewed the shipped Manifest V3 permissions and CSP. Headless observation tests pre-granted the optional Codeforces host in an isolated test copy. A separate pairing and revocation run used the unmodified manifest.
- The signed-in application journey used a synthetic Codeforces account header and detail page for a public submission. Through the unpacked worker, Nginx, Spring Boot and PostgreSQL, the live API confirmed submission 397765878 in C++23. The dashboard and popup showed one accepted submission and one distinct solve. No test submitted a solution on an external account.
- Live signed-in provider markup and the native optional-host permission dialog remain unverified. Accepted source retrieval is unavailable for this adapter. No source upload or pending archive data was created.

## Phase 6 verification · 1 December 2026

- `./scripts/check.sh` passed with PostgreSQL 16.15 and Flyway V6. Seven Java tests, two Vitest tests, lint, API packaging and the web production build passed. The Compose configuration validated with the installed Compose binary.
- The archive integration test used the real database, pairing exchange, OAuth state checks, archive service, worker transaction and GitHub client with a simulated HTTP transport. It verified the installation JWT signature, single-repository token request, explicit grant scope, duplicate Save, normalized path suffixes, and two archived JavaScript approaches for one solve.
- Rolling back the worker transaction after the simulated remote write left one file. The retry recognized its contents and job marker and saved the commit. Tests also covered unrelated files with identical bytes, installation revocation, protected branches, rate limits, retry exhaustion, repository switching, disconnect and terminal source deletion.
- The unpacked extension fixture passed preview, skip and save. The packaged dashboard through Nginx passed three browser checks, including repository consent, disconnect and archive status after reload with simulated GitHub responses. The separate extension pairing and revocation regression passed. The optional historical dashboard fixture and live public import were skipped in this phase's smoke run.
- Live GitHub OAuth, installation membership and repository writes remain unverified. A configured app and an explicitly authorized test repository are required. The production coding adapters currently expose no verified accepted source. Hosted CI and container startup were not exercised in this run.
