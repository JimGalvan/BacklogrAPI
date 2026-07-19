package com.backlogr.connections.providers.github.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record GitHubOAuthTokenResponse(
        @JsonProperty("access_token") String accessToken,
        String tokenType,
        String scope,
        String error,
        @JsonProperty("error_description") String errorDescription) {}
