package com.backlogr.tickets.providers;

import com.backlogr.connections.domain.Provider;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.Optional;

@ApplicationScoped
public class ProviderServiceResolver {

    @Inject
    Instance<ProviderService> services;

    public Optional<ProviderService> resolve(Provider provider) {
        return services.stream()
                .filter(service -> service.supports(provider))
                .findFirst();
    }
}
