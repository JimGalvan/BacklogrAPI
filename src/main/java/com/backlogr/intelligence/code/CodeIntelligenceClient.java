package com.backlogr.intelligence.code;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@Path("/internal/v1")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@RegisterRestClient(configKey = "code-intelligence")
public interface CodeIntelligenceClient {

    @POST
    @Path("/index")
    CodeIntelligenceContracts.IndexResponse index(
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            CodeIntelligenceContracts.IndexRequest request);

    @GET
    @Path("/index/{jobId}")
    CodeIntelligenceContracts.IndexResponse getIndexStatus(
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("jobId") java.util.UUID jobId);

    @POST
    @Path("/retrieve")
    CodeIntelligenceContracts.RetrievalResponse retrieve(
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            CodeIntelligenceContracts.RetrievalRequest request);
}
