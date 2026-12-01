# Data flow

Solid arrows describe the Phase 1 runtime. Dotted arrows describe later workflow boundaries.

```mermaid
flowchart LR
    W[React browser] --> N[Nginx web]
    X[Chrome extension] -. HTTPS API .-> N
    N --> A[Spring Boot API]
    A --> D[(Private PostgreSQL)]
    A -. Public provider requests .-> P[Coding platforms]
    A -. GitHub App .-> G[GitHub repository]
    A -. FCM authenticated request .-> F[Firebase Cloud Messaging]
    F -. Web Push .-> M[Mobile browser worker]
    M -. Subscription registration .-> N
```

| Boundary | Data and authentication | Retry behavior |
| --- | --- | --- |
| Browser → Nginx → API | Phase 1 exposes public GETs for platform availability and health. Spring Security denies other routes. Later, the API validates same-origin session cookies and CSRF tokens for web mutations. HTTPS terminates at Nginx in the release configuration. | Reads can be retried. Session refresh rotation and mutation transaction boundaries belong to the API. |
| Extension → Nginx → API | Later, the extension service worker presents an independent scoped credential to the API after account binding. Accepted events carry submission metadata. An explicit Save can carry source text. | An event transaction deduplicates by owner, linked account and stable submission ID. Solve uniqueness is independent of event uniqueness. |
| API → PostgreSQL | The API owns the database login. Later, private account data, sessions, activity and job state stay on the internal database network. | Flyway tracks migrations. Durable write commands rely on transactions and uniqueness constraints. |
| API → coding providers | The API sends a public handle to the documented public API where supported. Future private access must have an authorized, provider-specific flow. | Bounded reads preserve the last successful snapshot on failure. Overlapping events and totals require coverage-aware reconciliation. |
| API → GitHub | The future worker uses a short-lived installation token scoped to the selected repository. Source text crosses this boundary only after explicit archive consent and server-side authority validation. | Bind the job to the original repository and branch. Reconcile intended contents after a lost response before retrying. [Installation tokens](https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/generating-an-installation-access-token-for-a-github-app) · [Contents API](https://docs.github.com/en/rest/repos/contents#create-or-update-file-contents) |
| Browser → API → FCM | The future API authenticates subscription enrollment. A server credential authorizes delivery to FCM. A device token and minimal notification payload cross the provider boundary. | Deduplicate eligibility by target and day. Recheck completion immediately before sending. A stable notification tag can coalesce redelivery. |

Protected operations will derive the owner from the authenticated principal and verify object authorization on each request. Phase 1 uses deny-by-default routing. [OWASP authorization guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)

## Phase 2 implemented boundaries

The browser authenticates to the API with host-only Secure and HttpOnly cookies. Spring Security verifies the access JWT and checks the session row before authorizing an account operation. Each connection query uses the authenticated member ID. Profile writes use Spring Data JPA. PostgreSQL enforces unique canonical usernames and one active connection per platform and member. Nginx bounds request bodies and rate-limits the public authentication and pairing endpoints. Mutations require a custom request header and the server grants no cross-origin preflight permissions. [OWASP CSRF prevention](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html)

The popup asks its service worker to start pairing. Only a short user code reaches the popup. The signed-in dashboard approves that code for the current session. The worker exchanges its separate random secret once and stores its status-only credential in extension session storage. Logging out deletes the associated grants through a PostgreSQL foreign key. Explicit revocation removes grants across the user's sessions. [Chrome storage API](https://developer.chrome.com/docs/extensions/reference/api/storage#property-session)

## Phase 3 practice imports

An authenticated user explicitly starts an import for an active connection. The API resolves its owner, platform and handle from PostgreSQL. A per-member cooldown limits refreshes across handle replacements. Only the Codeforces adapter makes outbound requests. It fixes the HTTPS host and methods, disables redirects, limits response bytes, times out slow reads, spaces calls and bounds pagination. Reads of saved statistics use the database. [Codeforces API](https://codeforces.com/apiHelp)

After fetching, one transaction locks the active connection again and writes the catalog entries, original topic labels, accepted events, distinct solves and source snapshot. The composite foreign key binds each submission to its owner, platform and connection. PostgreSQL enforces event uniqueness per owner, connection and provider submission ID. The solve key spans connections and uses the owner, platform and original problem identifier. The earliest known instant and a provider-only calendar date are stored separately.

For Codeforces the problem key combines contest ID and index. Difficulty retains the provider's numeric rating and language and tags retain their original labels. Team submissions, other accounts, non-accepted verdicts and rows without reliable identifiers are excluded. No heuristic matches by title, language or date. Verified imports and extension observations have separate provenance flags, including when both identify the same event.

Observed counts cover all identified events retained for that connection. Each import snapshot records its own source, sample time and scan coverage. A provider-reported lifetime solved total, when supplied, remains a separate metric with its own sample time. The newest applicable sample wins even when snapshots arrive out of order. Aggregate-only snapshots create no problems or submissions. An upstream failure records a failed attempt while preserving the last successful data.
