package com.backlogr.workspaces.domain.dto;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceMemberResponse(
    UUID userId,
    String email,
    String name,
    Instant joinedAt
) {}
