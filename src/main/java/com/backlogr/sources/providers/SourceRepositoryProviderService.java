package com.backlogr.sources.providers;

import com.backlogr.connections.domain.Provider;
import com.backlogr.sources.domain.SourceRepositoryMetadata;
import com.backlogr.sources.domain.SourceRepositoryPath;

import java.net.URI;

/**
 * Pluggable provider integration for a code-hosting service (Azure DevOps, GitHub, ...).
 * Add a new provider by implementing this interface as a CDI bean;
 * {@link SourceRepositoryProviderResolver} discovers it automatically.
 */
public interface SourceRepositoryProviderService {

    /** The provider this service handles; used to look up the user's stored token. */
    Provider getProvider();

    /** Whether this provider recognizes the given repository URL (host-based). */
    boolean matchesProviderHost(URI repositoryUrl);

    /**
     * Parse a repository URL into a provider-agnostic path (organization / project / repository).
     *
     * @throws IllegalArgumentException if the URL is not a valid repository URL for this provider
     */
    SourceRepositoryPath getSourceRepositoryPath(URI repositoryUrl);

    /**
     * Fetch repository metadata from the provider's API, authenticating with the user's PAT.
     *
     * @throws jakarta.ws.rs.WebApplicationException if the provider rejects the request
     */
    SourceRepositoryMetadata fetchMetadata(SourceRepositoryPath repositoryPath, String personalAccessToken);
}
