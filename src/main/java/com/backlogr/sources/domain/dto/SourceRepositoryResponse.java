package com.backlogr.sources.domain.dto;

import com.backlogr.connections.domain.Provider;
import com.backlogr.sources.domain.RepositoryStatus;

import java.time.Instant;
import java.util.UUID;

public record SourceRepositoryResponse(
    UUID id,
    UUID workspaceId,
    Provider provider,
    String name,
    String organization,
    String projectReference,
    String defaultBranch,
    String remoteUrl,
    String webUrl,
    RepositoryStatus status,
    Instant addedAt
) {}
