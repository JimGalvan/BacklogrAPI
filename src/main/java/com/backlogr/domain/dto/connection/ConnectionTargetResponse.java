package com.backlogr.domain.dto.connection;

import com.backlogr.domain.enums.ConnectionTargetStatus;
import com.backlogr.domain.enums.ConnectionTargetType;

import java.util.UUID;

public record ConnectionTargetResponse(
        UUID id,
        UUID connectionId,
        String externalTargetId,
        ConnectionTargetType targetType,
        String displayName,
        ConnectionTargetStatus status
) {}
