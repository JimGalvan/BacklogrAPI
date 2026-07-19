package com.backlogr.domain.dto.auth;

import com.backlogr.domain.dto.user.UserResponse;
import com.backlogr.domain.dto.workspace.WorkspaceResponse;

public record RegistrationResponse(
        UserResponse user,
        String token,
        String refreshToken,
        WorkspaceResponse defaultWorkspace
) {}
