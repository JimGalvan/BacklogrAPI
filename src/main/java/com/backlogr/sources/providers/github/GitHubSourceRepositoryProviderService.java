package com.backlogr.sources.providers.github;

import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionTarget;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.providers.github.GitHubApiClient;
import com.backlogr.connections.providers.github.GitHubAppService;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import com.backlogr.sources.domain.SourceRepositoryMetadata;
import com.backlogr.sources.domain.SourceRepositoryPath;
import com.backlogr.sources.providers.SourceRepositoryProviderService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
public class GitHubSourceRepositoryProviderService implements SourceRepositoryProviderService {

    private static final String HOST = "github.com";

    // https://github.com/{owner}/{repository}, optionally ending in .git
    private static final Pattern REPOSITORY_URL = Pattern.compile(
        "^https://(?:www\\.)?github\\.com/([^/]+)/([^/?#]+?)(?:\\.git)?/?$", Pattern.CASE_INSENSITIVE);

    @Inject GitHubAppService gitHub;
    @Inject ConnectionTargetRepository targetRepository;

    @Override
    public Provider getProvider() {
        return Provider.GITHUB;
    }

    @Override
    public boolean matchesProviderHost(URI repositoryUrl) {
        String host = repositoryUrl.getHost();
        return host != null && (host.equalsIgnoreCase(HOST) || host.equalsIgnoreCase("www." + HOST));
    }

    @Override
    public SourceRepositoryPath getSourceRepositoryPath(URI repositoryUrl) {
        Matcher matcher = REPOSITORY_URL.matcher(repositoryUrl.toString());
        if (!matcher.find()) {
            throw new IllegalArgumentException(
                "Not a valid GitHub repository URL. Expected https://github.com/{owner}/{repository}");
        }
        String organization = decode(matcher.group(1));
        String repositorySlug = decode(matcher.group(2));
        return new SourceRepositoryPath(organization, null, repositorySlug);
    }

    @Override
    public SourceRepositoryMetadata fetchMetadata(SourceRepositoryPath repositoryPath, Connection connection) {
        ConnectionTarget target = targetRepository.findActiveByConnectionId(connection.id).orElse(null);
        if (target == null) {
            throw new WebApplicationException("The GitHub connection has no active installation.", 401);
        }
        try {
            GitHubApiClient.Repository repository = gitHub.getRepository(
                    Long.parseLong(target.externalTargetId),
                    repositoryPath.organization(),
                    repositoryPath.slug());
            return new SourceRepositoryMetadata(
                    Long.toString(repository.id()),
                    repository.name(),
                    repository.defaultBranch(),
                    repository.cloneUrl(),
                    repository.htmlUrl());
        } catch (GitHubAppService.ProviderException e) {
            throw new WebApplicationException(e.getMessage(), e.status());
        }
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
