package com.backlogr.intelligence.code;

import com.fasterxml.jackson.databind.ObjectMapper;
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
        gateway.fileDiscoveryClient = client;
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

    @Test
    void sendsServiceCredentialAndFileDiscoveryContractToV2Client() {
        RecordingClient client = new RecordingClient();
        CodeIntelligenceGateway gateway = new CodeIntelligenceGateway();
        gateway.client = client;
        gateway.fileDiscoveryClient = client;
        gateway.serviceSecret = "contract-test-secret";

        var request = new CodeIntelligenceContracts.FileDiscoveryRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                List.of(UUID.randomUUID()),
                "Ticket title and description",
                20,
                40_000,
                new CodeIntelligenceContracts.FileDiscoveryTicketContext(
                        "Ticket title",
                        "Ticket description",
                        List.of("mvp"),
                        List.of("Check SourceCore.java")));

        gateway.retrieveFiles(request);

        assertEquals("Bearer contract-test-secret", client.authorization);
        assertSame(request, client.fileDiscoveryRequest);
    }

    @Test
    void parsesTheStructuredPythonFailureContract() throws Exception {
        UUID jobId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();
        UUID sourceId = UUID.randomUUID();
        String json = """
                {
                  "jobId": "%s",
                  "requestId": "%s",
                  "workspaceId": "%s",
                  "sourceId": "%s",
                  "status": "FAILED",
                  "revision": null,
                  "failure": {
                    "code": "CACHE_UNAVAILABLE",
                    "stage": "LOADING_CHUNKS",
                    "message": "Redis is unavailable. Check the Redis connection and retry.",
                    "canRetry": true
                  }
                }
                """.formatted(jobId, jobId, workspaceId, sourceId);

        var response = new ObjectMapper().readValue(
                json, CodeIntelligenceContracts.IndexResponse.class);

        assertEquals(CodeIntelligenceContracts.IndexStatus.FAILED, response.status());
        assertEquals(CodeIntelligenceFailureConstants.Code.CACHE_UNAVAILABLE, response.failure().code());
        assertEquals(CodeIntelligenceFailureConstants.Stage.LOADING_CHUNKS, response.failure().stage());
        assertEquals("Redis is unavailable. Check the Redis connection and retry.", response.failure().message());
        assertEquals(true, response.failure().canRetry());
    }

    private static final class RecordingClient implements CodeIntelligenceClient, FileDiscoveryClient {
        String authorization;
        CodeIntelligenceContracts.IndexRequest indexRequest;
        CodeIntelligenceContracts.FileDiscoveryRequest fileDiscoveryRequest;
        UUID statusJobId;

        @Override
        public CodeIntelligenceContracts.IndexResponse index(
                String authorization, CodeIntelligenceContracts.IndexRequest request) {
            this.authorization = authorization;
            this.indexRequest = request;
            return new CodeIntelligenceContracts.IndexResponse(
                    request.requestId(), request.requestId(), request.workspaceId(),
                    request.sourceId(), CodeIntelligenceContracts.IndexStatus.INDEXING, request.revision(), null);
        }

        @Override
        public CodeIntelligenceContracts.IndexResponse getIndexStatus(
                String authorization, UUID jobId) {
            this.authorization = authorization;
            this.statusJobId = jobId;
            return new CodeIntelligenceContracts.IndexResponse(
                    jobId, jobId, UUID.randomUUID(), UUID.randomUUID(),
                    CodeIntelligenceContracts.IndexStatus.READY, "abc123", null);
        }

        @Override
        public CodeIntelligenceContracts.RetrievalResponse retrieve(
                String authorization, CodeIntelligenceContracts.RetrievalRequest request) {
            return new CodeIntelligenceContracts.RetrievalResponse(
                    request.requestId(), request.workspaceId(), List.of(), List.of(), List.of());
        }

        @Override
        public CodeIntelligenceContracts.RetrievalResponse retrieve(
                String authorization, CodeIntelligenceContracts.FileDiscoveryRequest request) {
            this.authorization = authorization;
            this.fileDiscoveryRequest = request;
            return new CodeIntelligenceContracts.RetrievalResponse(
                    request.requestId(), request.workspaceId(), List.of(), List.of(), List.of());
        }
    }
}
