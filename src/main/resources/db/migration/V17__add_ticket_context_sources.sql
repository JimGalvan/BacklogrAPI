CREATE TABLE ticket_context_sources (
    id               UUID                     NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    last_modified_at TIMESTAMP WITH TIME ZONE NOT NULL,
    ticket_id        UUID                     NOT NULL,
    source_id        UUID                     NOT NULL,
    added_by         UUID,
    CONSTRAINT pk_ticket_context_sources PRIMARY KEY (id),
    CONSTRAINT uq_ticket_context_source UNIQUE (ticket_id, source_id),
    CONSTRAINT fk_ticket_context_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_context_source FOREIGN KEY (source_id) REFERENCES sources (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_context_added_by FOREIGN KEY (added_by) REFERENCES users (id) ON DELETE SET NULL
);
