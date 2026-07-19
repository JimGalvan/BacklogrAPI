package com.backlogr.connections.domain.dto;

import com.backlogr.connections.domain.Provider;
import java.time.Instant;

public record AuthorizationResponse(Provider provider, String url, Instant expiresAt) {}
