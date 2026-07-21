package com.backlogr.intelligence.core;

public final class RelevantFilesConstants {

    private RelevantFilesConstants() {
    }

    public static final int MAX_FILES = 10;
    public static final int MAX_MATCHES_PER_FILE = 2;
    public static final int RETRIEVAL_MAX_CHUNKS = MAX_FILES * MAX_MATCHES_PER_FILE;
    public static final int RETRIEVAL_MAX_CHARACTERS = 40_000;
    public static final String CACHE_CONTRACT = "contract:v2:file-discovery";
}
