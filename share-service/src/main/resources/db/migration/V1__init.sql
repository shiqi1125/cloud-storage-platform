CREATE TABLE share_links (
    id             UUID PRIMARY KEY,
    tenant_id      UUID        NOT NULL,
    file_id        UUID        NOT NULL,
    token_hash     CHAR(64)    NOT NULL UNIQUE,
    permission     VARCHAR(16) NOT NULL,
    password_hash  VARCHAR(100),
    expires_at     TIMESTAMPTZ,
    max_downloads  INT,
    download_count INT         NOT NULL DEFAULT 0,
    created_by     UUID        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at     TIMESTAMPTZ
);
CREATE INDEX share_links_file_idx ON share_links (tenant_id, file_id);
