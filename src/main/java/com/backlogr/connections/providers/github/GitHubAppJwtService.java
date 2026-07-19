package com.backlogr.connections.providers.github;

import com.backlogr.connections.config.GitHubAppConfiguration;
import io.smallrye.jwt.build.Jwt;
import io.smallrye.jwt.util.KeyUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.security.PrivateKey;
import java.time.Instant;

@ApplicationScoped
public class GitHubAppJwtService {
    @Inject GitHubAppConfiguration configuration;
    private volatile PrivateKey privateKey;

    public String create() {
        Instant now = Instant.now();
        return Jwt.issuer(configuration.appId())
                .issuedAt(now.minusSeconds(60))
                .expiresAt(now.plusSeconds(540))
                .sign(key());
    }

    private PrivateKey key() {
        PrivateKey current = privateKey;
        if (current != null) return current;
        synchronized (this) {
            if (privateKey == null) {
                try {
                    privateKey = KeyUtils.readPrivateKey(configuration.privateKey().replace("\\n", "\n"));
                } catch (Exception e) {
                    throw new IllegalStateException("GitHub App private key is invalid.", e);
                }
            }
            return privateKey;
        }
    }
}
