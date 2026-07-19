package com.backlogr.domain.dto.provider;

import com.backlogr.domain.enums.Provider;
import com.backlogr.domain.enums.ProviderAvailability;
import com.backlogr.domain.enums.ProviderCapability;
import com.backlogr.domain.enums.ProviderResourceType;

import java.util.Set;

public record ProviderResponse(
        Provider provider,
        String displayName,
        ProviderAvailability availability,
        Set<ProviderCapability> capabilities,
        Set<ProviderResourceType> supportedResourceTypes,
        boolean readOnly
) {}
