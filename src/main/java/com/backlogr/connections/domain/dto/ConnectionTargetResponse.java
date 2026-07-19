package com.backlogr.connections.domain.dto;

import com.backlogr.connections.domain.ConnectionTargetStatus;
import com.backlogr.connections.domain.ConnectionTargetType;

import java.util.UUID;

public record ConnectionTargetResponse(
        UUID id,
        UUID connectionId,
        String externalTargetId,
        ConnectionTargetType targetType,
        String displayName,
        ConnectionTargetStatus status
) {}
