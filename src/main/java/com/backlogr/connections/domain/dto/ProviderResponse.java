package com.backlogr.connections.domain.dto;

import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderAvailability;
import com.backlogr.connections.domain.ProviderCapability;
import com.backlogr.connections.domain.ProviderResourceType;

import java.util.Set;

public record ProviderResponse(
        Provider provider,
        String displayName,
        ProviderAvailability availability,
        Set<ProviderCapability> capabilities,
        Set<ProviderResourceType> supportedResourceTypes,
        boolean readOnly
) {}
