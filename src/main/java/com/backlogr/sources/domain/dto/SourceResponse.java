package com.backlogr.sources.domain.dto;

import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderResourceType;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.sources.domain.SourceStatus;

import java.time.Instant;
import java.util.UUID;

public record SourceResponse(
    UUID id,
    UUID workspaceId,
    Provider provider,
    ProviderResourceType sourceType,
    String name,
    String organization,
    String projectReference,
    String defaultBranch,
    String remoteUrl,
    String webUrl,
    SourceStatus status,
    UUID indexJobId,
    String indexedRevision,
    CodeIntelligenceContracts.IndexFailure failure,
    Instant addedAt
) {}
