package com.backlogr.sources.domain;

/**
 * Provider-agnostic location of a repository, parsed from a pasted URL — the ordered segments
 * (organization, projectReference, repository) that get assembled into the provider's API path.
 * {@code projectReference} is optional (Azure DevOps has it; GitHub does not).
 */
public record SourceRepositoryPath(
    String organization,
    String projectReference,
    String slug
) {}
