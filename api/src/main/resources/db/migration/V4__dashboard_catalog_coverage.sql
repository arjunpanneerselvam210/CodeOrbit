-- Both counts must describe exactly the same provider catalog in this snapshot.
ALTER TABLE platform_snapshot ADD COLUMN catalog_solved integer,
    ADD COLUMN catalog_size integer,
    ADD CHECK ((catalog_solved IS NULL AND catalog_size IS NULL) OR
        (catalog_solved IS NOT NULL AND catalog_size IS NOT NULL AND catalog_size > 0
         AND catalog_solved BETWEEN 0 AND catalog_size));
CREATE INDEX submission_owner_platform ON submission(owner,platform);
