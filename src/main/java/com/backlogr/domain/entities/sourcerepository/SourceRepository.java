package com.backlogr.domain.entities.sourcerepository;

import com.backlogr.domain.entities.BaseEntity;
import com.backlogr.domain.enums.Provider;
import com.backlogr.domain.enums.RepositoryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

/**
 * A code repository connected to a workspace as a source for indexing and profiling, so its
 * Repository Profile / context can ground the workspace's Work Item AI. Named SourceRepository
 * (rather than Repository) to avoid colliding with the Panache {@code *Repository} DAO convention.
 */
@Entity
@Table(
    name = "repositories",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_repository_workspace_provider_external",
        columnNames = {"workspace_id", "provider", "external_repository_id"}
    )
)
public class SourceRepository extends BaseEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    public UUID workspaceId;

    @Column(name = "added_by", updatable = false)
    public UUID addedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public Provider provider;

    @Column(name = "external_repository_id", nullable = false)
    public String externalRepositoryId;

    @Column(nullable = false)
    public String name;

    @Column(nullable = false)
    public String organization;

    @Column(name = "project_reference")
    public String projectReference;

    @Column(name = "default_branch")
    public String defaultBranch;

    @Column(name = "remote_url", nullable = false)
    public String remoteUrl;

    @Column(name = "web_url")
    public String webUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public RepositoryStatus status;
}
