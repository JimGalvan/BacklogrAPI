package com.backlogr.connections.core;

import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.common.Result;
import com.backlogr.connections.config.GitHubAppConfiguration;
import com.backlogr.connections.domain.*;
import com.backlogr.connections.domain.dto.*;
import com.backlogr.connections.providers.github.*;
import com.backlogr.connections.providers.github.dto.GitHubInstallation;
import com.backlogr.connections.repository.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@ApplicationScoped
public class GitHubConnectionService {
    @Inject ProviderCore providerCore;
    @Inject AuthorizationStateService stateService;
    @Inject GitHubAppConfiguration configuration;
    @Inject GitHubAppService gitHub;
    @Inject UserRepository userRepository;
    @Inject ConnectionRepository connectionRepository;
    @Inject ConnectionTargetRepository targetRepository;

    public Result<AuthorizationResponse> begin(UUID userId, AuthorizationRequest request) {
        if (request.provider() != Provider.GITHUB) return Result.badRequest("Only GitHub App authorization is available.");
        Result<Void> available = providerCore.requireAvailable(Provider.GITHUB);
        if (!available.isSuccess()) return available.asError();
        AuthorizationStateService.Issued issued = stateService.issue(userId, Provider.GITHUB, request.returnPath())
                .orElse(null);
        if (issued == null) return Result.notFound("User not found.");
        String url = configuration.webUrl() + "/apps/" + encode(configuration.slug())
                + "/installations/new?state=" + encode(issued.token());
        return Result.ok(new AuthorizationResponse(Provider.GITHUB, url, issued.expiresAt()));
    }

    @Transactional
    public Result<AuthorizationCallbackResponse> complete(
            String state, String code, String installationId, String setupAction, String error) {
        AuthorizationStateService.Consumed consumed = stateService.consume(state).orElse(null);
        if (consumed == null || consumed.provider() != Provider.GITHUB) {
            return Result.badRequest("Invalid, expired, or already-used authorization state.");
        }
        if (error != null || "cancel".equalsIgnoreCase(setupAction)) {
            return Result.badRequest("GitHub authorization was cancelled.");
        }
        long id;
        try {
            id = Long.parseLong(installationId);
        } catch (Exception e) {
            return Result.unprocessableEntity("GitHub installation is pending approval or was not completed.");
        }
        try {
            GitHubInstallation installation = gitHub.authorize(code, id);
            return Result.ok(upsert(consumed, installation));
        } catch (GitHubProviderException e) {
            return error(e.status(), e.getMessage());
        }
    }

    @Transactional
    public Result<ConnectionTestResponse> test(UUID userId, UUID connectionId) {
        Connection connection = connectionRepository.findOwnedById(connectionId, userId).orElse(null);
        if (connection == null) return Result.notFound("Connection not found.");
        if (connection.provider != Provider.GITHUB) return Result.badRequest("Connection testing is not available for this provider.");
        ConnectionTarget target = targetRepository.findActiveByConnectionId(connectionId).orElse(null);
        if (target == null) return Result.conflict("The GitHub connection has no active installation.");
        try {
            gitHub.test(Long.parseLong(target.externalTargetId));
            connection.status = ConnectionStatus.ACTIVE;
            target.status = ConnectionTargetStatus.ACTIVE;
            return Result.ok(new ConnectionTestResponse(connection.status, true, "GitHub connection is active."));
        } catch (GitHubProviderException e) {
            connection.status = switch (e.status()) {
                case 401, 404 -> ConnectionStatus.REVOKED;
                case 403 -> ConnectionStatus.INSUFFICIENT_PERMISSIONS;
                case 409 -> ConnectionStatus.SUSPENDED;
                default -> ConnectionStatus.ERROR;
            };
            target.status = connection.status == ConnectionStatus.SUSPENDED
                    ? ConnectionTargetStatus.SUSPENDED : ConnectionTargetStatus.REVOKED;
            return error(e.status(), e.getMessage());
        }
    }

    @Transactional
    public Result<Void> disconnect(UUID userId, UUID connectionId) {
        Connection connection = connectionRepository.findOwnedById(connectionId, userId).orElse(null);
        if (connection == null) return Result.notFound("Connection not found.");
        targetRepository.delete("connection.id", connectionId);
        connection.accessCredential = "";
        connection.refreshCredential = null;
        connection.status = ConnectionStatus.REVOKED;
        connectionRepository.delete(connection);
        return Result.ok(null);
    }

    private AuthorizationCallbackResponse upsert(
            AuthorizationStateService.Consumed consumed, GitHubInstallation installation) {
        User user = userRepository.findById(consumed.userId());
        Connection connection = connectionRepository.findByUserIdAndProvider(consumed.userId(), Provider.GITHUB)
                .orElse(null);
        if (connection == null) {
            connection = new Connection();
            connection.user = user;
            connection.provider = Provider.GITHUB;
            connection.authMethod = AuthMethod.APP_INSTALLATION;
            connectionRepository.persist(connection);
        }
        connection.status = ConnectionStatus.ACTIVE;
        connection.externalIdentity = installation.account().login();
        connection.accessCredential = "installation:" + installation.id();
        connection.refreshCredential = null;
        connection.credentialExpiry = null;
        connection.providerMetadata = "{\"repositorySelection\":\"" + installation.repositorySelection() + "\"}";
        for (ConnectionTarget old : targetRepository.findOwnedByConnectionId(connection.id, consumed.userId())) {
            old.status = ConnectionTargetStatus.INACTIVE;
        }
        ConnectionTarget target = targetRepository.findByConnectionAndExternalId(connection.id, Long.toString(installation.id()))
                .orElse(null);
        if (target == null) {
            target = new ConnectionTarget();
            target.connection = connection;
            target.externalTargetId = Long.toString(installation.id());
            targetRepository.persist(target);
        }
        target.displayName = installation.account().login();
        target.targetType = "Organization".equalsIgnoreCase(installation.targetType())
                ? ConnectionTargetType.ORGANIZATION : ConnectionTargetType.PERSONAL_ACCOUNT;
        target.status = ConnectionTargetStatus.ACTIVE;
        target.providerMetadata = connection.providerMetadata;
        connectionRepository.flush();
        targetRepository.flush();
        return new AuthorizationCallbackResponse(toResponse(connection), toResponse(target), consumed.returnPath());
    }

    private static ConnectionResponse toResponse(Connection connection) {
        return new ConnectionResponse(connection.id, connection.provider, connection.authMethod, connection.status,
                connection.externalIdentity, connection.credentialExpiry, connection.createdAt, connection.lastModifiedAt);
    }
    private static ConnectionTargetResponse toResponse(ConnectionTarget target) {
        return new ConnectionTargetResponse(target.id, target.connection.id, target.externalTargetId,
                target.targetType, target.displayName, target.status);
    }
    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
    private static <T> Result<T> error(int status, String message) {
        return switch (status) {
            case 400 -> Result.badRequest(message);
            case 401 -> Result.unauthorized(message);
            case 403 -> Result.forbidden(message);
            case 404 -> Result.notFound(message);
            case 409 -> Result.conflict(message);
            case 422 -> Result.unprocessableEntity(message);
            default -> Result.internalError(message);
        };
    }
}
