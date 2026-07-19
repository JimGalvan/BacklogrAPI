package com.backlogr.onboarding.domain;

import java.util.UUID;

public record OnboardingSummary(UUID id, String displayName, String status) {}
