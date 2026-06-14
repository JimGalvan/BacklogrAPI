package com.backlogr.repository.sourcerepository;

import com.backlogr.domain.entities.sourcerepository.SourceRepository;
import com.backlogr.domain.enums.Provider;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class SourceRepositoryRepository implements PanacheRepository<SourceRepository> {

    public List<SourceRepository> findByWorkspaceId(UUID workspaceId) {
        return find("workspaceId", workspaceId).list();
    }

    public Optional<SourceRepository> findByIdAndWorkspaceId(UUID id, UUID workspaceId) {
        return find("id = ?1 and workspaceId = ?2", id, workspaceId).firstResultOptional();
    }

    public boolean existsByWorkspaceIdAndProviderAndExternalRepositoryId(UUID workspaceId, Provider provider, String externalRepositoryId) {
        return count("workspaceId = ?1 and provider = ?2 and externalRepositoryId = ?3", workspaceId, provider, externalRepositoryId) > 0;
    }
}
