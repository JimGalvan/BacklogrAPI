package com.backlogr.tickets.domain;

import com.backlogr.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

@Entity
@Table(
        name = "ticket_context_sources",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_ticket_context_source",
                columnNames = {"ticket_id", "source_id"}
        )
)
public class TicketContextSource extends BaseEntity {

    @Column(name = "ticket_id", nullable = false, updatable = false)
    public UUID ticketId;

    @Column(name = "source_id", nullable = false, updatable = false)
    public UUID sourceId;

    @Column(name = "added_by", updatable = false)
    public UUID addedBy;
}
