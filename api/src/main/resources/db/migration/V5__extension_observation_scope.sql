ALTER TABLE extension_pair ADD COLUMN capture_link uuid REFERENCES platform_link;
ALTER TABLE extension_grant ADD COLUMN capture_link uuid REFERENCES platform_link;
