package com.backlogr.core.integration;

import com.backlogr.common.Result;
import com.backlogr.core.provider.ProviderCore;
import com.backlogr.domain.dto.integration.ConnectIntegrationRequest;
import com.backlogr.domain.dto.integration.IntegrationResponse;
import com.backlogr.domain.entities.user.User;
import com.backlogr.domain.entities.connection.Connection;
import com.backlogr.domain.enums.AuthMethod;
import com.backlogr.domain.enums.ConnectionStatus;
import com.backlogr.domain.enums.Provider;
import com.backlogr.repository.connection.ConnectionRepository;
import com.backlogr.repository.user.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class IntegrationCore {

    @Inject
    UserRepository userRepository;

    @Inject
    ConnectionRepository connectionRepository;

    @Inject
    ProviderCore providerCore;

    @Transactional
    public Result<IntegrationResponse> connect(UUID userId, ConnectIntegrationRequest request) {
        Provider provider = request.provider();
        if (provider == Provider.MANUAL || provider == Provider.UNKNOWN) {
            return Result.badRequest("Provider " + provider + " cannot be connected with a personal access token.");
        }
        Result<Void> availability = providerCore.requireAvailable(provider);
        if (!availability.isSuccess()) {
            return availability.asError();
        }
        if (provider == Provider.GITHUB) {
            return Result.badRequest("GitHub connections require GitHub App authorization.");
        }

        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }

        Connection integration = connectionRepository
                .findByUserAndProvider(user, provider)
                .orElse(null);

        boolean isNew = integration == null;
        if (isNew) {
            integration = new Connection();
            integration.user = user;
            integration.provider = provider;
            integration.authMethod = AuthMethod.PERSONAL_ACCESS_TOKEN;
            integration.status = ConnectionStatus.ACTIVE;
        }
        integration.accessCredential = request.personalAccessToken();

        if (isNew) {
            connectionRepository.persist(integration);
            connectionRepository.flush();
            return Result.created(toResponse(integration));
        }
        return Result.ok(toResponse(integration));
    }

    public Result<List<IntegrationResponse>> listIntegrations(UUID userId) {
        List<IntegrationResponse> integrations = connectionRepository.findByUserId(userId).stream()
                .map(IntegrationCore::toResponse)
                .toList();
        return Result.ok(integrations);
    }

    @Transactional
    public Result<Void> disconnect(UUID userId, Provider provider) {
        Connection integration = connectionRepository
                .findByUserIdAndProvider(userId, provider)
                .orElse(null);
        if (integration == null) {
            return Result.notFound("No " + provider + " integration found for this user.");
        }
        connectionRepository.delete(integration);
        return Result.ok(null);
    }

    private static IntegrationResponse toResponse(Connection integration) {
        return new IntegrationResponse(
                integration.id,
                integration.provider,
                integration.provider.getCapabilities(),
                integration.createdAt
        );
    }
}
