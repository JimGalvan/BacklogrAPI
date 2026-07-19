package com.backlogr.connections.domain.dto;

import com.backlogr.connections.domain.Provider;
import jakarta.validation.constraints.NotNull;

public record AuthorizationRequest(@NotNull Provider provider, String returnPath) {}
