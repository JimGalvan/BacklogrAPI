package com.backlogr.connections.domain;

import java.util.Set;

public enum Provider {
    GITHUB(ProviderCapability.WORK_ITEM_TRACKING, ProviderCapability.SOURCE_CONTROL),
    JIRA(ProviderCapability.WORK_ITEM_TRACKING),
    MANUAL(ProviderCapability.WORK_ITEM_TRACKING),
    AZURE_DEVOPS(ProviderCapability.WORK_ITEM_TRACKING, ProviderCapability.SOURCE_CONTROL),
    FIGMA,
    UNKNOWN;

    private final Set<ProviderCapability> capabilities;

    Provider(ProviderCapability... capabilities) {
        this.capabilities = capabilities.length == 0 ? Set.of() : Set.of(capabilities);
    }

    public Set<ProviderCapability> getCapabilities() {
        return capabilities;
    }

    public boolean supports(ProviderCapability capability) {
        return capabilities.contains(capability);
    }
}
