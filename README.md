# CodeOrbit

CodeOrbit brings a developer’s coding accounts into one profile. Phase 1 provides registration, sign-in, password recovery, a private editable profile, and the responsive application layout. Phase 2 adds platform account management and imports public Codeforces and LeetCode statistics.

## Start locally

Use JDK 17, Node.js 22 or newer, npm, and Docker with Compose. The backend includes a Maven wrapper. Run the following from the repository root.

1. On first setup, copy the environment template.

   ```sh
   cp -n .env.example .env
   openssl rand -base64 32
   ```

   Put the generated value in `JWT_SECRET` in `.env`. Choose a local `POSTGRES_PASSWORD`. Preserve these values on subsequent runs. The database is named `codeorbit`. The generated local configuration in the original checkout is already populated.

2. Start PostgreSQL.

   ```sh
   docker compose up -d
   ```

3. Start the backend in the same terminal. Export the root environment before changing directories.

   ```sh
   set -a
   . ./.env
   set +a
   cd backend
   ./mvnw spring-boot:run
   ```

4. In another terminal, start the frontend.

   ```sh
   cd frontend
   npm ci
   npm run dev
   ```

Open [CodeOrbit](http://localhost:5173). The API runs on port 8080. Use the configured frontend hostname when opening the app because CORS matches the complete origin. To use a different API origin, set `VITE_API_URL` to its base URL ending in `/api` before starting Vite. Set `FRONTEND_URL` on the backend to match the browser origin.

Register an account, open **Settings**, and edit your profile. **Forgot password?** creates a development reset link in the backend console. Open it within 30 minutes. Password changes and resets require signing in again. The extension folder is a placeholder until Phase 5.

## Connect a platform

Open **My Platforms → Connect platform**, pick the platform and enter the public username. A Codeforces or LeetCode connection imports the available counters immediately. To verify ownership, copy the generated code to the indicated public profile field, save it on the platform, and select **Verify now** in CodeOrbit. The account menu offers sync, verification and disconnect. A new import becomes available 15 minutes after the previous attempt.

Codeforces supplies unique solved and attempted counts. LeetCode’s unofficial public GraphQL endpoint supplies solved counts by difficulty. CodeChef, GeeksforGeeks and HackerRank currently support profile links. A dash marks an unavailable statistic.

## Submission history

Open **Submissions** to search titles, filter attempts, sort by date, platform or problem, and page through the results. Dates use the timezone in Settings.

For a linked Codeforces account, open **My Platforms → Actions → Import submissions**. The import reads up to 50 recent entries. Connect, statistics sync and history import share a 15-minute account cooldown. Imported history survives disconnecting the platform.

To use the manual entry form locally, run `VITE_ENABLE_TEST_SUBMISSIONS=true npm run dev` from `frontend/`. The form writes real records to the configured backend, so use a test account. The default development configuration and the production build hide the form.

## Verification

From `backend/`, run `./mvnw clean verify` with JDK 17. The default tests use an isolated H2 database. To run the same suite against PostgreSQL, point `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` at a dedicated disposable database before running the tests. The test configuration creates and drops its schema.

From `frontend/`, run `npm ci && npm run build`. The verification results and browser checklist are in [Implementation status](IMPLEMENTATION_STATUS.md).

## Local storage

PostgreSQL uses the Compose named volume. Avatars are stored in the backend working directory under `uploads/`. Set `UPLOAD_DIR` to choose another directory. Stop the application processes with Ctrl+C and use `docker compose stop` to stop the database while retaining its data.

See [Project context](PROJECT_CONTEXT.md) for the API and data model, and [Technical decisions](TECHNICAL_DECISIONS.md) for authentication and upload behavior.

## GitHub OAuth and solution sync

Create a GitHub OAuth App in GitHub settings. Set its homepage to `http://localhost:5173` and authorization callback URL to `http://localhost:8080/api/github/callback`. Add its client ID and client secret to the root `.env` as `GITHUB_CLIENT_ID` and `GITHUB_CLIENT_SECRET`. Set `GITHUB_CALLBACK_URL` to the callback URL and generate a separate AES key with `openssl rand -base64 32`, then put that value in `GITHUB_ENCRYPTION_KEY`. Keep the same encryption key across restarts and back it up securely. Restart the backend after changing the environment.

On the GitHub Sync page, connect your GitHub account and authorize the requested `repo` scope. CodeOrbit selects an existing writable `CodeOrbit` repository or creates a private one. You can select another writable repository or create a public or private repository from the page. An accepted submission with source code syncs automatically when Auto Sync is enabled. History shows failures and lets you retry. When a different solution already exists in the same language, the history row offers Keep both, Replace, or Skip.

To sync a saved accepted submission manually, send `POST /api/github/sync/{submissionId}` with an optional JSON body such as `{"conflictAction":"KEEP_BOTH"}`. Allowed actions are `KEEP_BOTH`, `REPLACE`, and `SKIP`. GitHub credentials are needed for a real account test.
