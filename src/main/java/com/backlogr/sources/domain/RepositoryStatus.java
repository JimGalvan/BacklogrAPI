package com.backlogr.sources.domain;

/**
 * Lifecycle of a connected {@link com.backlogr.sources.domain.SourceRepository}.
 * Profiling is a separate, user-initiated step, so a freshly added repository stays
 * {@code CONNECTED} until the user requests a profile.
 */
public enum RepositoryStatus {
    CONNECTED,
    PROFILING,
    PROFILED,
    FAILED
}
