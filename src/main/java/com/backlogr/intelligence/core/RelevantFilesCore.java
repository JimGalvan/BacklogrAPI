package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import com.backlogr.intelligence.cache.InsightCache;
import com.backlogr.intelligence.cache.InsightCacheConstants;
import com.backlogr.intelligence.cache.InsightCacheKeyFactory;
import com.backlogr.intelligence.domain.dto.RelevantFilesResponse;
import com.backlogr.intelligence.domain.dto.RelevantFilesResponse.Grounding;
import com.backlogr.intelligence.domain.dto.RelevantFilesResponse.RelevantFile;
import com.backlogr.intelligence.domain.dto.RelevantFilesResponse.RelevantMatch;
import com.backlogr.sources.domain.Source;
import com.backlogr.sources.repository.SourceRepository;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketContextCore;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@ApplicationScoped
public class RelevantFilesCore {

    private static final Logger logger = Logger.getLogger(RelevantFilesCore.class);

    @Inject
    TicketCore ticketCore;

    @Inject
    TicketContextCore ticketContextCore;

    @Inject
    TicketContentFormatter ticketContentFormatter;

    @Inject
    CodeIntelligenceGateway codeIntelligenceGateway;

    @Inject
    SourceRepository sourceRepository;

    @Inject
    SourceWebUrlBuilder sourceWebUrlBuilder;

    @Inject
    InsightCache insightCache;

    @Inject
    InsightCacheKeyFactory insightCacheKeyFactory;

    @ConfigProperty(name = "relevant-files.retrieval-version", defaultValue = "v2")
    String retrievalVersion;

    public Result<RelevantFilesResponse> getRelevantFiles(
            UUID userId,
            UUID workspaceId,
            String ticketKey) {
        return getRelevantFiles(userId, workspaceId, ticketKey, false);
    }

    public Result<RelevantFilesResponse> getRelevantFiles(
            UUID userId,
            UUID workspaceId,
            String ticketKey,
            boolean refresh) {
        Result<TicketWithComments> ticketResult =
                ticketCore.getTicketWithComments(userId, workspaceId, ticketKey);
        if (!ticketResult.isSuccess()) return ticketResult.asError();

        List<UUID> sourceIds = ticketContextCore.selectedReadySourceIds(workspaceId, ticketKey);
        if (sourceIds.isEmpty()) {
            boolean indexing = ticketContextCore.hasSelectedSourceStillIndexing(workspaceId, ticketKey);
            return Result.ok(new RelevantFilesResponse(Grounding.TICKET, indexing, List.of(), List.of()));
        }

        TicketWithComments ticketWithComments = ticketResult.getValue();
        String legacyTicketContext = ticketContentFormatter.formatTicket(ticketWithComments);
        CodeIntelligenceContracts.FileDiscoveryTicketContext v2TicketContext =
                fileDiscoveryTicketContext(ticketWithComments);
        String v2Query = fileDiscoveryQuery(v2TicketContext);
        boolean useV1Rollback = useV1Rollback();
        String retrievalContext = useV1Rollback ? legacyTicketContext : v2Query;
        Map<UUID, Source> sourcesById = sourceRepository.findByWorkspaceId(workspaceId).stream()
                .collect(Collectors.toMap(source -> source.id, Function.identity(), (first, second) -> first));
        String cacheKey = relevantFilesCacheKey(
                workspaceId,
                ticketWithComments,
                retrievalContext,
                sourceIds,
                sourcesById,
                useV1Rollback
                        ? RelevantFilesConstants.CACHE_CONTRACT_V1
                        : RelevantFilesConstants.CACHE_CONTRACT_V2);
        if (refresh) {
            insightCache.recordBypass(InsightCacheConstants.RELEVANT_FILES, cacheKey);
        } else {
            var cached = insightCache.get(
                    InsightCacheConstants.RELEVANT_FILES, cacheKey, RelevantFilesResponse.class);
            if (cached.isPresent()) return Result.ok(cached.get());
        }

        try {
            CodeIntelligenceContracts.RetrievalResponse retrieval;
            if (useV1Rollback) {
                retrieval = codeIntelligenceGateway.retrieve(
                        new CodeIntelligenceContracts.RetrievalRequest(
                            UUID.randomUUID(),
                            workspaceId,
                            sourceIds,
                            legacyTicketContext,
                            RelevantFilesConstants.RETRIEVAL_MAX_CHUNKS,
                            RelevantFilesConstants.RETRIEVAL_MAX_CHARACTERS));
            } else {
                retrieval = codeIntelligenceGateway.retrieveFiles(
                        new CodeIntelligenceContracts.FileDiscoveryRequest(
                                UUID.randomUUID(),
                                workspaceId,
                                sourceIds,
                                v2Query,
                                RelevantFilesConstants.RETRIEVAL_MAX_CHUNKS,
                                RelevantFilesConstants.RETRIEVAL_MAX_CHARACTERS,
                                v2TicketContext));
            }
            RelevantFilesResponse response = toResponse(retrieval, sourcesById);
            insightCache.put(
                    InsightCacheConstants.RELEVANT_FILES,
                    cacheKey,
                    response,
                    RelevantFilesResponse.class);
            return Result.ok(response);
        } catch (RuntimeException exception) {
            logger.warnf(
                    "relevant_files_retrieval_failed workspace_id=%s ticket_key=%s selected_sources=%d failure=%s",
                    workspaceId, ticketKey, sourceIds.size(), exception.getClass().getSimpleName());
            logger.debug("Relevant files retrieval failure", exception);
            return Result.internalError("Relevant files are temporarily unavailable.");
        }
    }

    private boolean useV1Rollback() {
        return RelevantFilesConstants.RETRIEVAL_VERSION_V1.equalsIgnoreCase(retrievalVersion);
    }

    private CodeIntelligenceContracts.FileDiscoveryTicketContext fileDiscoveryTicketContext(
            TicketWithComments ticketWithComments) {
        var ticket = ticketWithComments.ticket();
        List<String> comments = ticketWithComments.comments() == null
                ? List.of()
                : ticketWithComments.comments().stream()
                        .map(comment -> ticketContentFormatter.extractText(comment.body()).strip())
                        .filter(body -> !body.isBlank())
                        .toList();
        return new CodeIntelligenceContracts.FileDiscoveryTicketContext(
                ticket.title(),
                ticketContentFormatter.extractText(ticket.description()).strip(),
                ticket.tags() == null ? List.of() : ticket.tags(),
                comments);
    }

    private static String fileDiscoveryQuery(
            CodeIntelligenceContracts.FileDiscoveryTicketContext context) {
        List<String> sections = new ArrayList<>();
        if (context.title() != null && !context.title().isBlank()) {
            sections.add("Title:\n" + context.title().strip());
        }
        if (context.tags() != null && !context.tags().isEmpty()) {
            sections.add("Tags:\n" + String.join(", ", context.tags()));
        }
        if (context.description() != null && !context.description().isBlank()) {
            sections.add("Description:\n" + context.description().strip());
        }
        if (context.comments() != null && !context.comments().isEmpty()) {
            sections.add("Comments:\n" + String.join("\n", context.comments()));
        }
        return String.join("\n\n", sections);
    }

    private String relevantFilesCacheKey(
            UUID workspaceId,
            TicketWithComments ticket,
            String ticketContext,
            List<UUID> sourceIds,
            Map<UUID, Source> sourcesById,
            String cacheContract) {
        List<String> parts = new ArrayList<>();
        parts.add(cacheContract);
        parts.add(ticketContext);
        parts.add(Integer.toString(RelevantFilesConstants.RETRIEVAL_MAX_CHUNKS));
        parts.add(Integer.toString(RelevantFilesConstants.RETRIEVAL_MAX_CHARACTERS));
        for (UUID sourceId : sourceIds) {
            Source source = sourcesById.get(sourceId);
            parts.add("source-id:" + sourceId);
            parts.add("source-state:" + (source == null ? "unknown" : source.status));
            parts.add("source-revision:" + (source == null ? "unknown" : source.indexedRevision));
        }
        return insightCacheKeyFactory.create(
                InsightCacheConstants.RELEVANT_FILES,
                workspaceId,
                ticket.ticket().id(),
                parts);
    }

    private RelevantFilesResponse toResponse(
            CodeIntelligenceContracts.RetrievalResponse retrieval,
            Map<UUID, Source> sourcesById) {
        List<CodeIntelligenceContracts.SourceReference> chunks =
                retrieval == null || retrieval.chunks() == null ? List.of() : retrieval.chunks();
        Map<FileKey, FileAccumulator> files = new LinkedHashMap<>();
        for (CodeIntelligenceContracts.SourceReference chunk : chunks) {
            if (chunk == null || chunk.sourceId() == null || chunk.path() == null || chunk.path().isBlank()
                    || chunk.text() == null || chunk.text().isBlank()) {
                continue;
            }
            FileKey key = new FileKey(chunk.sourceId(), chunk.revision(), chunk.path());
            FileAccumulator file = files.get(key);
            if (file == null) {
                if (files.size() >= RelevantFilesConstants.MAX_FILES) continue;
                file = new FileAccumulator(
                        chunk.sourceId(), chunk.sourceName(), chunk.revision(), chunk.path(),
                        sourcesById.get(chunk.sourceId()), sourceWebUrlBuilder);
                files.put(key, file);
            }
            file.add(chunk);
        }

        List<RelevantFile> responseFiles = files.values().stream()
                .map(FileAccumulator::toResponse)
                .toList();
        List<String> warnings = retrieval == null || retrieval.warnings() == null
                ? List.of()
                : retrieval.warnings().stream().map(RelevantFilesCore::userSafeWarning).toList();
        return new RelevantFilesResponse(Grounding.TICKET_AND_CODE, false, responseFiles, warnings);
    }

    private static String userSafeWarning(String warning) {
        if (warning == null) return "";
        return warning.replaceAll(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
                "a selected source").replaceAll("\\s{2,}", " ").strip();
    }

    private record FileKey(UUID sourceId, String revision, String path) {
    }

    private static final class FileAccumulator {
        private final UUID sourceId;
        private final String sourceName;
        private final String revision;
        private final String path;
        private final Source source;
        private final SourceWebUrlBuilder webUrlBuilder;
        private final List<RelevantMatch> matches = new ArrayList<>();

        private FileAccumulator(
                UUID sourceId,
                String sourceName,
                String revision,
                String path,
                Source source,
                SourceWebUrlBuilder webUrlBuilder) {
            this.sourceId = sourceId;
            this.sourceName = sourceName;
            this.revision = revision;
            this.path = path;
            this.source = source;
            this.webUrlBuilder = webUrlBuilder;
        }

        private void add(CodeIntelligenceContracts.SourceReference chunk) {
            if (matches.size() >= RelevantFilesConstants.MAX_MATCHES_PER_FILE
                    || chunk.text() == null || chunk.text().isBlank()) {
                return;
            }
            boolean duplicate = matches.stream().anyMatch(match -> match.excerpt().equals(chunk.text()));
            if (!duplicate) {
                String matchUrl = webUrlBuilder.build(
                        source, revision, path, chunk.startLine(), chunk.endLine());
                matches.add(new RelevantMatch(chunk.startLine(), chunk.endLine(), chunk.text(), matchUrl));
            }
        }

        private RelevantFile toResponse() {
            String fileUrl = webUrlBuilder.build(source, revision, path, null, null);
            return new RelevantFile(sourceId, sourceName, revision, path, fileUrl, matches);
        }
    }
}
