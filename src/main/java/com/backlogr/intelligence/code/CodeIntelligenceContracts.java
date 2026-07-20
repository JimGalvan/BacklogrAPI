package com.backlogr.intelligence.code;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CodeIntelligenceContracts {
    private CodeIntelligenceContracts() {}

    public enum IndexStatus {
        INDEXING,
        READY,
        FAILED
    }

    public record SourceLocator(
            String externalSourceId,
            String organization,
            String projectReference,
            String name,
            String defaultBranch) {}

    public record Credential(String scheme, String value, Instant expiresAt) {}

    public record IndexRequest(
            UUID requestId,
            UUID workspaceId,
            UUID sourceId,
            String provider,
            String sourceType,
            SourceLocator locator,
            String revision,
            Credential credential) {}

    public record IndexResponse(
            UUID jobId,
            UUID requestId,
            UUID workspaceId,
            UUID sourceId,
            IndexStatus status,
            String revision) {}

    public record RetrievalRequest(
            UUID requestId,
            UUID workspaceId,
            List<UUID> sourceIds,
            String query,
            int maxChunks,
            int maxCharacters) {}

    public record SourceProfile(
            UUID workspaceId,
            UUID sourceId,
            String revision,
            String type,
            String purpose,
            List<String> capabilities,
            String stack,
            List<String> integrations,
            String data,
            String architecture) {}

    public record SourceReference(
            UUID sourceId,
            String provider,
            String sourceName,
            String revision,
            String path,
            Integer startLine,
            Integer endLine,
            String text,
            double score) {}

    public record RetrievalResponse(
            UUID requestId,
            UUID workspaceId,
            List<SourceProfile> profiles,
            List<SourceReference> chunks,
            List<String> warnings) {}
}
