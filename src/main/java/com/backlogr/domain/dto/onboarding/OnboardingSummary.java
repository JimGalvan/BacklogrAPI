package com.backlogr.domain.dto.onboarding;

import java.util.UUID;

public record OnboardingSummary(UUID id, String displayName, String status) {}
