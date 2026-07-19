package com.backlogr.sources.domain;

/**
 * Provider-agnostic location of a source, parsed from a pasted URL — the ordered segments
 * that get assembled into the provider's API path. {@code projectReference} is optional
 * (Azure DevOps has it; GitHub does not). Non-repository source types (e.g. a Figma project)
 * will generalize this shape when they arrive.
 */
public record SourceLocator(
    String organization,
    String projectReference,
    String slug
) {}
