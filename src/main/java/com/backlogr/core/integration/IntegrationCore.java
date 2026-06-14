package com.backlogr.core.integration;

import com.backlogr.common.Result;
import com.backlogr.domain.dto.integration.ConnectIntegrationRequest;
import com.backlogr.domain.dto.integration.IntegrationResponse;
import com.backlogr.domain.entities.user.User;
import com.backlogr.domain.entities.user.UserIntegration;
import com.backlogr.domain.enums.Provider;
import com.backlogr.repository.user.UserIntegrationRepository;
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
    UserIntegrationRepository userIntegrationRepository;

    @Transactional
    public Result<IntegrationResponse> connect(UUID userId, ConnectIntegrationRequest request) {
        Provider provider = request.provider();
        if (provider == Provider.MANUAL || provider == Provider.UNKNOWN) {
            return Result.badRequest("Provider " + provider + " cannot be connected with a personal access token.");
        }

        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }

        UserIntegration integration = userIntegrationRepository
                .findByUserAndProvider(user, provider)
                .orElse(null);

        boolean isNew = integration == null;
        if (isNew) {
            integration = new UserIntegration();
            integration.user = user;
            integration.provider = provider;
        }
        integration.accessToken = request.personalAccessToken();

        if (isNew) {
            userIntegrationRepository.persist(integration);
            userIntegrationRepository.flush();
            return Result.created(toResponse(integration));
        }
        return Result.ok(toResponse(integration));
    }

    public Result<List<IntegrationResponse>> listIntegrations(UUID userId) {
        List<IntegrationResponse> integrations = userIntegrationRepository.findByUserId(userId).stream()
                .map(IntegrationCore::toResponse)
                .toList();
        return Result.ok(integrations);
    }

    @Transactional
    public Result<Void> disconnect(UUID userId, Provider provider) {
        UserIntegration integration = userIntegrationRepository
                .findByUserIdAndProvider(userId, provider)
                .orElse(null);
        if (integration == null) {
            return Result.notFound("No " + provider + " integration found for this user.");
        }
        userIntegrationRepository.delete(integration);
        return Result.ok(null);
    }

    private static IntegrationResponse toResponse(UserIntegration integration) {
        return new IntegrationResponse(
                integration.id,
                integration.provider,
                integration.provider.getCapabilities(),
                integration.createdAt
        );
    }
}
