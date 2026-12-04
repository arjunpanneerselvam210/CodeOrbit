# Phase 9 social profile

Social profiles use viewer-aware privacy, searchable usernames, follows and requests, and post-join learning data. The public API is `/api/users/{username}/profile`; section endpoints enforce the same visibility rules.

# Current Phase 8 context

Public portfolios are available at `/u/:username`; anonymous `GET /api/users/{username}/public` returns 404 for private profiles. Owners manage visibility with `/api/users/me/visibility` and preview with `/api/users/me/portfolio-preview`. Public avatar access is subject to the same visibility check. The response is an allowlist, and GitHub solution links are included only after the GitHub API confirms that the repository is public. The profile uses CodeOrbit-tracked activity rather than merging external platform totals. `schema.sql` initializes PostgreSQL and Hibernate validates it. Docker Compose provides the complete stack; `docker-compose.dev.yml` is database-only. Earlier phase descriptions below are historical and may describe superseded behavior.

# CodeOrbit project context

The product will unify coding profiles, analytics and accepted-solution sync across five coding platforms. Account management imports public statistics from Codeforces and LeetCode.

## Architecture

The React 18 frontend uses Vite, JavaScript, React Router, Tailwind, Lucide icons and Axios. Auth and theme are the two React contexts. Protected routes share the nine-item sidebar, top bar and account menu. The sign-in, registration, recovery and profile screens use the supplied dark indigo design references. My Platforms manages linked accounts. Submissions shows private, searchable history. The dashboard and future navigation destinations have placeholders.

The Java 17 and Spring Boot 3 backend uses controllers, services and JPA repositories organized under `auth`, `user`, `config`, `common`, `platform`, `problem`, `submission` and `activity`. Spring Security validates bearer access tokens. Controllers obtain the private resource owner from the authenticated principal. The error body contains `timestamp`, `status` and `message`. Validation failures include field names.

## PostgreSQL relationships

| Table | Relationship and behavior |
| --- | --- |
| `users` | Unique username and normalized email. Stores BCrypt password hash, timezone, timestamps and optional phone. |
| `user_profiles` | Each user receives one profile in the registration transaction. A unique, required foreign key enforces one profile per user. Stores bio, avatar filename, links and portfolio visibility defaults. |
| `password_reset_tokens` | A user can request multiple time-limited links. Stores token hash, expiration and used flag. A successful password change invalidates outstanding links. |
| `platform_accounts` | Each user can link one username per platform. The required user foreign key and unique user/platform pair enforce ownership and uniqueness. Stores a challenge code, verification and connection status, nullable imported counts, latest attempt time, successful import time and error. |
| `problems` | One shared row per platform and platform problem ID. |
| `topics`, `problem_topics` | Seventeen seeded topic names. A problem can have several topics through the join table. |
| `submissions` | One event per user, platform and external submission ID. References a problem and optionally a platform account. Source code and hash are nullable for imports. Disconnecting sets the account reference to null. |
| `user_problems` | One row per user and solved problem, with the earliest known acceptance time. |
| `daily_activities` | One row per user, local calendar day and platform, holding accepted and unsuccessful attempt counts. |

Development uses Hibernate schema updates. Phone and email are private. The profile API never returns password hashes. There are no seeded dashboard metrics.

## HTTP routes

| Method | Route | Purpose |
| --- | --- | --- |
| POST | `/api/auth/register` | Create user and profile. Return session and profile. |
| POST | `/api/auth/login` | Authenticate with email and password. |
| POST | `/api/auth/refresh` | Exchange a refresh token for a session. |
| POST | `/api/auth/logout` | Acknowledge client logout. |
| POST | `/api/auth/forgot-password` | Return a generic response and create a development link for known accounts. |
| POST | `/api/auth/reset-password` | Consume a valid reset token and change password. |
| GET, PUT | `/api/users/me` | Read or edit the signed-in user’s profile. |
| PUT | `/api/users/me/password` | Verify current password and change it. |
| POST, GET | `/api/users/me/avatar` | Upload a multipart file under the field `file`, or read the owner’s image. |
| GET | `/api/users/{username}/public` | Reserved for Phase 8. Returns 404. |
| GET | `/api/platforms?page=0&size=20` | List the owner’s accounts with imported counts and verification instructions. |
| POST | `/api/platforms/connect` | Connect a platform and username. Import available counts. |
| POST | `/api/platforms/{id}/verify` | Check the public profile for the account’s challenge. |
| POST | `/api/platforms/{id}/sync` | Refresh imported statistics or return remaining cooldown minutes. |
| DELETE | `/api/platforms/{id}` | Remove the owner’s connection. |
| POST | `/api/submissions` | Store an event. Return 201 when created or 200 on replay, with `submission`, `duplicate` and `newUniqueProblem`. |
| GET | `/api/submissions` | Owner history. Filters include `search`, `platform`, `status`, `difficulty`, `language`, `topic`, `from` and `to`. Dates are inclusive ISO calendar dates. Sort by `date`, `problem` or `platform` with `direction=asc` or `desc`. Default page 0, size 20, maximum size 100. Returns `items`, `page`, `size`, `totalItems`, `totalPages`. |
| GET | `/api/submissions/filter-options` | Return the owner’s distinct languages and seeded topic names for the history filters. |
| GET | `/api/submissions/{id}` | Return submission metadata and private source code to its owner. A different owner receives 404. |
| POST | `/api/platforms/{id}/import-submissions` | Import recent Codeforces history for an owned connection. Returns counts for imported, duplicate and skipped entries. |

A direct submission requires `platform`, `platformProblemId`, `title`, `problemUrl`, `externalSubmissionId`, `language`, `status` and nonblank `sourceCode`. Optional fields are `difficulty`, `topics`, `approachNote` and `submittedAt` (ISO instant, defaults to now). For example, Codeforces contest 4 problem A uses `platformProblemId="4A"`. Use the platform’s submission ID for `externalSubmissionId`.

Private routes require an access JWT in the Authorization header. JSON fields use camelCase. Dates are stored as instants. Environment variables provide secrets and connection settings. The extension is in chrome-extension. Its first stage contains an MV3 popup, background worker, shared dialogs, and provisional Codeforces and LeetCode detail-page selectors.

## GitHub integration

Phase 4 adds `github_accounts`, `github_repositories`, `github_sync_records`, and short-lived `github_oauth_states`. Credentials are AES-GCM encrypted. The one-time OAuth state expires in ten minutes. Sync records link a submission to its repository and remain after account disconnect.

The GitHub API exposes `GET /api/github/connect`, the OAuth callback, `GET /api/github/status`, `PUT /api/github/settings`, `DELETE /api/github/disconnect`, `GET /api/github/repositories`, `POST /api/github/repository`, `POST /api/github/sync/{submissionId}`, `GET /api/github/sync-history`, `GET /api/github/summary`, and `POST /api/github/sync/{syncId}/retry`. Authenticated submission responses include an optional `sync` object. History rows expose sync status and commit links without source code.


## Phase 5 extension API changes

The backend accepts optional skipAutoSync on submission requests so an accepted submission can be saved when the user skips the GitHub push. A duplicate accepted Codeforces event previously imported without source can receive its source once when the platform and problem ID match. This preserves the submission ID and counters and lets it enter the existing GitHub sync flow. The backend accepts CORS for the single extension origin configured by EXTENSION_ORIGIN.

## Phase 6 analytics

Streaks use a `streaks` table keyed to the user. Accepted submissions recalculate a streak from distinct accepted activity days in the user's timezone; a scheduled job also refreshes streaks. New authenticated routes are `GET /api/streaks`, `/api/activity/heatmap`, and `/api/analytics/{dashboard,topics,languages,difficulty,monthly}`. Dashboard, analytics and activity pages use these tracked records and refresh on focus and once per minute. Imported counts remain separate.

LeetCode extension captures submit the displayed submission timestamp interpreted in the browser timezone. A matching accepted LeetCode replay with the same problem and source hash may correct its prior timestamp, activity bucket and first-solved time without adding a submission.

The Codeforces extension can post the visible signed-in profile count to `/api/platforms/codeforces/profile-count`. The backend only accepts a matching verified account and stores this separately from public API counts and tracked submissions. Profile totals are aggregate values, not submission histories.

## Phase 7 goals and notifications

Goals use unique tracked problems and local-day/week boundaries. Authenticated endpoints: `/api/goals`, `/api/goals/{id}`, `/api/goals/topics`, `/api/reminder-settings`, `/api/notifications`, `/api/notifications/{id}/read`, `/api/notifications/read-all`, `/api/push/config`, `/api/push/subscribe`, and `/api/push/test`. Reminder preferences and push subscriptions default to off until enabled. A minute scheduler creates notification records per local day and Web Push uses environment-provided VAPID keys.
