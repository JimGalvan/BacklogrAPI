package com.backlogr.connections.providers.github;

import com.backlogr.common.Result;
import com.backlogr.connections.config.GitHubAppConfiguration;
import com.backlogr.connections.domain.*;
import com.backlogr.connections.providers.WebhookProviderAdapter;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import com.fasterxml.jackson.databind.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Map;

@ApplicationScoped
public class GitHubWebhookHandler implements WebhookProviderAdapter {
    @Inject GitHubAppConfiguration configuration;
    @Inject ObjectMapper objectMapper;
    @Inject ConnectionTargetRepository targetRepository;

    @Override
    public Provider provider() {
        return Provider.GITHUB;
    }

    @Override
    @Transactional
    public Result<Void> handleWebhook(Map<String, String> headers, String payload) {
        return handle(headers.get("x-github-event"), headers.get("x-hub-signature-256"), payload);
    }

    @Transactional
    public Result<Void> handle(String event, String signature, String payload) {
        if (!isValid(payload, signature)) return Result.unauthorized("Invalid webhook signature.");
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
                } else if ("unsuspend".equals(action) || "created".equals(action)
                        || "new_permissions_accepted".equals(action)) {
                    target.status = ConnectionTargetStatus.ACTIVE;
                    target.connection.status = ConnectionStatus.ACTIVE;
                }
            }
            return Result.ok(null);
        } catch (Exception e) {
            return Result.badRequest("Invalid webhook payload.");
        }
    }

    private boolean isValid(String payload, String signature) {
        if (payload == null || signature == null || !signature.startsWith("sha256=")) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(configuration.webhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + java.util.HexFormat.of().formatHex(
                    mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    signature.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Webhook verification is unavailable.", e);
        }
    }
}
