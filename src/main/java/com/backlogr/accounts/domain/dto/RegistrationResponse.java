package com.backlogr.accounts.domain.dto;

import com.backlogr.accounts.domain.dto.UserResponse;
import com.backlogr.workspaces.domain.dto.WorkspaceResponse;

public record RegistrationResponse(
        UserResponse user,
        String token,
        String refreshToken,
        WorkspaceResponse defaultWorkspace
) {}
