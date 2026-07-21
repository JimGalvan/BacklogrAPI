package com.backlogr.intelligence.core;

import com.backlogr.connections.domain.Provider;
import com.backlogr.intelligence.core.RefinementFindingsParser.SourceEvidence;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.EvidenceType;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.Grounding;
import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefinementFindingsParserTest {

    private final RefinementFindingsParser parser =
            new RefinementFindingsParser(new ObjectMapper());

    @Test
    void validatesEvidenceAndEnrichesProviderNeutralSourceReferences() {
        UUID sourceId = UUID.randomUUID();
        RefinementFindingsResponse response = parser.parse("""
                {
                  "summary": "Two decisions need attention.",
                  "findings": [{
                    "category": "API_OR_COMPATIBILITY_RISK",
                    "title": "Response compatibility is unclear",
                    "problem": "The response change is not defined.",
                    "evidence": [
                      {"type":"COMMENT","label":"Reviewer comment","excerpt":"Keep compatibility.","commentId":"9001"},
                      {"type":"IMAGE","label":"Screenshot","excerpt":"The old response is visible.","imageNumber":1},
                      {"type":"SOURCE_FILE","label":"Controller","excerpt":"Existing endpoint.","sourceName":"backlogr-api","path":"src/TicketController.java"}
                    ],
                    "decisionNeeded": "Define the compatible response.",
                    "recommendedChange": {"type":"CLARIFYING_QUESTION","text":"Must the old response remain valid?"},
                    "verificationRule": "The expected response is explicit."
                  }]
                }
                """,
                Grounding.TICKET_AND_CODE,
                ticket(),
                List.of(new SourceEvidence(
                        sourceId, "backlogr-api", "src/TicketController.java", false)),
                List.of("https://example.com/screenshot.png"));

        assertEquals(Grounding.TICKET_AND_CODE, response.grounding());
        assertEquals("RF-01", response.findings().getFirst().id());
        assertEquals(List.of(EvidenceType.COMMENT, EvidenceType.IMAGE, EvidenceType.SOURCE_FILE),
                response.findings().getFirst().evidence().stream().map(evidence -> evidence.type()).toList());
        assertEquals(sourceId, response.findings().getFirst().evidence().get(2).sourceId());
        assertEquals("https://example.com/screenshot.png",
                response.findings().getFirst().evidence().get(1).imageUrl());
    }

    @Test
    void removesFindingsWhoseOnlyEvidenceCannotBeVerified() {
        RefinementFindingsResponse response = parser.parse("""
                {
                  "summary": "Unsupported candidate.",
                  "findings": [{
                    "category": "AMBIGUOUS_BEHAVIOR",
                    "title": "Invented source concern",
                    "problem": "This is unsupported.",
                    "evidence": [{"type":"SOURCE_FILE","label":"Unknown","excerpt":"Invented.","sourceName":"other","path":"missing.java"}],
                    "decisionNeeded": "Choose something.",
                    "recommendedChange": {"type":"CLARIFYING_QUESTION","text":"What should happen?"},
                    "verificationRule": "A decision exists."
                  }]
                }
                """,
                Grounding.TICKET,
                ticket(),
                List.of(),
                List.of());

        assertEquals(List.of(), response.findings());
        assertEquals("No significant refinement gaps found.", response.summary());
    }

    @Test
    void reportsTemporaryUnavailabilityWhenOutputHasNoJson() {
        WebApplicationException exception = assertThrows(
                WebApplicationException.class,
                () -> parser.parse("not json", Grounding.TICKET, ticket(), List.of(), List.of()));

        assertEquals(503, exception.getResponse().getStatus());
    }

    @Test
    void reportsTemporaryUnavailabilityWhenAProviderPassFallsBack() {
        WebApplicationException exception = assertThrows(
                WebApplicationException.class,
                () -> parser.parse(
                        "AI service is currently unavailable. Please try again later.",
                        Grounding.TICKET, ticket(), List.of(), List.of()));

        assertEquals(503, exception.getResponse().getStatus());
    }

    @Test
    void parsesJsonWrappedInMarkdownFencesAndProse() {
        RefinementFindingsResponse response = parser.parse("""
                Here are the findings you requested:

                ```json
                {
                  "summary": "One decision needs attention.",
                  "findings": [{
                    "category": "TESTABILITY_GAP",
                    "title": "Expected result is unclear",
                    "problem": "The behavior is not defined.",
                    "evidence": [{"type":"TICKET_DESCRIPTION","label":"Description","excerpt":"Define the behavior."}],
                    "decisionNeeded": "Define the expected result.",
                    "recommendedChange": {"type":"CLARIFYING_QUESTION","text":"What is the expected result?"},
                    "verificationRule": "The result is testable."
                  }]
                }
                ```

                Let me know if you need anything else.
                """,
                Grounding.TICKET, ticket(), List.of(), List.of());

        assertEquals(1, response.findings().size());
        assertEquals("RF-01", response.findings().getFirst().id());
        assertEquals("One decision needs attention.", response.summary());
    }

    @Test
    void capsValidatedFindingsAndAssignsStableIds() {
        String findings = java.util.stream.IntStream.rangeClosed(1, 7)
                .mapToObj(number -> """
                        {
                          "category":"TESTABILITY_GAP",
                          "title":"Gap %d",
                          "problem":"Expected result %d is unclear.",
                          "evidence":[{"type":"TICKET_DESCRIPTION","label":"Description","excerpt":"Define the behavior."}],
                          "decisionNeeded":"Define result %d.",
                          "recommendedChange":{"type":"CLARIFYING_QUESTION","text":"What is result %d?"},
                          "verificationRule":"Result %d is testable."
                        }
                        """.formatted(number, number, number, number, number))
                .collect(java.util.stream.Collectors.joining(","));

        RefinementFindingsResponse response = parser.parse(
                "{\"summary\":\"Several gaps.\",\"findings\":[" + findings + "]}",
                Grounding.TICKET, ticket(), List.of(), List.of());

        assertEquals(5, response.findings().size());
        assertEquals("RF-01", response.findings().getFirst().id());
        assertEquals("RF-05", response.findings().getLast().id());
    }

    private TicketWithComments ticket() {
        Instant now = Instant.parse("2026-07-20T12:00:00Z");
        TicketAggregateResponse ticket = new TicketAggregateResponse(
                UUID.randomUUID(), "backlogr:demo#42", UUID.randomUUID(), UUID.randomUUID(),
                "backlogr/demo", "Refine ticket", Provider.GITHUB,
                "https://github.com/backlogr/demo/issues/42",
                RichTextContent.markdown("Define the behavior."), List.of(),
                TicketStatus.TODO, TicketPriority.HIGH, null, null, List.of(), now, now);
        TicketCommentResponse comment = new TicketCommentResponse(
                "9001", "reviewer@example.com", "reviewer",
                RichTextContent.markdown("Keep compatibility."), List.of(), now, now);
        return new TicketWithComments(ticket, List.of(comment));
    }
}
