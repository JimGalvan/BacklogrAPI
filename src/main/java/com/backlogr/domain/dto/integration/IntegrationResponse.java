package com.backlogr.domain.dto.integration;

import com.backlogr.domain.enums.Provider;
import com.backlogr.domain.enums.ProviderCapability;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record IntegrationResponse(
    UUID id,
    Provider provider,
    Set<ProviderCapability> capabilities,
    Instant connectedAt
) {}
