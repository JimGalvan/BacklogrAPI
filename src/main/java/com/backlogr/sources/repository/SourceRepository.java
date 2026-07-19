package com.backlogr.sources.repository;

import com.backlogr.connections.domain.Provider;
import com.backlogr.sources.domain.Source;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class SourceRepository implements PanacheRepository<Source> {

    public List<Source> findByWorkspaceId(UUID workspaceId) {
        return find("workspaceId", workspaceId).list();
    }

    public Optional<Source> findByIdAndWorkspaceId(UUID id, UUID workspaceId) {
        return find("id = ?1 and workspaceId = ?2", id, workspaceId).firstResultOptional();
    }

    public boolean existsByWorkspaceIdAndProviderAndExternalSourceId(UUID workspaceId, Provider provider, String externalSourceId) {
        return count("workspaceId = ?1 and provider = ?2 and externalSourceId = ?3", workspaceId, provider, externalSourceId) > 0;
    }
}
