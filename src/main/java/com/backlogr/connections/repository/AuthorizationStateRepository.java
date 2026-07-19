package com.backlogr.connections.repository;

import com.backlogr.connections.domain.AuthorizationState;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;

@ApplicationScoped
public class AuthorizationStateRepository implements PanacheRepository<AuthorizationState> {
    public Optional<AuthorizationState> findByTokenHash(String tokenHash) {
        return find("tokenHash", tokenHash).firstResultOptional();
    }
}
