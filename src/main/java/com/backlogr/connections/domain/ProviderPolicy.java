package com.backlogr.connections.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Provider-specific connection rules consumed by provider-neutral core services.
 * Core code must consult the policy instead of branching on {@link Provider} directly.
 */
public record ProviderPolicy(int maxActiveTargets, Set<ConnectionTargetType> supportedTargetTypes) {

    public static final int UNLIMITED_ACTIVE_TARGETS = Integer.MAX_VALUE;

    public static ProviderPolicy unrestricted() {
        return new ProviderPolicy(UNLIMITED_ACTIVE_TARGETS, EnumSet.allOf(ConnectionTargetType.class));
    }

    public static ProviderPolicy singleActiveTarget(Set<ConnectionTargetType> supportedTargetTypes) {
        return new ProviderPolicy(1, supportedTargetTypes);
    }

    public boolean supportsTargetType(ConnectionTargetType targetType) {
        return supportedTargetTypes.contains(targetType);
    }
}
