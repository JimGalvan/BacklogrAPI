package com.backlogr.connections.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.providers.ProviderAdapterResolver;
import com.backlogr.connections.providers.WebhookProviderAdapter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Locale;
import java.util.Map;

@ApplicationScoped
public class ConnectionWebhookService {

    @Inject ProviderAdapterResolver adapterResolver;

    public Result<Void> handle(String providerName, Map<String, String> headers, String payload) {
        Provider provider;
        try {
            provider = Provider.valueOf(providerName.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (Exception e) {
            return Result.notFound("Unsupported webhook provider.");
        }
        return adapterResolver.resolve(provider, WebhookProviderAdapter.class)
                .map(adapter -> adapter.handleWebhook(headers, payload))
                .orElseGet(() -> Result.notFound("Unsupported webhook provider."));
    }
}
