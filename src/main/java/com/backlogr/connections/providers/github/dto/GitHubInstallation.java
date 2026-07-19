package com.backlogr.connections.providers.github.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.Map;

public record GitHubInstallation(
        long id,
        GitHubAccount account,
        @JsonProperty("target_type") String targetType,
        Map<String, String> permissions,
        @JsonProperty("repository_selection") String repositorySelection,
        @JsonProperty("suspended_at") Instant suspendedAt) {}
