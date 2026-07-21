package com.backlogr.intelligence.core;

import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.Category;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.Evidence;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.EvidenceType;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.Grounding;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.RecommendedChange;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.RecommendedChangeType;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.RefinementFinding;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@ApplicationScoped
public class RefinementFindingsParser {

    private static final int MAX_FINDINGS = 5;
    private final ObjectMapper objectMapper;

    @Inject
    public RefinementFindingsParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public RefinementFindingsResponse parse(
            String raw,
            Grounding grounding,
            TicketWithComments ticket,
            List<SourceEvidence> availableSources,
            List<String> imageUrls) {
        try {
            DraftResponse draft = objectMapper.readValue(extractJsonObject(raw), DraftResponse.class);
            Set<String> commentIds = ticket.comments().stream()
                    .map(comment -> comment.id())
                    .collect(Collectors.toSet());
            List<RefinementFinding> findings = new ArrayList<>();
            for (DraftFinding finding : safe(draft.findings())) {
                RefinementFinding validated = validate(
                        finding, findings.size() + 1, grounding,
                        commentIds, availableSources, safe(imageUrls));
                if (validated != null) findings.add(validated);
                if (findings.size() == MAX_FINDINGS) break;
            }
            String summary = findings.isEmpty()
                    ? "No significant refinement gaps found."
                    : text(draft.summary());
            if (summary == null) {
                summary = "%d refinement decision%s need attention."
                        .formatted(findings.size(), findings.size() == 1 ? "" : "s");
            }
            return new RefinementFindingsResponse(summary, grounding, findings);
        } catch (WebApplicationException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new WebApplicationException("AI returned an unreadable refinement response.", 502);
        }
    }

    private RefinementFinding validate(
            DraftFinding draft,
            int number,
            Grounding grounding,
            Set<String> commentIds,
            List<SourceEvidence> availableSources,
            List<String> imageUrls) {
        Category category = enumValue(Category.class, draft.category());
        String title = text(draft.title());
        String problem = text(draft.problem());
        String decision = text(draft.decisionNeeded());
        String verification = text(draft.verificationRule());
        RecommendedChange change = validate(draft.recommendedChange());
        if (category == null || title == null || problem == null || decision == null
                || verification == null || change == null) return null;

        List<Evidence> evidence = safe(draft.evidence()).stream()
                .map(item -> validate(item, grounding, commentIds, availableSources, imageUrls))
                .filter(item -> item != null)
                .toList();
        if (evidence.isEmpty()) return null;

        return new RefinementFinding(
                "RF-%02d".formatted(number), category, title, problem,
                evidence, decision, change, verification);
    }

    private Evidence validate(
            DraftEvidence draft,
            Grounding grounding,
            Set<String> commentIds,
            List<SourceEvidence> availableSources,
            List<String> imageUrls) {
        EvidenceType type = enumValue(EvidenceType.class, draft.type());
        String label = text(draft.label());
        String excerpt = text(draft.excerpt());
        if (type == null || label == null || excerpt == null) return null;

        return switch (type) {
            case TICKET_DESCRIPTION -> new Evidence(type, label, excerpt, null, null, null, null, null, null);
            case COMMENT -> commentIds.contains(draft.commentId())
                    ? new Evidence(type, label, excerpt, draft.commentId(), null, null, null, null, null)
                    : null;
            case IMAGE -> draft.imageNumber() != null
                    && draft.imageNumber() > 0 && draft.imageNumber() <= imageUrls.size()
                    ? new Evidence(type, label, excerpt, draft.commentId(), draft.imageNumber(),
                            imageUrls.get(draft.imageNumber() - 1), null, null, null)
                    : null;
            case SOURCE_FILE -> grounding == Grounding.TICKET_AND_CODE
                    ? sourceFileEvidence(draft, label, excerpt, availableSources)
                    : null;
            case SOURCE_PROFILE -> grounding == Grounding.TICKET_AND_CODE
                    ? sourceProfileEvidence(draft, label, excerpt, availableSources)
                    : null;
        };
    }

    private Evidence sourceFileEvidence(
            DraftEvidence draft,
            String label,
            String excerpt,
            List<SourceEvidence> availableSources) {
        String path = text(draft.path());
        if (path == null) return null;
        return availableSources.stream()
                .filter(source -> path.equals(source.path()))
                .filter(source -> draft.sourceName() == null || draft.sourceName().equals(source.sourceName()))
                .findFirst()
                .map(source -> new Evidence(
                        EvidenceType.SOURCE_FILE, label, excerpt, null, null, null,
                        source.sourceId(), source.sourceName(), source.path()))
                .orElse(null);
    }

    private Evidence sourceProfileEvidence(
            DraftEvidence draft,
            String label,
            String excerpt,
            List<SourceEvidence> availableSources) {
        String sourceName = text(draft.sourceName());
        if (sourceName == null) return null;
        return availableSources.stream()
                .filter(source -> source.profile() && sourceName.equals(source.sourceName()))
                .findFirst()
                .map(source -> new Evidence(
                        EvidenceType.SOURCE_PROFILE, label, excerpt, null, null, null,
                        source.sourceId(), source.sourceName(), null))
                .orElse(null);
    }

    private RecommendedChange validate(DraftRecommendedChange draft) {
        if (draft == null) return null;
        RecommendedChangeType type = enumValue(RecommendedChangeType.class, draft.type());
        String value = text(draft.text());
        return type == null || value == null ? null : new RecommendedChange(type, value);
    }

    private static String extractJsonObject(String raw) {
        int start = raw == null ? -1 : raw.indexOf('{');
        int end = raw == null ? -1 : raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new WebApplicationException(
                    "Refinement is temporarily unavailable. Please try again.", 503);
        }
        return raw.substring(start, end + 1);
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        try {
            return value == null ? null : Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public record SourceEvidence(UUID sourceId, String sourceName, String path, boolean profile) {
    }

    private record DraftResponse(String summary, List<DraftFinding> findings) {
    }

    private record DraftFinding(
            String category,
            String title,
            String problem,
            List<DraftEvidence> evidence,
            String decisionNeeded,
            DraftRecommendedChange recommendedChange,
            String verificationRule) {
    }

    private record DraftEvidence(
            String type,
            String label,
            String excerpt,
            String commentId,
            Integer imageNumber,
            String sourceName,
            String path) {
    }

    private record DraftRecommendedChange(String type, String text) {
    }
}
