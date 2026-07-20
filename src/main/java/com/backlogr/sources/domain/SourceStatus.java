package com.backlogr.sources.domain;

/**
 * Lifecycle of a connected {@link Source}. Eligible repository sources begin profiling
 * automatically after creation and can be re-profiled explicitly.
 */
public enum SourceStatus {
    CONNECTED,
    PROFILING,
    PROFILED,
    FAILED
}
