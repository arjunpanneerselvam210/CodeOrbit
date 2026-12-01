CREATE TABLE github_oauth (
 session_id uuid PRIMARY KEY REFERENCES web_session ON DELETE CASCADE,
 state_hash text UNIQUE NOT NULL, verifier text NOT NULL, expires timestamptz NOT NULL
);
CREATE TABLE github_connection (
 owner uuid PRIMARY KEY REFERENCES member, github_id bigint NOT NULL, login text NOT NULL,
 user_token bytea NOT NULL, version uuid NOT NULL, installation bigint, repository bigint,
 full_name text, branch text, visibility text,
 CHECK ((installation IS NULL AND repository IS NULL AND full_name IS NULL AND branch IS NULL AND visibility IS NULL)
 OR (installation IS NOT NULL AND repository IS NOT NULL AND full_name IS NOT NULL AND branch IS NOT NULL AND visibility IS NOT NULL))
);
CREATE TABLE archive_job (
 id uuid PRIMARY KEY, owner uuid NOT NULL, link_id uuid NOT NULL, submission_id text NOT NULL,
 binding uuid NOT NULL, installation bigint NOT NULL, repository bigint NOT NULL,
 branch text NOT NULL, path text NOT NULL, source bytea, state text NOT NULL DEFAULT 'pending',
 attempts integer NOT NULL DEFAULT 0, available_at timestamptz NOT NULL DEFAULT now(),
 created_at timestamptz NOT NULL DEFAULT now(), commit_sha text, detail text,
 FOREIGN KEY(owner,link_id,submission_id) REFERENCES submission(owner,link_id,submission_id),
 UNIQUE(binding,link_id,submission_id),
 CHECK(state IN ('pending','synced','failed','disconnected')),
 CHECK ((state='pending')=(source IS NOT NULL))
);
CREATE UNIQUE INDEX archive_destination ON archive_job(repository,branch,lower(path));
CREATE INDEX archive_pending ON archive_job(available_at) WHERE state='pending';
ALTER TABLE extension_pair ADD COLUMN archive_binding uuid;
ALTER TABLE extension_grant ADD COLUMN archive_binding uuid;
