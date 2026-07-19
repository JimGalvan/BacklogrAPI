package com.backlogr.connections.providers.github;

import com.backlogr.connections.config.GitHubAppConfiguration;
import com.backlogr.connections.providers.github.dto.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import java.util.Map;

@ApplicationScoped
public class GitHubAppService {
    @Inject @RestClient GitHubOAuthClient oauthClient;
    @Inject @RestClient GitHubApiClient apiClient;
    @Inject GitHubAppJwtService jwtService;
    @Inject GitHubAppConfiguration configuration;

    public GitHubInstallation authorize(String code, long installationId) {
        if (code == null || code.isBlank()) throw new GitHubProviderException(400, "GitHub authorization code is missing.");
        try {
            GitHubOAuthTokenResponse token = oauthClient.exchange(
                    configuration.clientId(), configuration.clientSecret(), code);
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                throw new GitHubProviderException(401, "GitHub user authorization failed.");
            }
            GitHubInstallationsResponse response = apiClient.listUserInstallations(
                    bearer(token.accessToken()), configuration.apiVersion(), 100);
            GitHubInstallation installation = response.installations().stream()
                    .filter(item -> item.id() == installationId)
                    .findFirst()
                    .orElseThrow(() -> new GitHubProviderException(403,
                            "The GitHub installation is not accessible to the authorizing user."));
            validateInstallation(installation);
            return installation;
        } catch (GitHubProviderException e) {
            throw e;
        } catch (WebApplicationException e) {
            throw map(e);
        }
    }

    public GitHubInstallation test(long installationId) {
        try {
            GitHubInstallation installation = apiClient.getInstallation(
                    bearer(jwtService.create()), configuration.apiVersion(), installationId);
            validateInstallation(installation);
            GitHubInstallationTokenResponse token = apiClient.createInstallationToken(
                    bearer(jwtService.create()), configuration.apiVersion(), installationId);
            apiClient.listInstallationRepositories(
                    bearer(token.token()), configuration.apiVersion(), 1);
            return installation;
        } catch (GitHubProviderException e) {
            throw e;
        } catch (WebApplicationException e) {
            throw map(e);
        }
    }

    private static void validateInstallation(GitHubInstallation installation) {
        if (installation.suspendedAt() != null) {
            throw new GitHubProviderException(409, "The GitHub App installation is suspended.");
        }
        Map<String, String> permissions = installation.permissions();
        if (!readable(permissions, "contents") || !readable(permissions, "issues")) {
            throw new GitHubProviderException(403,
                    "The GitHub App requires read access to repository contents and issues.");
        }
    }

    private static boolean readable(Map<String, String> permissions, String name) {
        if (permissions == null) return false;
        String value = permissions.get(name);
        return "read".equals(value) || "write".equals(value);
    }

    private static GitHubProviderException map(WebApplicationException e) {
        int status = e.getResponse() == null ? 502 : e.getResponse().getStatus();
        return switch (status) {
            case 401 -> new GitHubProviderException(401, "GitHub authorization has expired or was revoked.");
            case 403 -> new GitHubProviderException(403, "GitHub denied access or required permissions are missing.");
            case 404 -> new GitHubProviderException(404, "The GitHub App installation no longer exists.");
            default -> new GitHubProviderException(502, "GitHub is temporarily unavailable.");
        };
    }

    private static String bearer(String token) { return "Bearer " + token; }
}
