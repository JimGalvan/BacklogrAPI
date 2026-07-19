package com.backlogr.connections.domain.dto;

public record AuthorizationCallbackResponse(
        ConnectionResponse connection,
        ConnectionTargetResponse target,
        String returnPath) {}
