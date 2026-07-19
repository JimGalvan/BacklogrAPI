package com.backlogr.connections.providers;

import com.backlogr.common.Result;

import java.util.Map;

/**
 * Provider-specific webhook processing. Receives the raw request so each provider can read
 * its own headers (signature scheme, event name) instead of the transport layer knowing them.
 *
 * @see ProviderAdapterResolver
 */
public interface WebhookProviderAdapter extends ProviderAdapter {

    /**
     * @param headers request headers with lower-cased names
     * @param payload raw request body, exactly as received (signature checks need the raw bytes)
     */
    Result<Void> handleWebhook(Map<String, String> headers, String payload);
}
