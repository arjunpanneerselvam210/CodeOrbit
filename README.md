# Social profiles

Search for users from the top bar, manage followers and follow requests in Friends, and configure profile privacy and location in Settings. `/u/<username>` is the shareable profile; a private profile reveals basic identity and counts only to strangers.

# CodeOrbit

CodeOrbit brings coding activity, goals and accepted-solution GitHub sync into one dashboard. It includes a private submission history, activity heatmap, notifications, a browser extension and an optional public portfolio. Platform statistics and tracked CodeOrbit submissions are shown separately.

## Screenshots

Add dashboard, analytics and public portfolio screenshots here.

## Local setup

Requirements: Java 17, Node.js 22, Docker Compose and Chrome. Copy `.env.example` to `.env`, set `POSTGRES_USER` and `POSTGRES_PASSWORD`, and generate separate `JWT_SECRET` and `GITHUB_ENCRYPTION_KEY` values with `openssl rand -base64 32`. Keep your existing secrets and database volume between restarts.

```sh
cp -n .env.example .env
docker compose -f docker-compose.dev.yml up -d
set -a; . ./.env; set +a
cd backend
./mvnw spring-boot:run
```

In a second terminal:

```sh
cd frontend
npm ci
npm run dev
```

Open [CodeOrbit](http://localhost:5173). The backend runs on port 8080. Register and sign in; password-reset links are printed in the development backend log by default. To deliver them by email, configure `RESET_DELIVERY=smtp`, `RESET_MAIL_FROM`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, and `SMTP_PASSWORD` in `.env`; adjust `SMTP_AUTH` and `SMTP_STARTTLS` for your provider. Set `FRONTEND_URL` (or `COMPOSE_FRONTEND_URL` for the full Compose stack) to the address recipients use. SMTP requires a mail provider and has not been live-tested without one. Do not use log delivery in production. The local database is persistent in the Compose volume. `schema.sql` creates missing tables, and Hibernate validates the schema; back up existing data before upgrades.

For hosts that block SMTP, the Brevo HTTPS API is also supported: set `RESET_DELIVERY=brevo`, `RESET_MAIL_FROM` to your verified sender address, and `BREVO_API_KEY` to a Brevo API key. Keep the key in local or hosting-provider secrets, not Git. This path has mock tests and requires a real provider account for delivery verification.

## Docker Compose

With `.env` configured, `docker compose up --build` starts PostgreSQL, the backend and the frontend at `http://localhost:8081`. The API is also available at `http://localhost:8080`. To change the browser origin set `COMPOSE_FRONTEND_URL`; for a reverse proxy and production guidance see [DEPLOYMENT.md](DEPLOYMENT.md). The Compose application stack has not been tested in every environment; the database-only development file is provided separately.

## Environment variables

| Variable | Purpose |
| --- | --- |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | PostgreSQL credentials; keep private. |
| `DB_URL` | Local JDBC URL; Compose overrides the database hostname. |
| `JWT_SECRET` | Stable Base64-encoded signing key. |
| `FRONTEND_URL` | Allowed frontend origin and OAuth redirect destination. |
| `COMPOSE_FRONTEND_URL` | Frontend origin for the full Compose stack. |
| `ADDITIONAL_FRONTEND_ORIGIN` | Optional extra browser origin allowed by CORS; local verification uses `http://localhost:5173`. |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET` | GitHub OAuth App credentials. |
| `GITHUB_CALLBACK_URL` | GitHub OAuth callback URL. |
| `GITHUB_ENCRYPTION_KEY` | Stable Base64-encoded 32-byte token-encryption key. |
| `EXTENSION_ORIGIN` | Exact allowed Chrome extension origin. |
| `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` | Web Push keys and contact URI. |
| `UPLOAD_DIR` | Optional persistent avatar storage directory. |
| `VITE_API_URL` | Optional frontend API base, including `/api`; Compose uses `/api`. |

## GitHub and notifications

Create a GitHub OAuth App in GitHub settings. For local development use homepage `http://localhost:5173` and callback `http://localhost:8080/api/github/callback`; set the matching values in `.env`. Connect GitHub in CodeOrbit and select a writable repository. Public portfolio solution links are displayed only when GitHub confirms the repository is public; failures or rate limits hide those links.

Generate VAPID keys using a trusted tool such as `npx web-push generate-vapid-keys`, set the values and `VAPID_SUBJECT`, then restart the backend. In Settings, choose the local time zone, enable push and grant browser notification permission. Keep the VAPID private key secret.

## Chrome extension

Open `chrome://extensions`, enable Developer mode, select **Load unpacked**, and choose this project's `chrome-extension` directory. Set `EXTENSION_ORIGIN` to the extension's exact origin in `.env` and restart the backend. Open its popup and sign in to CodeOrbit. See [extension setup and platform limitations](chrome-extension/README.md), including production URL changes.

## Public portfolio

Open **Public Profile** in CodeOrbit to set visibility and preview the saved settings. A private profile returns 404 to anonymous visitors. When enabled, share `/u/<username>`. Email, phone, tokens and submission source are not included in the public API. Imported platform counts and tracked submissions differ; public statistics currently use tracked submissions.

## Tests

```sh
cd backend && ./mvnw test
cd ../frontend && npm ci && npm run build
cd ../chrome-extension && npm test
```

The backend tests use isolated H2 data. For PostgreSQL tests, point the Spring datasource variables at a disposable database; tests create and drop tables. A manual development-only submission form is available only with `VITE_ENABLE_TEST_SUBMISSIONS=true` and should be used with test accounts.

See [known limitations](KNOWN_LIMITATIONS.md), [project context](PROJECT_CONTEXT.md), [implementation status](IMPLEMENTATION_STATUS.md), and [technical decisions](TECHNICAL_DECISIONS.md).
