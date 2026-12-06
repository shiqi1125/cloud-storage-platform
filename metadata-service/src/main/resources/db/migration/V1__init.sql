CREATE TABLE folders (
    id          UUID PRIMARY KEY,
    tenant_id   UUID          NOT NULL,
    parent_id   UUID REFERENCES folders (id),
    name        VARCHAR(255)  NOT NULL,
    path        VARCHAR(4096) NOT NULL,   -- materialized path, e.g. /reports/2026
    created_by  UUID          NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ
);
CREATE UNIQUE INDEX folders_name_uq ON folders (tenant_id, parent_id, name) WHERE deleted_at IS NULL;
CREATE INDEX folders_path_idx ON folders (tenant_id, path text_pattern_ops);

CREATE TABLE files (
    id              UUID PRIMARY KEY,
    tenant_id       UUID          NOT NULL,
    folder_id       UUID          REFERENCES folders (id),
    folder_path     VARCHAR(4096) NOT NULL,   -- denormalized for search filters
    name            VARCHAR(255)  NOT NULL,
    content_type    VARCHAR(255)  NOT NULL,
    size_bytes      BIGINT        NOT NULL,
    sha256          CHAR(64)      NOT NULL,
    object_key      VARCHAR(1024) NOT NULL,
    storage_backend VARCHAR(32)   NOT NULL,
    version         INT           NOT NULL DEFAULT 1,
    status          VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',
    created_by      UUID          NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    deleted_at      TIMESTAMPTZ
);
CREATE UNIQUE INDEX files_name_uq ON files (tenant_id, folder_id, name) WHERE status = 'ACTIVE';
CREATE INDEX files_folder_idx ON files (tenant_id, folder_id) WHERE status = 'ACTIVE';
CREATE INDEX files_hash_idx ON files (tenant_id, sha256);
CREATE INDEX files_recent_idx ON files (tenant_id, updated_at DESC);
-- Debezium needs full row images so delete events still carry tenant_id.
ALTER TABLE files REPLICA IDENTITY FULL;

CREATE TABLE file_versions (
    id          UUID PRIMARY KEY,
    file_id     UUID          NOT NULL REFERENCES files (id) ON DELETE CASCADE,
    version     INT           NOT NULL,
    object_key  VARCHAR(1024) NOT NULL,
    size_bytes  BIGINT        NOT NULL,
    sha256      CHAR(64)      NOT NULL,
    created_by  UUID          NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (file_id, version)
);

CREATE TABLE tenant_usage (
    tenant_id   UUID PRIMARY KEY,
    used_bytes  BIGINT NOT NULL DEFAULT 0,
    quota_bytes BIGINT NOT NULL,
    file_count  BIGINT NOT NULL DEFAULT 0
);

-- Publication used by the Debezium connector (pgoutput).
CREATE PUBLICATION cloudstore_files FOR TABLE files;
