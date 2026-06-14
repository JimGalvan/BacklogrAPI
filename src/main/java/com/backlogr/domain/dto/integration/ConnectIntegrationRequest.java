package com.backlogr.domain.dto.integration;

import com.backlogr.domain.enums.Provider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ConnectIntegrationRequest(
    @NotNull
    Provider provider,
    @NotBlank
    String personalAccessToken
) {}
