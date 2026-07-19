package com.backlogr.onboarding.domain;

import com.backlogr.workspaces.domain.dto.WorkspaceResponse;

public record OnboardingResponse(
        boolean completed,
        OnboardingStep suggestedStep,
        WorkspaceResponse defaultWorkspace,
        OnboardingSummary connection,
        OnboardingSummary source,
        OnboardingSummary ticket
) {}
