package com.backlogr.intelligence.core;

import com.backlogr.connections.domain.Provider;
import com.backlogr.sources.domain.Source;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class SourceWebUrlBuilder {

    public String build(Source source, String revision, String path, Integer startLine, Integer endLine) {
        if (source == null || source.webUrl == null || source.webUrl.isBlank()
                || path == null || path.isBlank()) {
            return null;
        }
        String reference = revision == null || revision.isBlank()
                ? (source.defaultBranch == null || source.defaultBranch.isBlank() ? null : source.defaultBranch)
                : revision;
        if (reference == null) return null;

        String base = trimTrailingSlash(source.webUrl);
        String normalizedPath = trimLeadingSlash(path);
        Provider provider = source.provider == null ? Provider.UNKNOWN : source.provider;
        return switch (provider) {
            case AZURE_DEVOPS -> azureDevOpsUrl(base, reference, normalizedPath, startLine);
            default -> gitHubUrl(base, reference, normalizedPath, startLine, endLine);
        };
    }

    private String gitHubUrl(String base, String reference, String path, Integer startLine, Integer endLine) {
        StringBuilder url = new StringBuilder(base)
                .append("/blob/")
                .append(reference)
                .append('/')
                .append(encodePath(path));
        if (startLine != null && startLine > 0) {
            url.append("#L").append(startLine);
            if (endLine != null && endLine > startLine) {
                url.append("-L").append(endLine);
            }
        }
        return url.toString();
    }

    private String azureDevOpsUrl(String base, String reference, String path, Integer startLine) {
        StringBuilder url = new StringBuilder(base)
                .append("?path=/")
                .append(encodePath(path))
                .append("&version=GC")
                .append(reference);
        if (startLine != null && startLine > 0) {
            url.append("&line=").append(startLine).append("&lineEnd=").append(startLine + 1);
        }
        return url.toString();
    }

    private static String encodePath(String path) {
        StringBuilder encoded = new StringBuilder();
        for (String segment : path.split("/")) {
            if (encoded.length() > 0) encoded.append('/');
            encoded.append(java.net.URLEncoder.encode(segment, java.nio.charset.StandardCharsets.UTF_8)
                    .replace("+", "%20"));
        }
        return encoded.toString();
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static String trimLeadingSlash(String value) {
        return value.startsWith("/") ? value.substring(1) : value;
    }
}
