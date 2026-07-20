package com.backlogr.sources.domain;

import java.time.Instant;

/** A request-scoped credential delegated to the internal source-intelligence service. */
public record SourceAccessCredential(
        String scheme,
        String value,
        Instant expiresAt
) {}
