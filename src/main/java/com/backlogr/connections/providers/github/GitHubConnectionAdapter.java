package com.backlogr.connections.providers.github;

import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.common.Result;
import com.backlogr.connections.config.GitHubAppConfiguration;
import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.domain.ConnectionTarget;
import com.backlogr.connections.domain.ConnectionTargetStatus;
import com.backlogr.connections.domain.ConnectionTargetType;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.dto.AuthorizationCallbackResponse;
import com.backlogr.connections.domain.dto.ConnectionResponse;
import com.backlogr.connections.domain.dto.ConnectionTargetResponse;
import com.backlogr.connections.domain.dto.ConnectionTestResponse;
import com.backlogr.connections.providers.AuthorizationProviderAdapter;
import com.backlogr.connections.providers.CredentialTestingProviderAdapter;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * GitHub App installation flow: authorization happens by installing the Backlogr GitHub App,
 * and the callback carries {@code installation_id}/{@code setup_action} instead of OAuth codes.
 */
@ApplicationScoped
public class GitHubConnectionAdapter implements AuthorizationProviderAdapter, CredentialTestingProviderAdapter {

    @Inject GitHubAppConfiguration configuration;
    @Inject GitHubAppService gitHub;
    @Inject UserRepository userRepository;
    @Inject ConnectionRepository connectionRepository;
    @Inject ConnectionTargetRepository targetRepository;

    @Override
    public Provider provider() {
        return Provider.GITHUB;
    }

    @Override
    public String buildAuthorizationUrl(String stateToken) {
        return configuration.webUrl() + "/apps/" + encode(configuration.slug())
                + "/installations/new?state=" + encode(stateToken);
    }

    @Override
    public Result<AuthorizationCallbackResponse> completeAuthorization(
            UUID userId, String returnPath, Map<String, String> callbackParameters) {
        String setupAction = callbackParameters.get("setup_action");
        if (callbackParameters.get("error") != null || "cancel".equalsIgnoreCase(setupAction)) {
            return Result.badRequest("GitHub authorization was cancelled.");
        }
        long installationId;
        try {
            installationId = Long.parseLong(callbackParameters.get("installation_id"));
        } catch (Exception e) {
            return Result.unprocessableEntity("GitHub installation is pending approval or was not completed.");
        }
        try {
            GitHubApiClient.Installation installation =
                    gitHub.authorize(callbackParameters.get("code"), installationId);
            return Result.ok(upsert(userId, returnPath, installation));
        } catch (GitHubAppService.ProviderException e) {
            return Result.error(e.status(), e.getMessage());
        }
    }

    @Override
    public Result<ConnectionTestResponse> test(Connection connection) {
        ConnectionTarget target = targetRepository.findActiveByConnectionId(connection.id).orElse(null);
        if (target == null) return Result.conflict("The GitHub connection has no active installation.");
        try {
            gitHub.test(Long.parseLong(target.externalTargetId));
            connection.status = ConnectionStatus.ACTIVE;
            target.status = ConnectionTargetStatus.ACTIVE;
            return Result.ok(new ConnectionTestResponse(connection.status, true, "GitHub connection is active."));
        } catch (GitHubAppService.ProviderException e) {
            connection.status = switch (e.status()) {
                case 401, 404 -> ConnectionStatus.REVOKED;
                case 403 -> ConnectionStatus.INSUFFICIENT_PERMISSIONS;
                case 409 -> ConnectionStatus.SUSPENDED;
                default -> ConnectionStatus.ERROR;
            };
            target.status = connection.status == ConnectionStatus.SUSPENDED
                    ? ConnectionTargetStatus.SUSPENDED : ConnectionTargetStatus.REVOKED;
            return Result.error(e.status(), e.getMessage());
        }
    }

    private AuthorizationCallbackResponse upsert(
            UUID userId, String returnPath, GitHubApiClient.Installation installation) {
        User user = userRepository.findById(userId);
        Connection connection = connectionRepository.findByUserIdAndProvider(userId, Provider.GITHUB)
                .orElse(null);
        boolean isNew = connection == null;
        if (isNew) {
            connection = new Connection();
            connection.user = user;
            connection.provider = Provider.GITHUB;
            connection.authMethod = AuthMethod.APP_INSTALLATION;

        }
        connection.status = ConnectionStatus.ACTIVE;
        connection.externalIdentity = installation.account().login();
        connection.accessCredential = null;
        connection.refreshCredential = null;
        connection.credentialExpiry = null;
        connection.providerMetadata = "{\"repositorySelection\":\"" + installation.repositorySelection() + "\"}";
        if (isNew) {
            connectionRepository.persist(connection);
        }
        for (ConnectionTarget old : targetRepository.findOwnedByConnectionId(connection.id, userId)) {
            old.status = ConnectionTargetStatus.INACTIVE;
        }
        ConnectionTarget target = targetRepository
                .findByConnectionAndExternalId(connection.id, Long.toString(installation.id()))
                .orElse(null);
        boolean isNewTarget = target == null;
        if (isNewTarget) {
            target = new ConnectionTarget();
            target.connection = connection;
            target.externalTargetId = Long.toString(installation.id());
        }
        target.displayName = installation.account().login();
        target.targetType = "Organization".equalsIgnoreCase(installation.targetType())
                ? ConnectionTargetType.ORGANIZATION : ConnectionTargetType.PERSONAL_ACCOUNT;
        target.status = ConnectionTargetStatus.ACTIVE;
        target.providerMetadata = connection.providerMetadata;
        if (isNewTarget) {
            targetRepository.persist(target);
        }
        connectionRepository.flush();
        targetRepository.flush();
        return new AuthorizationCallbackResponse(toResponse(connection), toResponse(target), returnPath);
    }

    private static ConnectionResponse toResponse(Connection connection) {
        return new ConnectionResponse(connection.id, connection.provider, connection.authMethod, connection.status,
                connection.externalIdentity, connection.credentialExpiry, connection.createdAt, connection.lastModifiedAt);
    }

    private static ConnectionTargetResponse toResponse(ConnectionTarget target) {
        return new ConnectionTargetResponse(target.id, target.connection.id, target.externalTargetId,
                target.targetType, target.displayName, target.status);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
