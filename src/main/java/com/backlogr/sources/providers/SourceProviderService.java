package com.backlogr.sources.providers;

import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderResourceType;
import com.backlogr.sources.domain.SourceMetadata;
import com.backlogr.sources.domain.SourceLocator;
import com.backlogr.sources.domain.SourceAccessCredential;

import java.net.URI;

/**
 * Pluggable provider integration for an external source host (GitHub, Azure DevOps, Figma, ...).
 * Add a new provider by implementing this interface as a CDI bean;
 * {@link SourceProviderResolver} discovers it automatically.
 */
public interface SourceProviderService {

    /** The provider this service handles; used to look up the user's connection. */
    Provider getProvider();

    /** The kind of source this provider integration yields (repository, design file, ...). */
    ProviderResourceType getSourceType();

    /** Whether this provider recognizes the given source URL (host-based). */
    boolean matchesProviderHost(URI sourceUrl);

    /**
     * Parse a source URL into a provider-agnostic locator.
     *
     * @throws IllegalArgumentException if the URL is not a valid source URL for this provider
     */
    SourceLocator getSourceLocator(URI sourceUrl);

    /**
     * Fetch source metadata from the provider's API, deriving credentials from the user's
     * connection according to its {@link com.backlogr.connections.domain.AuthMethod}.
     *
     * @throws jakarta.ws.rs.WebApplicationException if the provider rejects the request
     */
    SourceMetadata fetchMetadata(SourceLocator sourceLocator, Connection connection);

    /** Resolve a short-lived or delegated credential for internal source processing. */
    SourceAccessCredential resolveAccessCredential(Connection connection);
}
