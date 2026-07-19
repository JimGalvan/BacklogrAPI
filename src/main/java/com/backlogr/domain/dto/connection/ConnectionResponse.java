package com.backlogr.domain.dto.connection;

import com.backlogr.domain.enums.AuthMethod;
import com.backlogr.domain.enums.ConnectionStatus;
import com.backlogr.domain.enums.Provider;

import java.time.Instant;
import java.util.UUID;

public record ConnectionResponse(
        UUID id,
        Provider provider,
        AuthMethod authMethod,
        ConnectionStatus status,
        String externalIdentity,
        Instant credentialExpiry,
        Instant connectedAt,
        Instant updatedAt
) {}
