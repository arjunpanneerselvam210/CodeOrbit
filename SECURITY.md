# Security and deployment notes

The website keeps access tokens in memory and uses a rotating HttpOnly, SameSite=Strict refresh cookie. The cookie is Secure for HTTPS origins. Browser-extension sessions are stored separately in Chrome extension storage. Access tokens expire after one hour; refresh tokens expire after seven days. Logging out revokes the refresh-token family, while already-issued access tokens remain usable until they expire.

Public profile activity is self-reported and is not proof that a platform accepted a submission. Saving new submissions requires a connected platform account. Existing activity is retained. Problem metadata from later submissions cannot overwrite an existing shared problem; supported server-side metadata refresh remains available.

New GitHub connections request public repository access by default. The private-repository option requests the broader `repo` scope. Existing grants do not change until revoked or reconnected. Disconnecting requests revocation from GitHub; if GitHub cannot be reached, the local credential remains connected so the user can retry.

For a public deployment, configure a real HTTPS frontend and backend origin, run with `SPRING_PROFILES_ACTIVE=prod`, set unique production JWT and GitHub encryption keys, configure a real database password and email delivery, and register the deployed GitHub OAuth callback. The configured frontend origins must exactly match the browser origins because refresh and logout validate the Origin header. The browser extension also needs a production build configured for that host. Do not expose the database port publicly.

Before deployment, verify that login, refresh, logout, email verification, password reset, extension submission capture, GitHub connect/disconnect, and privacy settings work over HTTPS. Confirm that the frontend's Content Security Policy allows only the intended resources and that backups and a recovery procedure are in place. Hosting and a production domain have not been configured by this project.

Rate limits are currently held in memory and are not shared across backend instances. Reset delivery and public platform data depend on external services. These limits and dependencies need operational monitoring in a production environment. See `KNOWN_LIMITATIONS.md` for integration-specific limitations.
