package com.backlogr.connections.domain;

import java.util.Set;

public enum Provider {
    GITHUB(ProviderPolicy.singleActiveTarget(
            Set.of(ConnectionTargetType.PERSONAL_ACCOUNT, ConnectionTargetType.ORGANIZATION)),
            ProviderCapability.WORK_ITEM_TRACKING, ProviderCapability.SOURCE_CONTROL),
    JIRA(ProviderCapability.WORK_ITEM_TRACKING),
    MANUAL(ProviderCapability.WORK_ITEM_TRACKING),
    AZURE_DEVOPS(ProviderCapability.WORK_ITEM_TRACKING, ProviderCapability.SOURCE_CONTROL),
    FIGMA,
    UNKNOWN;

    private final ProviderPolicy policy;
    private final Set<ProviderCapability> capabilities;

    Provider(ProviderCapability... capabilities) {
        this(ProviderPolicy.unrestricted(), capabilities);
    }

    Provider(ProviderPolicy policy, ProviderCapability... capabilities) {
        this.policy = policy;
        this.capabilities = capabilities.length == 0 ? Set.of() : Set.of(capabilities);
    }

    public ProviderPolicy getPolicy() {
        return policy;
    }

    public Set<ProviderCapability> getCapabilities() {
        return capabilities;
    }

    public boolean supports(ProviderCapability capability) {
        return capabilities.contains(capability);
    }
}
