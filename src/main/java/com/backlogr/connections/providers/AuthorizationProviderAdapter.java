package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import java.net.URI;
import java.util.UUID;

public interface AuthorizationProviderAdapter extends ProviderAdapter {
    Result<URI> authorizationUrl(UUID userId, URI callbackUri);
    Result<Void> completeAuthorization(UUID userId, String code, String state);
}
