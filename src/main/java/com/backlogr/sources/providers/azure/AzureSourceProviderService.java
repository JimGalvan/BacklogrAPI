package com.backlogr.sources.providers.azure;

import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderResourceType;
import com.backlogr.sources.domain.SourceMetadata;
import com.backlogr.sources.domain.SourceLocator;
import com.backlogr.sources.domain.SourceAccessCredential;
import com.backlogr.sources.providers.SourceProviderService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
public class AzureSourceProviderService implements SourceProviderService {

    private static final String HOST = "dev.azure.com";
    private static final String API_VERSION = "7.1";
    private static final String BRANCH_PREFIX = "refs/heads/";

    // https://dev.azure.com/{organization}/{project}/_git/{repository}
    private static final Pattern REPOSITORY_URL = Pattern.compile(
        "^https://dev\\.azure\\.com/([^/]+)/([^/]+)/_git/([^/?#]+)", Pattern.CASE_INSENSITIVE);

    @Inject
    @RestClient
    AzureDevOpsClient azureDevOpsClient;

    @Override
    public Provider getProvider() {
        return Provider.AZURE_DEVOPS;
    }

    @Override
    public ProviderResourceType getSourceType() {
        return ProviderResourceType.REPOSITORY;
    }

    @Override
    public boolean matchesProviderHost(URI sourceUrl) {
        String host = sourceUrl.getHost();
        return host != null && host.equalsIgnoreCase(HOST);
    }

    @Override
    public SourceLocator getSourceLocator(URI sourceUrl) {
        Matcher matcher = REPOSITORY_URL.matcher(sourceUrl.toString());
        if (!matcher.find()) {
            throw new IllegalArgumentException(
                "Not a valid Azure DevOps repository URL. Expected "
                + "https://dev.azure.com/{organization}/{project}/_git/{repository}");
        }
        String organization = decode(matcher.group(1));   // dev.azure.com/{organization}/...
        String project = decode(matcher.group(2));         // .../{project}/_git/...
        String repositorySlug = decode(matcher.group(3));  // .../_git/{repository}

        return new SourceLocator(organization, project, repositorySlug);
    }

    @Override
    public SourceMetadata fetchMetadata(SourceLocator sourceLocator, Connection connection) {
        // Dormant (provider is COMING_SOON): still credential-based until Azure gets an OAuth
        // connection flow; the stored credential is used as-is for Basic auth.
        AzureRepositoryResponse response = azureDevOpsClient.getRepository(
            sourceLocator.organization(),
            sourceLocator.projectReference(),
            sourceLocator.slug(),
            API_VERSION,
            basicAuth(connection.accessCredential)
        );
        return new SourceMetadata(
            response.id(),
            response.name(),
            stripBranchPrefix(response.defaultBranch()),
            response.remoteUrl(),
            response.webUrl()
        );
    }

    @Override
    public SourceAccessCredential resolveAccessCredential(Connection connection) {
        if (connection.accessCredential == null || connection.accessCredential.isBlank()) {
            throw new IllegalStateException("The Azure DevOps connection has no access credential.");
        }
        return new SourceAccessCredential("BEARER", connection.accessCredential, connection.credentialExpiry);
    }

    private static String basicAuth(String credential) {
        // Azure DevOps Basic auth: base64(":" + credential) — empty username.
        String encoded = Base64.getEncoder()
                .encodeToString((":" + credential).getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    private static String stripBranchPrefix(String branchReference) {
        if (branchReference == null) {
            return null;
        }
        return branchReference.startsWith(BRANCH_PREFIX)
            ? branchReference.substring(BRANCH_PREFIX.length())
            : branchReference;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
