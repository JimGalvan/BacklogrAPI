package com.backlogr.domain.enums;

/**
 * Lifecycle of a connected {@link com.backlogr.domain.entities.sourcerepository.SourceRepository}.
 * Profiling is a separate, user-initiated step, so a freshly added repository stays
 * {@code CONNECTED} until the user requests a profile.
 */
public enum RepositoryStatus {
    CONNECTED,
    PROFILING,
    PROFILED,
    FAILED
}
