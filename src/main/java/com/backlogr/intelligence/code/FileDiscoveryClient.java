package com.backlogr.intelligence.code;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/** V2 internal client kept separate so V1 analysis-context retrieval remains stable. */
@Path("/internal/v2/files")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@RegisterRestClient(configKey = "code-intelligence")
public interface FileDiscoveryClient {

    @POST
    @Path("/retrieve")
    CodeIntelligenceContracts.RetrievalResponse retrieve(
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            CodeIntelligenceContracts.FileDiscoveryRequest request);
}
