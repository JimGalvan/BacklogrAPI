package com.backlogr.connections.providers.github;

import com.backlogr.tickets.domain.TicketMedia;
import com.backlogr.tickets.domain.TicketMediaOrigin;
import com.backlogr.tickets.domain.TicketMediaType;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts image references from the Markdown returned by GitHub's issue APIs. */
final class GitHubTicketMediaExtractor {

    private static final Pattern IMAGE = Pattern.compile(
            "!\\[(?<markdownAlt>[^\\]]*)]\\(\\s*(?<markdownUrl><[^>]+>|https?://[^\\s)]+)"
                    + "(?:\\s+(?:\"[^\"]*\"|'[^']*'|\\([^)]*\\)))?\\s*\\)"
                    + "|<img\\b(?<htmlAttributes>[^>]*)>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern HTML_ATTRIBUTE = Pattern.compile(
            "([a-zA-Z_:][\\w:.-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))",
            Pattern.CASE_INSENSITIVE);

    private GitHubTicketMediaExtractor() {
    }

    static List<TicketMedia> extract(
            String markdown,
            TicketMediaOrigin origin,
            String commentId,
            String authorName,
            String authorEmail) {
        if (markdown == null || markdown.isBlank()) return List.of();

        List<TicketMedia> media = new ArrayList<>();
        Set<String> seenUrls = new HashSet<>();
        Matcher matcher = IMAGE.matcher(markdown);
        while (matcher.find()) {
            ImageReference reference = matcher.group("markdownUrl") != null
                    ? markdownReference(matcher)
                    : htmlReference(matcher.group("htmlAttributes"));
            if (reference == null || !seenUrls.add(reference.url())) continue;

            media.add(new TicketMedia(
                    mediaId(origin, commentId, media.size() + 1),
                    TicketMediaType.IMAGE,
                    reference.url(),
                    inferMimeType(reference.url()),
                    blankToNull(reference.altText()),
                    origin,
                    commentId,
                    authorName,
                    authorEmail));
        }
        return List.copyOf(media);
    }

    private static ImageReference markdownReference(Matcher matcher) {
        String url = matcher.group("markdownUrl");
        if (url.startsWith("<") && url.endsWith(">")) {
            url = url.substring(1, url.length() - 1);
        }
        url = decodeHtml(url.strip());
        return isSupportedUrl(url)
                ? new ImageReference(url, decodeHtml(matcher.group("markdownAlt")))
                : null;
    }

    private static ImageReference htmlReference(String attributes) {
        String url = null;
        String altText = null;
        Matcher attributeMatcher = HTML_ATTRIBUTE.matcher(attributes);
        while (attributeMatcher.find()) {
            String name = attributeMatcher.group(1).toLowerCase(Locale.ROOT);
            String value = attributeValue(attributeMatcher);
            if ("src".equals(name)) url = decodeHtml(value);
            if ("alt".equals(name)) altText = decodeHtml(value);
        }
        return isSupportedUrl(url) ? new ImageReference(url, altText) : null;
    }

    private static String attributeValue(Matcher matcher) {
        for (int group = 2; group <= 4; group++) {
            if (matcher.group(group) != null) return matcher.group(group);
        }
        return "";
    }

    private static boolean isSupportedUrl(String value) {
        if (value == null || value.isBlank()) return false;
        try {
            URI uri = URI.create(value);
            return uri.getHost() != null
                    && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static String mediaId(TicketMediaOrigin origin, String commentId, int sequence) {
        String location = origin == TicketMediaOrigin.DESCRIPTION
                ? "description"
                : "comment-" + (commentId == null ? "unknown" : commentId);
        return location + "-image-" + sequence;
    }

    private static String inferMimeType(String url) {
        String path;
        try {
            path = URI.create(url).getPath().toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return "image/jpeg";
        if (path.endsWith(".gif")) return "image/gif";
        if (path.endsWith(".webp")) return "image/webp";
        return null;
    }

    private static String decodeHtml(String value) {
        if (value == null) return null;
        return value.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record ImageReference(String url, String altText) {
    }
}
