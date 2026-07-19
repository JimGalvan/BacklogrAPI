package com.backlogr.workspaces.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateWorkspaceRequest(
    @NotBlank
    String name,
    @NotNull
    UUID ownerId
) {}
