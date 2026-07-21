package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Provider;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import com.backlogr.intelligence.cache.InsightCache;
import com.backlogr.intelligence.cache.InsightCacheKeyFactory;
import com.backlogr.intelligence.domain.dto.RelevantFilesResponse;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketContextCore;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelevantFilesCoreTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID WORKSPACE_ID = UUID.randomUUID();
    private static final UUID SOURCE_ID = UUID.randomUUID();
    private static final String TICKET_KEY = "backlogr:demo#42";

    @Test
    void groupsBoundedRelevantFilesAndPreservesRetrievalOrder() {
        List<CodeIntelligenceContracts.SourceReference> chunks = new ArrayList<>();
        chunks.add(reference(SOURCE_ID, "src/first.java", "first excerpt", 10, 18));
        chunks.add(reference(SOURCE_ID, "src/first.java", "second excerpt", 30, 38));
        chunks.add(reference(SOURCE_ID, "src/first.java", "second excerpt", 30, 38));
        for (int number = 2; number <= 11; number++) {
            chunks.add(reference(
                    UUID.randomUUID(),
                    "src/file-" + number + ".java",
                    "excerpt " + number,
                    null,
                    null));
        }
        StubGateway gateway = new StubGateway(new CodeIntelligenceContracts.RetrievalResponse(
                UUID.randomUUID(), WORKSPACE_ID, List.of(), chunks, List.of("One source was not ready.")));
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(SOURCE_ID), gateway);

        Result<RelevantFilesResponse> result =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertTrue(result.isSuccess());
        RelevantFilesResponse response = result.getValue();
        assertEquals(RelevantFilesResponse.Grounding.TICKET_AND_CODE, response.grounding());
        assertEquals(10, response.files().size());
        assertEquals("src/first.java", response.files().getFirst().path());
        assertEquals(2, response.files().getFirst().matches().size());
        assertEquals(10, response.files().getFirst().matches().getFirst().startLine());
        assertEquals("src/file-10.java", response.files().getLast().path());
        assertEquals(List.of("One source was not ready."), response.warnings());

        CodeIntelligenceContracts.FileDiscoveryRequest request = gateway.requests.getFirst();
        assertEquals(WORKSPACE_ID, request.workspaceId());
        assertEquals(List.of(SOURCE_ID), request.sourceIds());
        assertEquals(RelevantFilesConstants.RETRIEVAL_MAX_CHUNKS, request.maxChunks());
        assertEquals(RelevantFilesConstants.RETRIEVAL_MAX_CHARACTERS, request.maxCharacters());
        assertTrue(request.query().contains("Title:\nRelevant files"));
        assertEquals("Relevant files", request.ticketContext().title());
        assertEquals(
                List.of("The viewer should use selected sources."),
                request.ticketContext().comments());
        assertFalse(request.query().contains("id=9001"));
        assertFalse(request.query().contains("reviewer@example.com"));
        assertFalse(request.query().contains("Provider: GITHUB"));
    }

    @Test
    void usesUnchangedV1ContractWhenRollbackIsEnabled() {
        StubGateway gateway = new StubGateway(new CodeIntelligenceContracts.RetrievalResponse(
                UUID.randomUUID(), WORKSPACE_ID, List.of(),
                List.of(reference(SOURCE_ID, "src/legacy.java", "legacy excerpt", 1, 2)),
                List.of()));
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(SOURCE_ID), gateway);
        core.retrievalVersion = RelevantFilesConstants.RETRIEVAL_VERSION_V1;

        RelevantFilesResponse response =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY).getValue();

        assertEquals("src/legacy.java", response.files().getFirst().path());
        assertTrue(gateway.requests.isEmpty());
        assertEquals(1, gateway.legacyRequests.size());
        assertTrue(gateway.legacyRequests.getFirst().query().contains("id=9001"));
        assertTrue(gateway.legacyRequests.getFirst().query().contains("reviewer@example.com"));
    }

    @Test
    void returnsTicketGroundingWithoutCallingRetrievalWhenNoReadySourceIsSelected() {
        StubGateway gateway = new StubGateway(null);
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(), gateway);

        Result<RelevantFilesResponse> result =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertTrue(result.isSuccess());
        assertEquals(RelevantFilesResponse.Grounding.TICKET, result.getValue().grounding());
        assertTrue(result.getValue().files().isEmpty());
        assertTrue(result.getValue().warnings().isEmpty());
        assertTrue(gateway.requests.isEmpty());
    }

    @Test
    void reportsIndexingWhenTheOnlySelectedSourceIsNotReadyYet() {
        StubGateway gateway = new StubGateway(null);
        RelevantFilesCore core = new RelevantFilesCore();
        core.ticketCore = new StubTicketCore(Result.ok(ticket()));
        StubTicketContextCore context = new StubTicketContextCore(List.of());
        context.indexing = true;
        core.ticketContextCore = context;
        core.ticketContentFormatter = new TicketContentFormatter();
        core.codeIntelligenceGateway = gateway;

        Result<RelevantFilesResponse> result =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertTrue(result.isSuccess());
        assertEquals(RelevantFilesResponse.Grounding.TICKET, result.getValue().grounding());
        assertTrue(result.getValue().indexing());
        assertTrue(gateway.requests.isEmpty());
    }

    @Test
    void stripsSourceIdsFromRetrievalWarnings() {
        List<CodeIntelligenceContracts.SourceReference> chunks =
                List.of(reference(SOURCE_ID, "src/first.java", "excerpt", 1, 2));
        StubGateway gateway = new StubGateway(new CodeIntelligenceContracts.RetrievalResponse(
                UUID.randomUUID(), WORKSPACE_ID, List.of(), chunks,
                List.of("Source 3fb4df6a-6c93-49c1-b7de-acbfbc15eda6 was not ready.")));
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(SOURCE_ID), gateway);

        RelevantFilesResponse response =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY).getValue();

        assertEquals(List.of("Source a selected source was not ready."), response.warnings());
    }

    @Test
    void propagatesTicketAuthorizationFailureBeforeRetrieval() {
        StubGateway gateway = new StubGateway(null);
        RelevantFilesCore core = core(
                Result.forbidden("You are not a member of this workspace."),
                List.of(SOURCE_ID),
                gateway);

        Result<RelevantFilesResponse> result =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertFalse(result.isSuccess());
        assertEquals(403, result.getStatus());
        assertTrue(gateway.requests.isEmpty());
    }

    @Test
    void returnsSafeFailureWhenRetrievalServiceIsUnavailable() {
        StubGateway gateway = new StubGateway(null);
        gateway.failure = new IllegalStateException("internal endpoint details");
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(SOURCE_ID), gateway);

        Result<RelevantFilesResponse> result =
                core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertFalse(result.isSuccess());
        assertEquals(500, result.getStatus());
        assertEquals("Relevant files are temporarily unavailable.", result.getMessage());
    }

    @Test
    void reusesCachedFilesAndAllowsExplicitRefresh() {
        StubGateway gateway = new StubGateway(new CodeIntelligenceContracts.RetrievalResponse(
                UUID.randomUUID(), WORKSPACE_ID, List.of(),
                List.of(reference(SOURCE_ID, "src/first.java", "excerpt", 1, 2)), List.of()));
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(SOURCE_ID), gateway);

        core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);
        core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);
        assertEquals(1, gateway.requests.size());

        core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY, true);
        assertEquals(2, gateway.requests.size());
    }

    @Test
    void switchingToV1RollbackDoesNotReuseTheV2CacheEntry() {
        StubGateway gateway = new StubGateway(new CodeIntelligenceContracts.RetrievalResponse(
                UUID.randomUUID(), WORKSPACE_ID, List.of(),
                List.of(reference(SOURCE_ID, "src/first.java", "excerpt", 1, 2)), List.of()));
        RelevantFilesCore core = core(Result.ok(ticket()), List.of(SOURCE_ID), gateway);

        core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);
        core.retrievalVersion = RelevantFilesConstants.RETRIEVAL_VERSION_V1;
        core.getRelevantFiles(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertEquals(1, gateway.requests.size());
        assertEquals(1, gateway.legacyRequests.size());
    }

    private RelevantFilesCore core(
            Result<TicketWithComments> ticketResult,
            List<UUID> sourceIds,
            StubGateway gateway) {
        RelevantFilesCore core = new RelevantFilesCore();
        core.ticketCore = new StubTicketCore(ticketResult);
        core.ticketContextCore = new StubTicketContextCore(sourceIds);
        core.ticketContentFormatter = new TicketContentFormatter();
        core.codeIntelligenceGateway = gateway;
        core.sourceRepository = new StubSourceRepository();
        core.sourceWebUrlBuilder = new SourceWebUrlBuilder();
        core.insightCache = new InMemoryInsightCache();
        core.insightCacheKeyFactory = new InsightCacheKeyFactory();
        core.retrievalVersion = RelevantFilesConstants.RETRIEVAL_VERSION_V2;
        return core;
    }

    private TicketWithComments ticket() {
        TicketAggregateResponse ticket = new TicketAggregateResponse(
                UUID.randomUUID(),
                TICKET_KEY,
                WORKSPACE_ID,
                USER_ID,
                "backlogr/demo",
                "Relevant files",
                Provider.GITHUB,
                "https://github.com/backlogr/demo/issues/42",
                RichTextContent.markdown("Find the code related to this ticket."),
                List.of(),
                TicketStatus.TODO,
                TicketPriority.HIGH,
                null,
                null,
                List.of("mvp"),
                Instant.parse("2026-07-20T12:00:00Z"),
                Instant.parse("2026-07-20T12:05:00Z"));
        TicketCommentResponse comment = new TicketCommentResponse(
                "9001",
                "reviewer@example.com",
                "reviewer",
                RichTextContent.markdown("The viewer should use selected sources."),
                List.of(),
                Instant.parse("2026-07-20T12:10:00Z"),
                Instant.parse("2026-07-20T12:10:00Z"));
        return new TicketWithComments(ticket, List.of(comment));
    }

    private CodeIntelligenceContracts.SourceReference reference(
            UUID sourceId,
            String path,
            String text,
            Integer startLine,
            Integer endLine) {
        return new CodeIntelligenceContracts.SourceReference(
                sourceId,
                "GITHUB",
                "demo-source",
                "abc123",
                path,
                startLine,
                endLine,
                text,
                0.9);
    }

    private static final class StubTicketCore extends TicketCore {
        private final Result<TicketWithComments> result;

        private StubTicketCore(Result<TicketWithComments> result) {
            this.result = result;
        }

        @Override
        public Result<TicketWithComments> getTicketWithComments(
                UUID userId, UUID workspaceId, String ticketKey) {
            return result;
        }
    }

    private static final class StubTicketContextCore extends TicketContextCore {
        private final List<UUID> sourceIds;
        private boolean indexing;

        private StubTicketContextCore(List<UUID> sourceIds) {
            this.sourceIds = sourceIds;
        }

        @Override
        public List<UUID> selectedReadySourceIds(UUID workspaceId, String ticketKey) {
            return sourceIds;
        }

        @Override
        public boolean hasSelectedSourceStillIndexing(UUID workspaceId, String ticketKey) {
            return indexing;
        }
    }

    private static final class StubSourceRepository extends com.backlogr.sources.repository.SourceRepository {
        @Override
        public java.util.List<com.backlogr.sources.domain.Source> findByWorkspaceId(UUID workspaceId) {
            return java.util.List.of();
        }
    }

    private static final class StubGateway extends CodeIntelligenceGateway {
        private final CodeIntelligenceContracts.RetrievalResponse response;
        private final List<CodeIntelligenceContracts.FileDiscoveryRequest> requests = new ArrayList<>();
        private final List<CodeIntelligenceContracts.RetrievalRequest> legacyRequests = new ArrayList<>();
        private RuntimeException failure;

        private StubGateway(CodeIntelligenceContracts.RetrievalResponse response) {
            this.response = response;
        }

        @Override
        public CodeIntelligenceContracts.RetrievalResponse retrieveFiles(
                CodeIntelligenceContracts.FileDiscoveryRequest request) {
            requests.add(request);
            if (failure != null) throw failure;
            return response;
        }

        @Override
        public CodeIntelligenceContracts.RetrievalResponse retrieve(
                CodeIntelligenceContracts.RetrievalRequest request) {
            legacyRequests.add(request);
            if (failure != null) throw failure;
            return response;
        }
    }

    private static final class InMemoryInsightCache extends InsightCache {
        private final Map<String, Object> values = new HashMap<>();

        @Override
        public <T> Optional<T> get(String operation, String key, Class<T> valueType) {
            return Optional.ofNullable(valueType.cast(values.get(key)));
        }

        @Override
        public <T> void put(String operation, String key, T value, Class<T> valueType) {
            values.put(key, value);
        }
    }
}
