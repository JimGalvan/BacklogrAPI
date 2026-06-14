package com.backlogr.domain.dto.repository;

import com.backlogr.domain.enums.Provider;
import com.backlogr.domain.enums.RepositoryStatus;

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
