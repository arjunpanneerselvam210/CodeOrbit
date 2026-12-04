# Deployment notes

No AWS resources are created by this project. A simple future deployment is an EC2 instance running Docker Compose behind an HTTPS reverse proxy, with managed RDS PostgreSQL, persistent avatar storage and regular database backups. Restrict database and backend access, provide a domain and certificate, and rotate and back up secrets safely.

Set `DB_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `JWT_SECRET`, `FRONTEND_URL`, `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `GITHUB_CALLBACK_URL`, `GITHUB_ENCRYPTION_KEY`, `EXTENSION_ORIGIN`, `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT`, and a persistent `UPLOAD_DIR` as appropriate. Keep secrets out of Git and logs. Register the exact public GitHub OAuth callback. HTTPS is required for Web Push and should be used for OAuth and all authenticated traffic. Configure the extension's API origin and host permissions before distributing it. Review the Compose port bindings and proxy configuration for the chosen deployment.

This deployment path is a recommendation, not a tested production rollout.
