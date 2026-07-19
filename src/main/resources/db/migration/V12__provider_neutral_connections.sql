ALTER TABLE user_integrations RENAME TO connections;

ALTER TABLE connections ADD COLUMN auth_method VARCHAR(64) NOT NULL DEFAULT 'OAUTH';
ALTER TABLE connections ADD COLUMN lifecycle_status VARCHAR(64) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE connections ADD COLUMN provider_metadata TEXT;

CREATE TABLE connection_targets (
    id                  UUID                        NOT NULL,
    created_at          TIMESTAMP WITH TIME ZONE    NOT NULL,
    last_modified_at    TIMESTAMP WITH TIME ZONE    NOT NULL,
    connection_id       UUID                        NOT NULL,
    external_target_id VARCHAR(255)                NOT NULL,
    target_type        VARCHAR(64)                 NOT NULL,
    display_name        VARCHAR(255)                NOT NULL,
    lifecycle_status    VARCHAR(64)                 NOT NULL,
    provider_metadata   TEXT,
    CONSTRAINT pk_connection_targets PRIMARY KEY (id),
    CONSTRAINT fk_connection_targets_connection FOREIGN KEY (connection_id) REFERENCES connections (id),
    CONSTRAINT uq_connection_external_target UNIQUE (connection_id, external_target_id)
);
