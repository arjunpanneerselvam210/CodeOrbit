CREATE TABLE member (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), username text NOT NULL UNIQUE CHECK(username = lower(username)),
 password_hash text NOT NULL, display_name text NOT NULL, email text NOT NULL, zone text NOT NULL,
 age integer CHECK(age BETWEEN 1 AND 130), contact text
);
CREATE TABLE web_session (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), owner uuid NOT NULL REFERENCES member,
 refresh_hash text UNIQUE NOT NULL, expires timestamptz NOT NULL
);
CREATE TABLE platform_link (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), owner uuid NOT NULL REFERENCES member,
 platform text REFERENCES platform_capability(slug) NOT NULL, handle text NOT NULL, active boolean NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX active_platform ON platform_link(owner,platform) WHERE active;
CREATE TABLE extension_pair (
 secret_hash text PRIMARY KEY, user_code text UNIQUE NOT NULL, expires timestamptz NOT NULL,
 session_id uuid REFERENCES web_session ON DELETE CASCADE
);
CREATE TABLE extension_grant (
 token_hash text PRIMARY KEY, session_id uuid NOT NULL REFERENCES web_session ON DELETE CASCADE, expires timestamptz NOT NULL
);
