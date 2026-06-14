package com.backlogr.services.sourcerepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.net.URI;
import java.util.Optional;

@ApplicationScoped
public class SourceRepositoryProviderResolver {

    @Inject
    Instance<SourceRepositoryProviderService> providers;

    /** Resolve the provider that recognizes the given repository URL, if any. */
    public Optional<SourceRepositoryProviderService> findByHostUrl(URI repositoryUrl) {
        return providers.stream()
                .filter(provider -> provider.matchesProviderHost(repositoryUrl))
                .findFirst();
    }
}
