package com.backlogr.sources.domain;

/**
 * Normalized source metadata fetched from a provider's API.
 */
public record SourceMetadata(
    String externalSourceId,
    String name,
    String defaultBranch,
    String remoteUrl,
    String webUrl
) {}
