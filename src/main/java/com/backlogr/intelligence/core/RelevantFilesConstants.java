package com.backlogr.intelligence.core;

public final class RelevantFilesConstants {

    private RelevantFilesConstants() {
    }

    public static final int MAX_FILES = 10;
    public static final int MAX_MATCHES_PER_FILE = 2;
    public static final int RETRIEVAL_MAX_CHUNKS = MAX_FILES * MAX_MATCHES_PER_FILE;
    public static final int RETRIEVAL_MAX_CHARACTERS = 40_000;
    public static final String RETRIEVAL_VERSION_V1 = "v1";
    public static final String RETRIEVAL_VERSION_V2 = "v2";
    public static final String CACHE_CONTRACT_V1 = "contract:v1:rollback";
    public static final String CACHE_CONTRACT_V2 = "contract:v2:module-aware-file-discovery";
}
