package com.backlogr.tickets.core;

import com.backlogr.connections.domain.Provider;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TicketUrlParser {

    private static final Pattern JIRA = Pattern.compile("^https://[^/]+\\.atlassian\\.net/browse/([A-Z]+-\\d+)/?(?:[?#].*)?$");
    private static final Pattern GITHUB_ISSUE = Pattern.compile(
            "^https://github\\.com/([^/]+)/([^/]+)/issues/(\\d+)/?(?:[?#].*)?$",
            Pattern.CASE_INSENSITIVE);

    private TicketUrlParser() {}

    public static Optional<ParsedTicketUrl> parse(String url) {
        if (url == null || url.isBlank()) return Optional.empty();

        Matcher github = GITHUB_ISSUE.matcher(url.trim());
        if (github.matches()) {
            String owner = github.group(1).toLowerCase();
            String repository = github.group(2).toLowerCase();
            String issueNumber = github.group(3);
            return Optional.of(new ParsedTicketUrl(
                    Provider.GITHUB,
                    owner + ":" + repository + "#" + issueNumber,
                    owner + "/" + repository));
        }

        Matcher jira = JIRA.matcher(url.trim());
        if (jira.matches()) {
            String key = jira.group(1);
            return Optional.of(new ParsedTicketUrl(Provider.JIRA, key, key.split("-")[0]));
        }

        return Optional.empty();
    }

    public static final class ParsedTicketUrl {
        private final Provider provider;
        private final String key;
        private final String projectKey;

        public ParsedTicketUrl(Provider provider, String key, String projectKey) {
            this.provider = provider;
            this.key = key;
            this.projectKey = projectKey;
        }

        public Provider getProvider() { return provider; }
        public String getKey() { return key; }
        public String getProjectKey() { return projectKey; }
    }
}
