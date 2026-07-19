package com.backlogr.connections.core;

import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.connections.domain.AuthorizationState;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.repository.AuthorizationStateRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@ApplicationScoped
public class AuthorizationStateService {
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    @Inject AuthorizationStateRepository repository;
    @Inject UserRepository userRepository;
    @ConfigProperty(name = "authorization-state.secret") String secret;

    public record Issued(String token, Instant expiresAt) {}
    public record Consumed(UUID userId, Provider provider, String returnPath) {}

    @Transactional
    public Optional<Issued> issue(UUID userId, Provider provider, String returnPath) {
        User user = userRepository.findById(userId);
        if (user == null) return Optional.empty();
        String safePath = safeReturnPath(returnPath);
        byte[] nonce = new byte[32];
        new SecureRandom().nextBytes(nonce);
        String encodedNonce = URL_ENCODER.encodeToString(nonce);
        String signature = URL_ENCODER.encodeToString(hmac(encodedNonce));
        String token = encodedNonce + "." + signature;
        AuthorizationState state = new AuthorizationState();
        state.user = user;
        state.provider = provider;
        state.tokenHash = sha256(token);
        state.returnPath = safePath;
        state.expiresAt = Instant.now().plus(10, ChronoUnit.MINUTES);
        repository.persist(state);
        return Optional.of(new Issued(token, state.expiresAt));
    }

    @Transactional
    public Optional<Consumed> consume(String token) {
        if (!hasValidSignature(token)) return Optional.empty();
        AuthorizationState state = repository.findByTokenHash(sha256(token)).orElse(null);
        Instant now = Instant.now();
        if (state == null || state.consumedAt != null || !now.isBefore(state.expiresAt)) return Optional.empty();
        state.consumedAt = now;
        return Optional.of(new Consumed(state.user.id, state.provider, state.returnPath));
    }

    private boolean hasValidSignature(String token) {
        if (token == null) return false;
        String[] parts = token.split("\\.", -1);
        if (parts.length != 2) return false;
        try {
            return MessageDigest.isEqual(Base64.getUrlDecoder().decode(parts[1]), hmac(parts[0]));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private byte[] hmac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Authorization state signing is unavailable.", e);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String safeReturnPath(String value) {
        if (value == null || value.isBlank()) return "/onboarding";
        if (value.length() > 512 || !value.startsWith("/") || value.startsWith("//")
                || value.contains("\\") || value.contains("://")) return "/onboarding";
        return value;
    }
}
