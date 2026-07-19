package com.backlogr.connections.providers;

import com.backlogr.connections.domain.Provider;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.Optional;

@ApplicationScoped
public class ProviderAdapterResolver {

    @Inject
    Instance<ProviderAdapter> adapters;

    public <T extends ProviderAdapter> Optional<T> resolve(Provider provider, Class<T> capability) {
        return adapters.stream()
                .filter(adapter -> adapter.provider() == provider)
                .filter(capability::isInstance)
                .map(capability::cast)
                .findFirst();
    }
}
