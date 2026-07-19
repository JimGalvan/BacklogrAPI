CREATE TABLE authorization_states (
    id               UUID                        NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE    NOT NULL,
    last_modified_at TIMESTAMP WITH TIME ZONE    NOT NULL,
    user_id          UUID                        NOT NULL,
    provider         VARCHAR(64)                 NOT NULL,
    token_hash       VARCHAR(64)                 NOT NULL,
    return_path      VARCHAR(512)                NOT NULL,
    expires_at       TIMESTAMP WITH TIME ZONE    NOT NULL,
    consumed_at      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_authorization_states PRIMARY KEY (id),
    CONSTRAINT fk_authorization_states_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uq_authorization_state_hash UNIQUE (token_hash)
);
CREATE INDEX ix_authorization_state_expiry ON authorization_states (expires_at);
