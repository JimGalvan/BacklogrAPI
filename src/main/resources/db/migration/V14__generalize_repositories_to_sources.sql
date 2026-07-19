-- Repositories generalize to Sources: a workspace can connect different kinds of external
-- sources (code repository, design project, ...). Table rebuild instead of ALTER so the
-- same script works on both SQLite (dev/test) and PostgreSQL.

CREATE TABLE sources (
    id               UUID                     NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    last_modified_at TIMESTAMP WITH TIME ZONE NOT NULL,
    workspace_id     UUID                     NOT NULL,
    added_by         UUID,
    provider         VARCHAR(255)             NOT NULL,
    source_type      VARCHAR(255)             NOT NULL,
    external_source_id VARCHAR(255)           NOT NULL,
    name             VARCHAR(255)             NOT NULL,
    organization     VARCHAR(255),
    project_reference VARCHAR(255),
    default_branch   VARCHAR(255),
    remote_url       TEXT,
    web_url          TEXT,
    status           VARCHAR(255)             NOT NULL,
    CONSTRAINT pk_sources PRIMARY KEY (id),
    CONSTRAINT uq_source_workspace_provider_external UNIQUE (workspace_id, provider, external_source_id),
    CONSTRAINT fk_sources_workspace FOREIGN KEY (workspace_id) REFERENCES workspaces (id),
    CONSTRAINT fk_sources_added_by  FOREIGN KEY (added_by)     REFERENCES users (id) ON DELETE SET NULL
);

INSERT INTO sources (
    id, created_at, last_modified_at, workspace_id, added_by, provider, source_type,
    external_source_id, name, organization, project_reference, default_branch,
    remote_url, web_url, status
)
SELECT
    id, created_at, last_modified_at, workspace_id, added_by, provider, 'REPOSITORY',
    external_repository_id, name, organization, project_reference, default_branch,
    remote_url, web_url, status
FROM repositories;

DROP TABLE repositories;
