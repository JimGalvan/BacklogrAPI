package com.backlogr.domain.model;

import com.backlogr.domain.enums.ProviderResourceType;
import java.util.Map;

public record DiscoveredResource(
        String externalId,
        ProviderResourceType type,
        String displayName,
        String reference,
        Map<String, Object> metadata) {}
