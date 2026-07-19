package com.backlogr.core.provider;

import com.backlogr.common.Result;
import com.backlogr.config.ProviderConfiguration;
import com.backlogr.domain.dto.provider.ProviderResponse;
import com.backlogr.domain.enums.Provider;
import com.backlogr.domain.enums.ProviderAvailability;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@ApplicationScoped
public class ProviderCore {

    @Inject
    ProviderConfiguration configuration;

    public List<ProviderResponse> list() {
        return configuration.providers().entrySet().stream()
                .map(this::toResponse)
                .sorted((left, right) -> left.provider().name().compareTo(right.provider().name()))
                .toList();
    }

    public ProviderResponse get(Provider provider) {
        var definition = configuration.providers().get(provider.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        return definition == null ? null : toResponse(provider, definition);
    }

    public Result<Void> requireAvailable(Provider provider) {
        ProviderResponse configuredProvider = get(provider);
        ProviderAvailability availability = configuredProvider == null
                ? ProviderAvailability.DISABLED
                : configuredProvider.availability();
        if (availability == ProviderAvailability.AVAILABLE) {
            return Result.ok(null);
        }
        if (availability == ProviderAvailability.COMING_SOON) {
            return Result.forbidden("Provider " + provider + " is coming soon.");
        }
        return Result.forbidden("Provider " + provider + " is disabled.");
    }

    private ProviderResponse toResponse(Map.Entry<String, ProviderConfiguration.ProviderDefinition> entry) {
        try {
            return toResponse(
                    Provider.valueOf(entry.getKey().toUpperCase(Locale.ROOT).replace('-', '_')),
                    entry.getValue()
            );
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Unknown configured provider: " + entry.getKey(), exception);
        }
    }

    private ProviderResponse toResponse(Provider provider, ProviderConfiguration.ProviderDefinition definition) {
        return new ProviderResponse(
                provider,
                definition.displayName(),
                definition.availability(),
                provider.getCapabilities(),
                definition.resourceTypes(),
                definition.readOnly()
        );
    }
}
