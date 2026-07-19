package com.backlogr.sources.domain;

/**
 * Lifecycle of a connected {@link Source}. Profiling is a separate, user-initiated step,
 * so a freshly added source stays {@code CONNECTED} until the user requests a profile.
 */
public enum SourceStatus {
    CONNECTED,
    PROFILING,
    PROFILED,
    FAILED
}
