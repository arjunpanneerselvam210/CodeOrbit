ALTER TABLE platform_capability DROP CONSTRAINT platform_capability_availability_check;
ALTER TABLE platform_capability ADD CHECK (availability IN ('UNAVAILABLE','PLANNED','AVAILABLE'));
UPDATE platform_capability SET availability='AVAILABLE', detail='Public rating and recent identified solo submissions from the official Codeforces API.' WHERE slug='codeforces';
ALTER TABLE platform_link ADD UNIQUE (id,owner,platform), ADD COLUMN last_attempt timestamptz, ADD COLUMN sync_failed boolean NOT NULL DEFAULT false;

CREATE TABLE platform_problem (
 platform text REFERENCES platform_capability(slug), problem_id text, title text NOT NULL, difficulty text,
 PRIMARY KEY(platform,problem_id)
);
CREATE TABLE problem_topic (
 platform text, problem_id text, label text, PRIMARY KEY(platform,problem_id,label),
 FOREIGN KEY(platform,problem_id) REFERENCES platform_problem
);
CREATE TABLE submission (
 owner uuid NOT NULL, link_id uuid NOT NULL, platform text NOT NULL, problem_id text NOT NULL,
 submission_id text NOT NULL, language text NOT NULL, occurred_at timestamptz, provider_date date,
 provider_verified boolean NOT NULL, extension_observed boolean NOT NULL,
 PRIMARY KEY(owner,link_id,submission_id),
 FOREIGN KEY(link_id,owner,platform) REFERENCES platform_link(id,owner,platform),
 FOREIGN KEY(platform,problem_id) REFERENCES platform_problem,
 CHECK(occurred_at IS NOT NULL OR provider_date IS NOT NULL),
 CHECK(provider_verified OR extension_observed)
);
CREATE TABLE user_solve (
 owner uuid REFERENCES member, platform text, problem_id text, first_at timestamptz, first_provider_date date,
 PRIMARY KEY(owner,platform,problem_id), FOREIGN KEY(platform,problem_id) REFERENCES platform_problem
);
CREATE TABLE platform_snapshot (
 link_id uuid REFERENCES platform_link, sampled_at timestamptz, source text NOT NULL,
 coverage text NOT NULL, rating integer, reported_solved integer CHECK(reported_solved>=0),
 PRIMARY KEY(link_id,sampled_at)
);
CREATE INDEX submission_link ON submission(link_id,problem_id);

-- Scope the cooldown to the member, including across handle replacements.
ALTER TABLE member ADD COLUMN last_sync_request timestamptz;
