package com.backlogr.connections.providers.github;

import com.backlogr.connections.config.GitHubAppConfiguration;
import io.smallrye.jwt.build.Jwt;
import io.smallrye.jwt.util.KeyUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.Map;
import java.util.function.Supplier;

@ApplicationScoped
public class GitHubAppService {
    @Inject @RestClient GitHubOAuthClient oauthClient;
    @Inject @RestClient GitHubApiClient apiClient;
    @Inject GitHubAppConfiguration configuration;
    private volatile PrivateKey privateKey;

    public GitHubApiClient.Installation authorize(String code, long installationId) {
        if (code == null || code.isBlank()) throw new ProviderException(400, "GitHub authorization code is missing.");
        return callProvider(() -> {
            GitHubOAuthClient.TokenResponse token = oauthClient.exchange(
                    configuration.clientId(), configuration.clientSecret(), code);
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                throw new ProviderException(401, "GitHub user authorization failed.");
            }
            GitHubApiClient.InstallationsResponse response = apiClient.listUserInstallations(
                    bearer(token.accessToken()), configuration.apiVersion(), 100);
            GitHubApiClient.Installation installation = response.installations().stream()
                    .filter(item -> item.id() == installationId)
                    .findFirst()
                    .orElseThrow(() -> new ProviderException(403,
                            "The GitHub installation is not accessible to the authorizing user."));
            validateInstallation(installation);
            return installation;
        });
    }

    public GitHubApiClient.Installation test(long installationId) {
        return callProvider(() -> {
            GitHubApiClient.Installation installation = apiClient.getInstallation(
                    bearer(appJwt()), configuration.apiVersion(), installationId);
            validateInstallation(installation);
            GitHubApiClient.InstallationTokenResponse token = apiClient.createInstallationToken(
                    bearer(appJwt()), configuration.apiVersion(), installationId);
            apiClient.listInstallationRepositories(bearer(token.token()), configuration.apiVersion(), 1);
            return installation;
        });
    }

    /** Exchange the App identity for a short-lived installation access token. */
    public String installationToken(long installationId) {
        return installationCredential(installationId).token();
    }

    /** Exchange the App identity for a short-lived installation credential and its expiry. */
    public GitHubApiClient.InstallationTokenResponse installationCredential(long installationId) {
        return callProvider(() -> apiClient.createInstallationToken(
                bearer(appJwt()), configuration.apiVersion(), installationId));
    }

    public GitHubApiClient.Repository getRepository(long installationId, String owner, String repository) {
        return callProvider(() -> apiClient.getRepository(
                bearer(installationToken(installationId)), configuration.apiVersion(), owner, repository));
    }

    /** Runs a provider call, rethrowing domain errors and mapping raw HTTP failures. */
    private static <T> T callProvider(Supplier<T> action) {
        try {
            return action.get();
        } catch (ProviderException e) {
            throw e;
        } catch (WebApplicationException e) {
            throw map(e);
        }
    }

    public GitHubApiClient.Issue getIssue(long installationId, String owner, String repository, long issueNumber) {
        try {
            return apiClient.getIssue(
                    bearer(installationToken(installationId)), configuration.apiVersion(),
                    owner, repository, issueNumber);
        } catch (ProviderException e) {
            throw e;
        } catch (WebApplicationException e) {
            throw mapResource(e, "GitHub issue not found or is not accessible.");
        }
    }

    public java.util.List<GitHubApiClient.IssueComment> getIssueComments(
            long installationId, String owner, String repository, long issueNumber) {
        try {
            return apiClient.listIssueComments(
                    bearer(installationToken(installationId)), configuration.apiVersion(),
                    owner, repository, issueNumber);
        } catch (ProviderException e) {
            throw e;
        } catch (WebApplicationException e) {
            throw mapResource(e, "GitHub issue comments are not accessible.");
        }
    }
    private String appJwt() {
        Instant now = Instant.now();
        return Jwt.issuer(configuration.appId())
                .issuedAt(now.minusSeconds(60))
                .expiresAt(now.plusSeconds(540))
                .sign(privateKey());
    }

    private PrivateKey privateKey() {
        PrivateKey current = privateKey;
        if (current != null) return current;
        synchronized (this) {
            if (privateKey == null) {
                try {
                    String privateKeyConfiguration = configuration.privateKey();
                    privateKey = KeyUtils.decodePrivateKey(privateKeyConfiguration.replace("\\n", "\n"));
                } catch (Exception e) {
                    throw new IllegalStateException("GitHub App private key is invalid.", e);
                }
            }
            return privateKey;
        }
    }

    private static void validateInstallation(GitHubApiClient.Installation installation) {
        if (installation.suspendedAt() != null) {
            throw new ProviderException(409, "The GitHub App installation is suspended.");
        }
        Map<String, String> permissions = installation.permissions();
        if (!readable(permissions, "contents") || !readable(permissions, "issues")) {
            throw new ProviderException(403,
                    "The GitHub App requires read access to repository contents and issues.");
        }
    }

    private static boolean readable(Map<String, String> permissions, String name) {
        if (permissions == null) return false;
        String value = permissions.get(name);
        return "read".equals(value) || "write".equals(value);
    }

    private static ProviderException mapResource(WebApplicationException e, String notFoundMessage) {
        if (e.getResponse() != null && e.getResponse().getStatus() == 404) {
            return new ProviderException(404, notFoundMessage);
        }
        return map(e);
    }
    private static ProviderException map(WebApplicationException e) {
        int status = e.getResponse() == null ? 502 : e.getResponse().getStatus();
        return switch (status) {
            case 401 -> new ProviderException(401, "GitHub authorization has expired or was revoked.");
            case 403 -> new ProviderException(403, "GitHub denied access or required permissions are missing.");
            case 404 -> new ProviderException(404, "The GitHub App installation no longer exists.");
            default -> new ProviderException(502, "GitHub is temporarily unavailable.");
        };
    }

    private static String bearer(String token) { return "Bearer " + token; }

    public static class ProviderException extends RuntimeException {
        private final int status;
        public ProviderException(int status, String message) {
            super(message);
            this.status = status;
        }
        public int status() { return status; }
    }
}
