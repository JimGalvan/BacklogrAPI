package com.backlogr.connections.config;

import com.backlogr.connections.domain.ProviderAvailability;
import com.backlogr.connections.domain.ProviderResourceType;
import io.smallrye.config.ConfigMapping;

import java.util.Map;
import java.util.Set;

@ConfigMapping(prefix = "backlogr")
public interface ProviderConfiguration {
    Map<String, ProviderDefinition> providers();

    interface ProviderDefinition {
        String displayName();
        ProviderAvailability availability();
        Set<ProviderResourceType> resourceTypes();
        boolean readOnly();
    }
}
