package com.backlogr.connections.providers.jira;

import com.backlogr.accounts.domain.User;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.providers.jira.AtlassianAuthClient;
import com.backlogr.connections.providers.jira.AtlassianResourceClient;
import com.backlogr.connections.providers.jira.dto.AtlassianResource;
import com.backlogr.connections.providers.jira.dto.AtlassianTokenResponse;
import com.backlogr.connections.domain.AuthTokens;
import com.backlogr.connections.providers.jira.dto.TokenExchangeRequest;
import com.backlogr.connections.providers.jira.dto.TokenRefreshRequest;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.common.Result;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class JiraOAuthService {

    @Inject @RestClient
    AtlassianAuthClient authClient;

    @Inject @RestClient
    AtlassianResourceClient resourceClient;

    @Inject
    UserRepository userRepository;

    @Inject
    ConnectionRepository connectionRepository;

    @Inject
    @ConfigProperty(name = "jira.oauth.client-id")
    String clientId;

    @Inject
    @ConfigProperty(name = "jira.oauth.client-secret")
    String clientSecret;

    @Inject
    @ConfigProperty(name = "jira.oauth.redirect-uri")
    String redirectUri;

    @Transactional
    public Result<String> completeOAuth(UUID userId, String code) {
        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }

        AtlassianTokenResponse tokens;
        try {
            tokens = authClient.exchangeCode(new TokenExchangeRequest(
                    "authorization_code", clientId, clientSecret, code, redirectUri
            ));
        } catch (Exception e) {
            return Result.internalError("Token exchange failed: " + e.getMessage());
        }

        List<AtlassianResource> resources;
        try {
            resources = resourceClient.getAccessibleResources("Bearer " + tokens.accessToken());
        } catch (Exception e) {
            return Result.internalError("Failed to retrieve accessible resources: " + e.getMessage());
        }

        if (resources.isEmpty()) {
            return Result.badRequest("No accessible Jira resources found for this account.");
        }

        AtlassianResource resource = resources.getFirst();

        Connection integration = connectionRepository
                .findByUserAndProvider(user, Provider.JIRA)
                .orElse(null);

        boolean isNew = integration == null;
        if (isNew) {
            integration = new Connection();
            integration.user = user;
            integration.provider = Provider.JIRA;
            integration.authMethod = AuthMethod.OAUTH;
            integration.status = ConnectionStatus.ACTIVE;
        }

        integration.accessCredential = tokens.accessToken();
        integration.refreshCredential = tokens.refreshToken();
        integration.legacyContextId = resource.id();
        integration.credentialExpiry = Instant.now().plusSeconds(tokens.expiresIn());

        if (isNew) {
            connectionRepository.persist(integration);
        }

        return Result.ok("Jira connected successfully.");
    }

    public Result<AuthTokens> refreshAccessToken(String refreshToken) {
        try {
            AtlassianTokenResponse tokens = authClient.refreshToken(
                    new TokenRefreshRequest("refresh_token", clientId, clientSecret, refreshToken)
            );
            Instant expiry = Instant.now().plusSeconds(tokens.expiresIn());
            String newRefreshToken = tokens.refreshToken() != null ? tokens.refreshToken() : refreshToken;
            return Result.ok(new AuthTokens(tokens.accessToken(), newRefreshToken, expiry));
        } catch (Exception e) {
            return Result.internalError("Failed to refresh Jira token: " + e.getMessage());
        }
    }
}
