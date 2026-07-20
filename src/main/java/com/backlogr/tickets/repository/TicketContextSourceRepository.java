package com.backlogr.tickets.repository;

import com.backlogr.tickets.domain.TicketContextSource;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class TicketContextSourceRepository implements PanacheRepository<TicketContextSource> {

    public List<TicketContextSource> findByTicketId(UUID ticketId) {
        return find("ticketId", ticketId).list();
    }

    public List<UUID> findSourceIdsByTicketId(UUID ticketId) {
        return findByTicketId(ticketId).stream().map(link -> link.sourceId).toList();
    }

    public void deleteByTicketId(UUID ticketId) {
        delete("ticketId", ticketId);
    }
}
