package com.backlogr.connections.domain;

import com.backlogr.connections.domain.ConnectionTargetType;
import java.util.Map;

public record DiscoveredTarget(
        String externalId,
        ConnectionTargetType type,
        String displayName,
        Map<String, Object> metadata) {}
