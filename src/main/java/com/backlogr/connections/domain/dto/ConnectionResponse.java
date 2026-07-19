package com.backlogr.connections.domain.dto;

import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.domain.Provider;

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
