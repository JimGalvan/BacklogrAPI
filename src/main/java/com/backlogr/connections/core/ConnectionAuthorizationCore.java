package com.backlogr.connections.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.dto.AuthorizationCallbackResponse;
import com.backlogr.connections.domain.dto.AuthorizationRequest;
import com.backlogr.connections.domain.dto.AuthorizationResponse;
import com.backlogr.connections.domain.dto.ConnectionTestResponse;
import com.backlogr.connections.providers.AuthorizationProviderAdapter;
import com.backlogr.connections.providers.CredentialTestingProviderAdapter;
import com.backlogr.connections.providers.ProviderAdapterResolver;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Provider-neutral authorization lifecycle. All provider-specific behavior is delegated to
 * {@link AuthorizationProviderAdapter} / {@link CredentialTestingProviderAdapter} implementations;
 * this class owns state issue/consume, availability checks, ownership checks, and disconnect.
 */
@ApplicationScoped
public class ConnectionAuthorizationCore {

    @Inject ProviderCore providerCore;
    @Inject AuthorizationStateService stateService;
    @Inject ProviderAdapterResolver adapterResolver;
    @Inject ConnectionRepository connectionRepository;
    @Inject ConnectionTargetRepository targetRepository;

    /** Provider of the last consumed state, so the controller can redirect accurately on errors. */
    public record CallbackOutcome(Provider provider, Result<AuthorizationCallbackResponse> result) {}

    public Result<AuthorizationResponse> begin(UUID userId, AuthorizationRequest request) {
        Provider provider = request.provider();
        AuthorizationProviderAdapter adapter = adapterResolver
                .resolve(provider, AuthorizationProviderAdapter.class).orElse(null);
        if (adapter == null) {
            return Result.badRequest("Authorization is not available for " + provider + ".");
        }
        Result<Void> available = providerCore.requireAvailable(provider);
        if (!available.isSuccess()) return available.asError();
        AuthorizationStateService.Issued issued = stateService.issue(userId, provider, request.returnPath())
                .orElse(null);
        if (issued == null) return Result.notFound("User not found.");
        return Result.ok(new AuthorizationResponse(
                provider, adapter.buildAuthorizationUrl(issued.token()), issued.expiresAt()));
    }

    @Transactional
    public CallbackOutcome complete(String state, Map<String, String> callbackParameters) {
        AuthorizationStateService.Consumed consumed = stateService.consume(state).orElse(null);
        if (consumed == null) {
            return new CallbackOutcome(null,
                    Result.badRequest("Invalid, expired, or already-used authorization state."));
        }
        AuthorizationProviderAdapter adapter = adapterResolver
                .resolve(consumed.provider(), AuthorizationProviderAdapter.class).orElse(null);
        if (adapter == null) {
            return new CallbackOutcome(consumed.provider(),
                    Result.badRequest("Authorization is not available for " + consumed.provider() + "."));
        }
        return new CallbackOutcome(consumed.provider(),
                adapter.completeAuthorization(consumed.userId(), consumed.returnPath(), callbackParameters));
    }

    @Transactional
    public Result<ConnectionTestResponse> test(UUID userId, UUID connectionId) {
        Connection connection = connectionRepository.findOwnedById(connectionId, userId).orElse(null);
        if (connection == null) return Result.notFound("Connection not found.");
        CredentialTestingProviderAdapter adapter = adapterResolver
                .resolve(connection.provider, CredentialTestingProviderAdapter.class).orElse(null);
        if (adapter == null) {
            return Result.badRequest("Connection testing is not available for " + connection.provider + ".");
        }
        return adapter.test(connection);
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
}
