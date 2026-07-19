package com.backlogr.connections.repository;

import com.backlogr.connections.domain.Connection;
import com.backlogr.accounts.domain.User;
import com.backlogr.connections.domain.Provider;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ConnectionRepository implements PanacheRepository<Connection> {

    public List<Connection> findByUserId(UUID userId) {
        return list("user.id", userId);
    }

    public Optional<Connection> findByUserAndProvider(User user, Provider provider) {
        return find("user = ?1 and provider = ?2", user, provider).firstResultOptional();
    }

    public Optional<Connection> findByUserIdAndProvider(UUID userId, Provider provider) {
        return find("user.id = ?1 and provider = ?2", userId, provider).firstResultOptional();
    }

    public Optional<Connection> findOwnedById(UUID id, UUID userId) {
        return find("id = ?1 and user.id = ?2", id, userId).firstResultOptional();
    }


    public java.util.Optional<Connection> findByProviderAndExternalIdentity(Provider provider, String externalIdentity) {
        return find("provider = ?1 and externalIdentity = ?2", provider, externalIdentity).firstResultOptional();
    }
}
