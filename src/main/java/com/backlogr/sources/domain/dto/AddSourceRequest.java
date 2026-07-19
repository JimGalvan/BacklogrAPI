package com.backlogr.sources.domain.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * The provider is inferred from the URL host, then matched to the user's connection —
 * no explicit provider field is required.
 */
public record AddSourceRequest(
    @NotBlank
    String url
) {}
