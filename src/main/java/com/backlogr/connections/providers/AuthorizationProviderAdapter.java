package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.dto.AuthorizationCallbackResponse;

import java.util.Map;
import java.util.UUID;

/**
 * Provider-specific half of the authorization flow. The provider-neutral core issues and
 * consumes the CSRF state; the adapter only builds the provider's authorization URL and
 * interprets the provider's callback parameters.
 */
public interface AuthorizationProviderAdapter extends ProviderAdapter {

    /** Build the URL the user is redirected to, embedding the issued state token. */
    String buildAuthorizationUrl(String stateToken);

    /**
     * Complete the authorization after the provider redirected the user back.
     * Called after the state token was validated and consumed by the core.
     *
     * @param userId             the user who started the authorization
     * @param returnPath         the frontend path to return the user to
     * @param callbackParameters the raw query parameters of the callback request
     */
    Result<AuthorizationCallbackResponse> completeAuthorization(
            UUID userId, String returnPath, Map<String, String> callbackParameters);
}
