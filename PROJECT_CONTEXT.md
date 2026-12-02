# CodeOrbit project context

The product will unify coding profiles, analytics and accepted-solution sync across five coding platforms. Account management imports public statistics from Codeforces and LeetCode.

## Architecture

The React 18 frontend uses Vite, JavaScript, React Router, Tailwind, Lucide icons and Axios. Auth and theme are the two React contexts. Protected routes share the nine-item sidebar, top bar and account menu. The sign-in, registration, recovery and profile screens use the supplied dark indigo design references. My Platforms manages linked accounts. The dashboard and future navigation destinations have placeholders.

The Java 17 and Spring Boot 3 backend uses controllers, services and JPA repositories organized under `auth`, `user`, `config` `common` and `platform`. Spring Security validates bearer access tokens. Controllers obtain the private resource owner from the authenticated principal. The error body contains `timestamp`, `status` and `message`. Validation failures include field names.

## PostgreSQL relationships

| Table | Relationship and behavior |
| --- | --- |
| `users` | Unique username and normalized email. Stores BCrypt password hash, timezone, timestamps and optional phone. |
| `user_profiles` | Each user receives one profile in the registration transaction. A unique, required foreign key enforces one profile per user. Stores bio, avatar filename, links and portfolio visibility defaults. |
| `password_reset_tokens` | A user can request multiple time-limited links. Stores token hash, expiration and used flag. A successful password change invalidates outstanding links. |
| `platform_accounts` | Each user can link one username per platform. The required user foreign key and unique user/platform pair enforce ownership and uniqueness. Stores a challenge code, verification and connection status, nullable imported counts, latest attempt time, successful import time and error. |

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

Private routes require an access JWT in the Authorization header. JSON fields use camelCase. Dates are stored as instants. Environment variables provide secrets and connection settings. The extension has its own top-level directory for Phase 5.
