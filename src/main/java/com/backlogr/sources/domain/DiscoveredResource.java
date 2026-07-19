package com.backlogr.sources.domain;

import com.backlogr.connections.domain.ProviderResourceType;
import java.util.Map;

public record DiscoveredResource(
        String externalId,
        ProviderResourceType type,
        String displayName,
        String reference,
        Map<String, Object> metadata) {}
