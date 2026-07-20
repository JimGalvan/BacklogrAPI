package com.backlogr.sources.domain;

import com.backlogr.common.BaseEntity;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderResourceType;
import com.backlogr.intelligence.code.CodeIntelligenceFailureConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

/**
 * An external source connected to a workspace for indexing and profiling — a code repository,
 * a Figma project, etc. — so its context can ground the workspace's Work Item AI.
 * {@link #sourceType} says what kind of source this is; type-specific fields
 * (organization, projectReference, defaultBranch, remoteUrl) are nullable and only
 * populated where they apply.
 */
@Entity
@Table(
    name = "sources",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_source_workspace_provider_external",
        columnNames = {"workspace_id", "provider", "external_source_id"}
    )
)
public class Source extends BaseEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    public UUID workspaceId;

    @Column(name = "added_by", updatable = false)
    public UUID addedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public Provider provider;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false)
    public ProviderResourceType sourceType;

    @Column(name = "external_source_id", nullable = false)
    public String externalSourceId;

    @Column(nullable = false)
    public String name;

    @Column
    public String organization;

    @Column(name = "project_reference")
    public String projectReference;

    @Column(name = "default_branch")
    public String defaultBranch;

    @Column(name = "remote_url")
    public String remoteUrl;

    @Column(name = "web_url")
    public String webUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public SourceStatus status;

    @Column(name = "index_job_id")
    public UUID indexJobId;

    @Column(name = "indexed_revision")
    public String indexedRevision;

    @Enumerated(EnumType.STRING)
    @Column(name = "index_failure_code")
    public CodeIntelligenceFailureConstants.Code indexFailureCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "index_failure_stage")
    public CodeIntelligenceFailureConstants.Stage indexFailureStage;

    @Column(name = "index_failure_message", length = 500)
    public String indexFailureMessage;

    @Column(name = "index_failure_can_retry")
    public Boolean indexFailureCanRetry;
}
