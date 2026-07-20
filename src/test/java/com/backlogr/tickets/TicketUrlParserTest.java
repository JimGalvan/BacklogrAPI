package com.backlogr.tickets;

import com.backlogr.connections.domain.Provider;
import com.backlogr.tickets.core.TicketUrlParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketUrlParserTest {

    @Test
    void parsesGitHubIssueUrlIntoRouteSafeExternalId() {
        TicketUrlParser.ParsedTicketUrl parsed = TicketUrlParser
                .parse("https://github.com/Backlogr/Demo/issues/42?notification_referrer_id=1")
                .orElseThrow();

        assertEquals(Provider.GITHUB, parsed.getProvider());
        assertEquals("backlogr:demo#42", parsed.getKey());
        assertEquals("backlogr/demo", parsed.getProjectKey());
    }

    @Test
    void rejectsGitHubPullRequestsAndNonIssueUrls() {
        assertTrue(TicketUrlParser.parse("https://github.com/backlogr/demo/pull/42").isEmpty());
        assertTrue(TicketUrlParser.parse("https://github.com/backlogr/demo").isEmpty());
    }

    @Test
    void keepsJiraCompatibility() {
        TicketUrlParser.ParsedTicketUrl parsed = TicketUrlParser
                .parse("https://backlogr.atlassian.net/browse/BLG-12")
                .orElseThrow();

        assertEquals(Provider.JIRA, parsed.getProvider());
        assertEquals("BLG-12", parsed.getKey());
        assertEquals("BLG", parsed.getProjectKey());
    }
}
