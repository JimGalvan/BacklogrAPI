package com.backlogr.domain.dto.onboarding;

import com.backlogr.domain.dto.workspace.WorkspaceResponse;

public record OnboardingResponse(
        boolean completed,
        OnboardingStep suggestedStep,
        WorkspaceResponse defaultWorkspace,
        OnboardingSummary connection,
        OnboardingSummary source,
        OnboardingSummary ticket
) {}
