package com.backlogr.intelligence.code;

public final class CodeIntelligenceFailureConstants {
    public static final int MESSAGE_MAX_LENGTH = 500;

    private CodeIntelligenceFailureConstants() {}

    public enum Code {
        AI_PROVIDER_AUTHENTICATION_FAILED,
        CACHE_UNAVAILABLE,
        SOURCE_PROVIDER_AUTHENTICATION_FAILED,
        SOURCE_NOT_FOUND,
        EMBEDDING_PROVIDER_FAILED,
        INDEX_STORAGE_FAILED,
        INDEXING_FAILED
    }

    public enum Stage {
        QUEUING_INDEX,
        VALIDATING_CREDENTIAL,
        RESOLVING_REVISION,
        LISTING_FILES,
        PROFILING_REPOSITORY,
        LOADING_CHUNKS,
        EMBEDDING_CHUNKS,
        REPLACING_VECTOR_INDEX,
        STORING_VECTOR_INDEX,
        MARKING_READY
    }
}
