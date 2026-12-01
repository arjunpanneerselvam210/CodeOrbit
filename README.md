# CodeOrbit

CodeOrbit brings coding practice across platforms into one profile. Users can register, edit a private profile, manage coding-platform handles and authorize the local Chrome extension.

## Start locally

Install Docker with the Compose plugin. From the project root:

```sh
cp .env.example .env
```

Set `CODEORBIT_DB_PASSWORD` in `.env` to a unique local password. Generate a separate 32-byte signing key with `openssl rand -base64 32` and set `CODEORBIT_JWT_KEY` to the output in the same file. Then run

```sh
docker compose up --build --wait
```

Open <http://127.0.0.1:8080>. Set `CODEORBIT_WEB_PORT` in `.env` to choose a different port. The browser connects to Nginx. The API and PostgreSQL use internal Compose networking, and the database uses the named `postgres_data` volume. Flyway applies versioned SQL from `api/src/main/resources/db/migration/` on API startup. Add new migrations for subsequent changes.

```sh
curl -fsS http://127.0.0.1:8080/api/health
curl -fsS http://127.0.0.1:8080/api/platforms
docker compose down
```

`docker compose down` preserves the database. The stack binds to loopback for local HTTP. Public HTTPS is part of the release phase.

## Run checks

Java 21 and Node 24 are the development versions. Maven Wrapper downloads the checksum-pinned Maven distribution and npm uses the included lockfile.

```sh
./scripts/check.sh
(cd web && npm exec -- playwright install chromium)
./scripts/smoke.sh
npm --prefix web run test:extension
```

The browser smoke test uses the running web service. For a custom port, export `CODEORBIT_WEB_PORT` in the shell before running it. An existing compatible Chromium executable can be selected with `CODEORBIT_CHROME_PATH`.

## Accounts and extension access

Choose **Create account**, enter a username, display name, email, IANA time zone and password, then register. Usernames contain 3–32 ASCII letters, digits or underscores and are stored in lowercase. Passwords require at least 12 characters and at most 72 UTF-8 bytes. Age and contact details are optional and private.

Under **Account settings**, save profile changes or select a platform and enter its handle. Replacing or disconnecting a handle retires its connection ID. Adding a handle alone does not collect practice data or publish a profile.

Load the `extension` directory using **Load unpacked** on `chrome://extensions` with Developer Mode enabled. The development worker uses the fixed loopback dashboard port 8080. Select **Start pairing** in the popup, approve its code under **Account settings**, then select **Finish pairing**. Only approve a code shown in your own popup. The worker can read the connected CodeOrbit username. Use **Revoke extension access** to revoke all approvals for the account. Signing out also revokes grants associated with that session.

Browser access JWTs expire after ten minutes. A rotating refresh credential permits renewal for up to seven days from sign-in. Both cookies use Secure, HttpOnly and SameSite Strict. Use the documented Chrome loopback URL for local development. Public hosting requires HTTPS. Nginx limits account request sizes and throttles sign-in, registration and pairing per client IP. The private API requires a custom request header for mutations and grants no cross-origin browser preflights.

Pairing uses an expiring three-minute device code. The worker exchanges its independent secret for a ten-minute scoped credential. It retains the credential in extension session storage. The database stores hashes of refresh, pairing-secret and extension credentials. With the optional Codeforces scope, the credential can also read practice totals and record provider-verified observations for the approved connection.

Maven runs expiry integration tests with a disposable Testcontainers PostgreSQL service by default. To use an existing dedicated **test** database, set `CODEORBIT_TEST_DB_URL`, `CODEORBIT_TEST_DB_USER` and `CODEORBIT_TEST_DB_PASSWORD`. The test context applies migrations to that database.

## Import public practice

Sign in, save a Codeforces handle, then choose **Import public practice data**. Each refresh reads the public profile rating and scans up to 50 recent public submissions across two pages. The dashboard shows the source, last successful sync, coverage, accepted submissions and distinct problems identified across successful imports for that connection. Missing ratings display as unknown. Refreshes are limited to one per minute per CodeOrbit user. A failed refresh preserves previously imported data.

LeetCode, GeeksforGeeks, CodeChef and HackerRank currently support handle management only. The capability matrix records the access limitations for each. The Chrome extension supports observations on Codeforces submission detail pages.

To repeat the optional live browser check on a disposable running stack, set `CODEORBIT_LIVE_HANDLE` to a public Codeforces handle before running `./scripts/smoke.sh`. The test creates a local test account.

## Project records

- [Provider capability matrix and first metric journey](docs/provider-capabilities.md)
- [Data flow and security boundaries](docs/architecture.md)
- [Build and verification record](docs/build-record.md)

## Practice dashboard

Sign in to see overall distinct platform problems and accepted submissions. Open a platform breakdown with a tap, click or the keyboard to inspect difficulty, topic and language counts. Identified solves span saved handles on the same platform. The card identifies the current handle and the most recent successful snapshot for that handle. Snapshots older than 24 hours display as stale.

Catalog completion requires a matching solved numerator and catalog denominator from the same snapshot within the last 24 hours. The live Codeforces adapter currently supplies problem ratings and a partial submission history. Activity uses the profile time zone, preserves provider-only dates and shows 20 entries per page.

The dashboard acceptance fixture is for a disposable test database only. CI loads `web/e2e/fixtures/dashboard.sql` after migration V4 and runs the browser suite with `CODEORBIT_DASHBOARD_FIXTURE=1`.

## Record an accepted Codeforces submission

Connect the Codeforces handle in Account settings. Start pairing from the extension popup. In the dashboard, enter the code and select **Record accepted submissions** for that handle before approving. Finish pairing, choose **Enable Codeforces**, and grant Chrome access to Codeforces. Open or reload the submission detail page while signed in to that coding account.

The worker checks the active document and account. The API checks the exact submission ID against up to 50 recent submissions for that handle in the specified contest. A solo accepted verdict supplies the problem, language and timestamp. Open the popup to see your counts and the most recent result. If verification fails, check the handle and open the detail page again. **Disable Codeforces** removes host access. Dashboard revocation or sign-out invalidates the associated authorization.

Source archiving is unavailable for this adapter. The supported provider response contains submission metadata only. The extension never reads the editor or queues source code.

For the browser fixtures, stop the local stack so port 8080 is free, then run `npm --prefix web run test:observations`. For the optional live-verdict check against a disposable running stack, set `CODEORBIT_LIVE_CAPTURE_HANDLE` to a public handle with a recent solo acceptance and run `npm --prefix web run test:extension`. That test supplies a synthetic account header and uses the real provider verdict.

## Configure GitHub solution archives

Register a GitHub App with repository **Contents — Read and write** and the default metadata access. Set its authorization callback to the exact dashboard origin followed by `/github/callback`. For local development this is `http://127.0.0.1:8080/github/callback`. Use HTTPS on a hosted dashboard. Leave the installation setup URL empty. CodeOrbit lists installations through the authorized user's session.

Set the GitHub App ID, slug, OAuth client ID, client secret, callback and private key in the backend environment using the names in `.env.example`. For `CODEORBIT_GITHUB_PRIVATE_KEY`, convert the downloaded PEM with `openssl pkcs8 -topk8 -nocrypt -in app.pem -outform DER | base64 -w0`. Generate a separate `CODEORBIT_ARCHIVE_KEY` with `openssl rand -base64 32`. Keep both keys in the deployment's secret storage and retain the archive key across restarts so pending work and connected accounts remain readable.

In Account settings, connect GitHub. Use the creation link for a new repository if needed, initialize its branch, and install the app on the selected repository. Review its name, visibility and existing branch before enabling uploads. A destination change invalidates previous archive grants and cancels pending uploads. The dashboard shows each request's state and the commit on success.

Archiving becomes available in the extension for an adapter that can retrieve the accepted revision for the approved coding account. The current production Codeforces API integration supplies verdicts and metadata only. The test suite exercises the complete save and delivery path with a test-only accepted-source provider and a simulated GitHub installation.
