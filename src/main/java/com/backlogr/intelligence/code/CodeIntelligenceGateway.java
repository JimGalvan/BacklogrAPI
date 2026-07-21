package com.backlogr.intelligence.code;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;

@ApplicationScoped
public class CodeIntelligenceGateway {

    @Inject
    @RestClient
    CodeIntelligenceClient client;

    @Inject
    @RestClient
    FileDiscoveryClient fileDiscoveryClient;

    @ConfigProperty(name = "code-intelligence.service-secret")
    String serviceSecret;

    public CodeIntelligenceContracts.IndexResponse index(CodeIntelligenceContracts.IndexRequest request) {
        return client.index(authorization(), request);
    }

    public CodeIntelligenceContracts.IndexResponse getIndexStatus(java.util.UUID jobId) {
        return client.getIndexStatus(authorization(), jobId);
    }

    public CodeIntelligenceContracts.RetrievalResponse retrieve(CodeIntelligenceContracts.RetrievalRequest request) {
        return client.retrieve(authorization(), request);
    }

    public CodeIntelligenceContracts.RetrievalResponse retrieveFiles(
            CodeIntelligenceContracts.FileDiscoveryRequest request) {
        return fileDiscoveryClient.retrieve(authorization(), request);
    }

    private String authorization() {
        return "Bearer " + serviceSecret;
    }
}
