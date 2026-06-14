package com.backlogr.domain.model;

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
