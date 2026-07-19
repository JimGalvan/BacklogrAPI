package com.backlogr.sources.providers;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.net.URI;
import java.util.Optional;

@ApplicationScoped
public class SourceProviderResolver {

    @Inject
    Instance<SourceProviderService> providers;

    /** Resolve the provider that recognizes the given source URL, if any. */
    public Optional<SourceProviderService> findByHostUrl(URI sourceUrl) {
        return providers.stream()
                .filter(provider -> provider.matchesProviderHost(sourceUrl))
                .findFirst();
    }
}
