# Phase 1 technical decisions

- **Sessions.** Access tokens last one hour. Signed refresh tokens last seven days. Both carry a purpose claim and a fingerprint derived from the stored BCrypt hash. Changing the password invalidates existing tokens. The browser persists the session locally and shares an in-flight refresh across concurrent requests.
- **Logout.** The browser discards the signed tokens on logout. A previously copied token can remain valid until expiry or a password change. This approach fits the three-table Phase 1 schema.
- **Account identity.** Email addresses are trimmed and lowercased. Usernames keep the entered case and accept 3–20 ASCII letters, digits or underscores. Phone is optional at registration and editable later. BCrypt inputs are limited to 72 UTF-8 bytes.
- **Recovery.** Links contain a random, URL-safe secret. PostgreSQL stores its SHA-256 hash. The development backend writes the link to its console. Its 30-minute lifetime and transactional consumption apply across repeated requests. The forgot-password response is the same for registered and unknown addresses.
- **Avatars.** The backend verifies the decoded image format and uses a generated filename. PNG, JPEG and WebP are supported up to 2 MiB and 16 megapixels. The pixel limit bounds decoding memory. Uploads are served through the authenticated owner endpoint. Replacing an avatar retires the previous file after commit.
- **Testing.** H2 lets the default automated suite run independently. The same suite also runs against a disposable PostgreSQL database. Browser verification uses a separate account and database so the development database starts empty.
- **Presentation.** The theme defaults to dark and persists locally. The signed-in Settings page edits private profile details. Public Profile and the remaining later-phase items show placeholders. The extension is represented by its README.

## Phase 2

- Connecting checks the public username and performs the first import for Codeforces and LeetCode. A missing username or unreachable public API leaves the connection form open. The other three platforms store a profile link and explicitly report unavailable data and verification.
- `last_sync_attempt_at` enforces the cooldown even when the previous request failed. `last_synced_at` records the last successful import. A failed refresh returns the account with `connectionStatus=ERROR`, a readable reason and the previous successful counts. A cooldown violation returns HTTP 429. Account row locks serialize sync, verification and disconnect.
- Profile verification uses a random per-connection code. Codeforces checks the first name and organization. LeetCode checks the public bio. Verification and connection status are stored independently. A profile link alone establishes no ownership.
- Codeforces counts each contest ID and problem index once, with the problem-set name as a fallback for entries without a contest ID. Any submission counts toward attempted. An OK verdict counts toward solved. LeetCode counts come directly from the accepted-submission statistics grouped by difficulty. Missing metrics remain null. The adapters use fixed platform hosts and five-second connection and ten-second read timeouts.

## Phase 3

- Store the platform on each submission to enforce the database key `(user_id, platform, external_submission_id)`. Replays return the original row with `duplicate=true` and `newUniqueProblem=false`. They cannot change problem metadata, source or counters.
- Store each event, unique-solve update and daily count in one transaction. The user lock serializes simultaneous events for one owner. Conflict-safe problem insertion and a problem row lock coordinate creation and topic updates across users.
- Keep source verbatim. Hash UTF-8 code with SHA-256 after normalizing line endings and trimming trailing whitespace on each line and at the end of the file. Leading indentation stays significant.
- Count accepted events in `accepted_count` and other completed attempts in `attempted_count`. Their sum gives the total recorded activity. Store UTC instants and assign the activity day using the owner timezone at ingestion. Backdated imports may move `first_accepted_at` earlier.
- History uses a parameterized JPQL projection, a sort allowlist, and submission ID as a pagination tie-breaker. Source is available only in the owner’s detail response.
- Codeforces import reads the latest 50 submissions and shares the existing statistics cooldown. Each completed event uses the regular write logic in its own transaction. A later retry can finish after a partial import. Entries awaiting a verdict are skipped. Imported rows have null code, hash and difficulty. Unknown tags are ignored, and unrecognized final verdicts map to OTHER.
- A metadata-only event and a later code-bearing replay have the same identity. Phase 3 leaves that event unchanged. Future source enrichment for an already imported event will need an explicit policy.

## Phase 4

- GitHub OAuth state uses a signed, purpose-specific JWT with a random ID and a ten-minute expiry. A hashed, one-use state row prevents callback replay. Existing password changes invalidate outstanding state.
- Tokens use AES-256-GCM with a fresh nonce. A separate environment key is required and is never returned to the frontend.
- A sync record retains the selected repository and the chosen path. A successful source write is recorded before README retry handling. README entries contain a submission marker so retries preserve earlier notes and avoid duplicate sections.
- The sync history keeps repository metadata after GitHub disconnect. An explicit reconnect and repository selection are required to retry disconnected records.
