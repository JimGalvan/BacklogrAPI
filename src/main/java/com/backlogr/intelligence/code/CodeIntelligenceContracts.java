package com.backlogr.intelligence.code;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Wire contracts shared with the code-intelligence service. The same shapes exist in
 * Code-themed (domain/dto/intelligence/contracts.py) and, for IndexFailure, in the
 * frontend (Backlogr src/app/models/source.model.ts) — change them together.
 */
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

    public record IndexFailure(
            CodeIntelligenceFailureConstants.Code code,
            CodeIntelligenceFailureConstants.Stage stage,
            String message,
            boolean canRetry) {}

    public record IndexResponse(
            UUID jobId,
            UUID requestId,
            UUID workspaceId,
            UUID sourceId,
            IndexStatus status,
            String revision,
            IndexFailure failure) {}

    public record RetrievalRequest(
            UUID requestId,
            UUID workspaceId,
            List<UUID> sourceIds,
            String query,
            int maxChunks,
            int maxCharacters) {}

    /** V2 file-discovery request, intentionally separate from V1 RetrievalRequest. */
    public record FileDiscoveryRequest(
            UUID requestId,
            UUID workspaceId,
            List<UUID> sourceIds,
            String query,
            int maxChunks,
            int maxCharacters,
            FileDiscoveryTicketContext ticketContext) {}

    public record FileDiscoveryTicketContext(
            String title,
            String description,
            List<String> tags,
            List<String> comments) {}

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
