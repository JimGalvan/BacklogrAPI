package com.backlogr.connections.providers.github.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record GitHubInstallationsResponse(
        @JsonProperty("total_count") int totalCount,
        List<GitHubInstallation> installations) {}
