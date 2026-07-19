package com.backlogr.connections.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.*;
import com.backlogr.connections.providers.github.GitHubWebhookSignature;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import com.fasterxml.jackson.databind.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class ConnectionWebhookService {
    @Inject GitHubWebhookSignature signature;
    @Inject ObjectMapper objectMapper;
    @Inject ConnectionTargetRepository targetRepository;

    @Transactional
    public Result<Void> handle(String providerName, String event, String signatureHeader, String payload) {
        if (!"github".equalsIgnoreCase(providerName)) return Result.notFound("Unsupported webhook provider.");
        if (!signature.isValid(payload, signatureHeader)) return Result.unauthorized("Invalid webhook signature.");
        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode installation = root.path("installation");
            if (installation.isMissingNode() || !installation.hasNonNull("id")) return Result.ok(null);
            ConnectionTarget target = targetRepository.findByProviderAndExternalId(
                    Provider.GITHUB, installation.get("id").asText()).orElse(null);
            if (target == null) return Result.ok(null);
            String action = root.path("action").asText();
            if ("installation".equals(event)) {
                if ("deleted".equals(action)) {
                    target.status = ConnectionTargetStatus.REVOKED;
                    target.connection.status = ConnectionStatus.REVOKED;
                } else if ("suspend".equals(action)) {
                    target.status = ConnectionTargetStatus.SUSPENDED;
                    target.connection.status = ConnectionStatus.SUSPENDED;
                } else if ("unsuspend".equals(action) || "created".equals(action) || "new_permissions_accepted".equals(action)) {
                    target.status = ConnectionTargetStatus.ACTIVE;
                    target.connection.status = ConnectionStatus.ACTIVE;
                }
            }
            return Result.ok(null);
        } catch (Exception e) {
            return Result.badRequest("Invalid webhook payload.");
        }
    }
}
