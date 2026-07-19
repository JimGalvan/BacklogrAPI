package com.backlogr.connections.core;

import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.AuthTokens;
import com.backlogr.tickets.providers.ProviderService;
import com.backlogr.common.Result;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;

@ApplicationScoped
public class AuthTokenManager {

    /**
     * Returns valid tokens for the given integration, refreshing them via the provider if expired or expiring within 5 minutes.
     */
    public Result<AuthTokens> resolveToken(Connection connection, ProviderService providerService) {
        boolean tokenExpiredOrExpiringSoon = connection.credentialExpiry == null
                || connection.credentialExpiry.isBefore(Instant.now().plusSeconds(300));

        if (!tokenExpiredOrExpiringSoon) {
            return Result.ok(new AuthTokens(
                    connection.accessCredential,
                    connection.refreshCredential,
                    connection.credentialExpiry
            ));
        }

        return providerService.refreshToken(connection.refreshCredential);
    }
}
