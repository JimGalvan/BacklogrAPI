package com.backlogr.connections.domain;

import java.time.Instant;

public record AuthTokens(
    String accessToken,
    String refreshToken,
    Instant tokenExpiry
) {}
