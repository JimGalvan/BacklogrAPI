package com.backlogr.sources.domain;

/**
 * Normalized repository metadata fetched from a provider's API.
 */
public record SourceRepositoryMetadata(
    String externalRepositoryId,
    String name,
    String defaultBranch,
    String remoteUrl,
    String webUrl
) {}
