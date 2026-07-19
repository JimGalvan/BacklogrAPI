package com.backlogr.workspaces.domain.dto;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceResponse(
    UUID id,
    String name,
    UUID ownerId,
    Instant createdAt,
    Instant lastModifiedAt
) {}
