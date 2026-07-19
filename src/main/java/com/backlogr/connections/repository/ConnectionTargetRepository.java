package com.backlogr.connections.repository;

import com.backlogr.connections.domain.ConnectionTarget;
import com.backlogr.connections.domain.ConnectionTargetStatus;
import com.backlogr.connections.domain.Provider;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ConnectionTargetRepository implements PanacheRepository<ConnectionTarget> {

    public List<ConnectionTarget> findOwnedByConnectionId(UUID connectionId, UUID userId) {
        return list("connection.id = ?1 and connection.user.id = ?2", connectionId, userId);
    }

    public Optional<ConnectionTarget> findOwnedById(UUID id, UUID userId) {
        return find("id = ?1 and connection.user.id = ?2", id, userId).firstResultOptional();
    }

    public long countActiveByUserAndProvider(UUID userId, Provider provider) {
        return count("connection.user.id = ?1 and connection.provider = ?2 and status = ?3",
                userId, provider, ConnectionTargetStatus.ACTIVE);
    }
}
