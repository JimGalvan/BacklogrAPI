package com.backlogr.domain.dto.repository;

import jakarta.validation.constraints.NotBlank;

/**
 * The provider is inferred from the URL host, then matched to the user's stored token —
 * no explicit provider field is required.
 */
public record AddSourceRepositoryRequest(
    @NotBlank
    String repositoryUrl
) {}
