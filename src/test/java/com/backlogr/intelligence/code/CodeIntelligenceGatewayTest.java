package com.backlogr.intelligence.code;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class CodeIntelligenceGatewayTest {

    @Test
    void sendsServiceCredentialAndProviderNeutralIndexContract() {
        RecordingClient client = new RecordingClient();
        CodeIntelligenceGateway gateway = new CodeIntelligenceGateway();
        gateway.client = client;
        gateway.serviceSecret = "contract-test-secret";

        UUID requestId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();
        UUID sourceId = UUID.randomUUID();
        var request = new CodeIntelligenceContracts.IndexRequest(
                requestId,
                workspaceId,
                sourceId,
                "GITHUB",
                "REPOSITORY",
                new CodeIntelligenceContracts.SourceLocator(
                        "12345", "backlogr-demo", null, "demo-repository", "main"),
                "abc123",
                new CodeIntelligenceContracts.Credential("BEARER", "temporary-token", null));

        var response = gateway.index(request);

        assertEquals("Bearer contract-test-secret", client.authorization);
        assertSame(request, client.indexRequest);
        assertEquals(requestId, response.jobId());
        assertEquals(sourceId, response.sourceId());

        gateway.getIndexStatus(requestId);
        assertEquals(requestId, client.statusJobId);
    }

    private static final class RecordingClient implements CodeIntelligenceClient {
        String authorization;
        CodeIntelligenceContracts.IndexRequest indexRequest;
        UUID statusJobId;

        @Override
        public CodeIntelligenceContracts.IndexResponse index(
                String authorization, CodeIntelligenceContracts.IndexRequest request) {
            this.authorization = authorization;
            this.indexRequest = request;
            return new CodeIntelligenceContracts.IndexResponse(
                    request.requestId(), request.requestId(), request.workspaceId(),
                    request.sourceId(), CodeIntelligenceContracts.IndexStatus.INDEXING, request.revision());
        }

        @Override
        public CodeIntelligenceContracts.IndexResponse getIndexStatus(
                String authorization, UUID jobId) {
            this.authorization = authorization;
            this.statusJobId = jobId;
            return new CodeIntelligenceContracts.IndexResponse(
                    jobId, jobId, UUID.randomUUID(), UUID.randomUUID(),
                    CodeIntelligenceContracts.IndexStatus.READY, "abc123");
        }

        @Override
        public CodeIntelligenceContracts.RetrievalResponse retrieve(
                String authorization, CodeIntelligenceContracts.RetrievalRequest request) {
            return new CodeIntelligenceContracts.RetrievalResponse(
                    request.requestId(), request.workspaceId(), List.of(), List.of(), List.of());
        }
    }
}
