package com.backlogr.sources.providers.azure;

/**
 * Subset of the Azure DevOps "Get Repository" REST response we care about.
 * Unknown fields are ignored by the default Quarkus Jackson configuration.
 */
public record AzureRepositoryResponse(
    String id,
    String name,
    String defaultBranch,
    String remoteUrl,
    String webUrl,
    AzureProject project
) {
    public record AzureProject(String id, String name) {}
}
