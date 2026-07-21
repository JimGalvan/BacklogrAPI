package com.backlogr.intelligence.domain.dto;

import java.util.List;
import java.util.UUID;

/** Validated, provider-neutral refinement decisions for one ticket. */
public record RefinementFindingsResponse(
        String summary,
        Grounding grounding,
        List<RefinementFinding> findings) {

    public RefinementFindingsResponse {
        findings = findings == null ? List.of() : List.copyOf(findings);
    }

    public enum Grounding { TICKET, TICKET_AND_CODE }

    public enum Category {
        MISSING_ACCEPTANCE_CRITERION,
        AMBIGUOUS_BEHAVIOR,
        CONTRADICTION,
        MISSING_EDGE_CASE,
        DATA_OR_MIGRATION_BEHAVIOR,
        API_OR_COMPATIBILITY_RISK,
        SCOPE_OR_DEPENDENCY_GAP,
        TESTABILITY_GAP
    }

    public enum EvidenceType {
        TICKET_DESCRIPTION,
        COMMENT,
        IMAGE,
        SOURCE_FILE,
        SOURCE_PROFILE
    }

    public enum RecommendedChangeType { CLARIFYING_QUESTION, ACCEPTANCE_CRITERION }

    public record RefinementFinding(
            String id,
            Category category,
            String title,
            String problem,
            List<Evidence> evidence,
            String decisionNeeded,
            RecommendedChange recommendedChange,
            String verificationRule) {

        public RefinementFinding {
            evidence = evidence == null ? List.of() : List.copyOf(evidence);
        }
    }

    public record Evidence(
            EvidenceType type,
            String label,
            String excerpt,
            String commentId,
            Integer imageNumber,
            String imageUrl,
            UUID sourceId,
            String sourceName,
            String path) {
    }

    public record RecommendedChange(RecommendedChangeType type, String text) {
    }
}
