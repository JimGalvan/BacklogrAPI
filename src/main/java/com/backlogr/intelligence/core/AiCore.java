package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import com.backlogr.intelligence.cache.InsightCache;
import com.backlogr.intelligence.cache.InsightCacheConstants;
import com.backlogr.intelligence.cache.InsightCacheKeyFactory;
import com.backlogr.intelligence.domain.AiContentPart;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.domain.SystemPromptConstants;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse.Grounding;
import com.backlogr.intelligence.core.RefinementFindingsParser.SourceEvidence;
import com.backlogr.intelligence.observability.AiTelemetry;
import com.backlogr.intelligence.observability.AiTelemetry.TelemetrySpan;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.AiServiceFactory;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.core.TicketContextCore;
import com.backlogr.tickets.domain.TicketMedia;
import com.backlogr.tickets.domain.TicketMediaOrigin;
import com.backlogr.tickets.domain.TicketMediaType;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.backlogr.workspaces.core.BaseCore;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class AiCore extends BaseCore {

    private static final Logger logger = Logger.getLogger(AiCore.class);
    private static final int MAX_IMAGE_CONTEXT = 5;

    @Inject
    TicketCore ticketCore;

    @Inject
    TicketContentFormatter ticketContentFormatter;

    @Inject
    TicketContextCore ticketContextCore;

    @Inject
    CodeIntelligenceGateway codeIntelligenceGateway;

    @Inject
    AiServiceFactory aiServiceFactory;

    @Inject
    AiTelemetry aiTelemetry;

    @Inject
    RefinementFindingsParser refinementFindingsParser;

    @Inject
    InsightCache insightCache;

    @Inject
    InsightCacheKeyFactory insightCacheKeyFactory;

    @ConfigProperty(name = "ai.provider", defaultValue = "GEMINI")
    AiModelProvider aiModelProvider;

    public Multi<String> getTlDr(UUID userId, UUID workspaceId, String ticketKey) {
        return getTlDr(userId, workspaceId, ticketKey, false);
    }

    public Multi<String> getTlDr(
            UUID userId, UUID workspaceId, String ticketKey, boolean refresh) {
        ContextInputs inputs = prepareContext(userId, workspaceId, ticketKey);
        AiService aiService = getAiService();
        String cacheKey = tldrCacheKey(workspaceId, inputs, aiService);
        if (refresh) {
            insightCache.recordBypass(InsightCacheConstants.TLDR, cacheKey);
        } else {
            var cached = insightCache.get(InsightCacheConstants.TLDR, cacheKey, String.class);
            if (cached.isPresent()) return Multi.createFrom().item(cached.get());
        }

        TicketPromptContext ticketContext = formatTicketContext(
                inputs, workspaceId,
                SourceGroundingConstants.TLDR_MAX_CHUNKS,
                SourceGroundingConstants.TLDR_MAX_CHARACTERS);
        TelemetrySpan telemetrySpan = aiTelemetry.start("tldr", workspaceId, ticketKey);
        try {
            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TLDR)
                    .user(ticketContext.parts())
                    .build();
            StringBuilder completed = new StringBuilder();
            Multi<String> stream = aiService.stream(prompt)
                    .onItem().invoke(completed::append)
                    .onCompletion().invoke(() -> {
                        String value = completed.toString();
                        if (isCompleteTldr(value)) {
                            insightCache.put(
                                    InsightCacheConstants.TLDR, cacheKey, value, String.class);
                        }
                    });
            return telemetrySpan.observe(aiService, stream);
        } catch (RuntimeException exception) {
            telemetrySpan.recordFailure(aiService, exception);
            throw exception;
        }
    }

    private boolean isCompleteTldr(String value) {
        if (value == null) return false;
        String trimmed = value.strip();
        return trimmed.startsWith("<tldr>")
                && trimmed.endsWith("</tldr>")
                && trimmed.length() > "<tldr></tldr>".length();
    }

    private String tldrCacheKey(
            UUID workspaceId,
            ContextInputs inputs,
            AiService aiService) {
        List<String> parts = new ArrayList<>();
        parts.add("contract:v1");
        parts.add(SystemPromptConstants.TLDR);
        parts.add(aiService.getProvider().name());
        parts.add(aiService.getModelName());
        parts.add(Integer.toString(SourceGroundingConstants.TLDR_MAX_CHUNKS));
        parts.add(Integer.toString(SourceGroundingConstants.TLDR_MAX_CHARACTERS));
        addContentFingerprint(parts, inputs);
        return insightCacheKeyFactory.create(
                InsightCacheConstants.TLDR,
                workspaceId,
                inputs.ticket().ticket().id(),
                parts);
    }

    public RefinementFindingsResponse runRefinementAnalysis(
            UUID userId, UUID workspaceId, String ticketKey) {
        return runRefinementAnalysis(userId, workspaceId, ticketKey, false);
    }

    public RefinementFindingsResponse runRefinementAnalysis(
            UUID userId, UUID workspaceId, String ticketKey, boolean refresh) {
        ContextInputs inputs = prepareContext(userId, workspaceId, ticketKey);
        AiService aiService = getAiService();
        String cacheKey = refinementCacheKey(workspaceId, inputs, aiService);
        if (refresh) {
            insightCache.recordBypass(InsightCacheConstants.REFINEMENT_FINDINGS, cacheKey);
        } else {
            var cached = insightCache.get(
                    InsightCacheConstants.REFINEMENT_FINDINGS,
                    cacheKey,
                    RefinementFindingsResponse.class);
            if (cached.isPresent()) return cached.get();
        }

        TicketPromptContext ticketContext = formatTicketContext(
                inputs, workspaceId,
                SourceGroundingConstants.REFINEMENT_MAX_CHUNKS,
                SourceGroundingConstants.REFINEMENT_MAX_CHARACTERS);
        TelemetrySpan telemetrySpan = aiTelemetry.start("refinement_findings", workspaceId, ticketKey);
        try {
            Prompt firstPassPrompt = Prompt.builder()
                    .system(SystemPromptConstants.REFINEMENT_ANALYSIS)
                    .user(ticketContext.parts())
                    .build();
            String firstPassFindings = aiService.ask(firstPassPrompt).await().indefinitely();

            Prompt reviewerPrompt = Prompt.builder()
                    .system(SystemPromptConstants.REFINEMENT_REVIEWER)
                    .user(ticketContext.parts("""
                            %s

                            ---

                            First-pass findings to review (plain-text list):
                            %s
                            """.formatted(ticketContext.text(), firstPassFindings)))
                    .build();
            String reviewedFindings = aiService.ask(reviewerPrompt).await().indefinitely();
            RefinementFindingsResponse response = refinementFindingsParser.parse(
                    reviewedFindings,
                    ticketContext.grounding(),
                    ticketContext.ticket(),
                    ticketContext.sourceEvidence(),
                    ticketContext.imageUrls());
            insightCache.put(
                    InsightCacheConstants.REFINEMENT_FINDINGS,
                    cacheKey,
                    response,
                    RefinementFindingsResponse.class);
            telemetrySpan.recordSuccess(aiService);
            return response;
        } catch (RuntimeException exception) {
            telemetrySpan.recordFailure(aiService, exception);
            throw exception;
        }
    }

    private String refinementCacheKey(
            UUID workspaceId,
            ContextInputs inputs,
            AiService aiService) {
        List<String> fingerprintParts = new ArrayList<>();
        fingerprintParts.add("contract:v1");
        fingerprintParts.add(SystemPromptConstants.REFINEMENT_ANALYSIS);
        fingerprintParts.add(SystemPromptConstants.REFINEMENT_REVIEWER);
        fingerprintParts.add(aiService.getProvider().name());
        fingerprintParts.add(aiService.getModelName());
        fingerprintParts.add(Integer.toString(SourceGroundingConstants.REFINEMENT_MAX_CHUNKS));
        fingerprintParts.add(Integer.toString(SourceGroundingConstants.REFINEMENT_MAX_CHARACTERS));
        addContentFingerprint(fingerprintParts, inputs);
        return insightCacheKeyFactory.create(
                InsightCacheConstants.REFINEMENT_FINDINGS,
                workspaceId,
                inputs.ticket().ticket().id(),
                fingerprintParts);
    }

    private void addContentFingerprint(List<String> fingerprintParts, ContextInputs inputs) {
        fingerprintParts.add("ticket:" + inputs.ticketText());
        for (AiContentPart part : inputs.mediaParts()) {
            if (part instanceof AiContentPart.Text text) {
                fingerprintParts.add("text:" + text.text());
            } else if (part instanceof AiContentPart.Image image) {
                fingerprintParts.add("image:" + image.url() + ":" + image.detail());
            }
        }
        inputs.readySources().stream()
                .sorted(Comparator.comparing(source -> source.sourceId().toString()))
                .forEach(source -> {
                    fingerprintParts.add("source-id:" + source.sourceId());
                    fingerprintParts.add("source-revision:" + source.revision());
                });
    }

    private ContextInputs prepareContext(UUID userId, UUID workspaceId, String ticketKey) {
        TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
        String ticketText = ticketContentFormatter.formatTicket(ticketWithComments);
        List<AiContentPart> mediaParts = formatImageContext(ticketWithComments);
        List<TicketContextCore.ReadySource> readySources =
                ticketContextCore.selectedReadySources(workspaceId, ticketKey);
        return new ContextInputs(ticketWithComments, ticketText, mediaParts, readySources);
    }

    private TicketPromptContext formatTicketContext(
            ContextInputs inputs,
            UUID workspaceId,
            int maxChunks,
            int maxCharacters) {
        TicketWithComments ticketWithComments = inputs.ticket();
        String ticketContext = inputs.ticketText();
        List<AiContentPart> mediaParts = inputs.mediaParts();
        List<UUID> sourceIds = inputs.readySources().stream()
                .map(TicketContextCore.ReadySource::sourceId)
                .toList();
        if (sourceIds.isEmpty()) {
            return new TicketPromptContext(
                    ticketContext, mediaParts, ticketWithComments,
                    Grounding.TICKET, List.of(), mediaParts.size() / 2);
        }

        try {
            CodeIntelligenceContracts.RetrievalResponse retrieval = codeIntelligenceGateway.retrieve(
                    new CodeIntelligenceContracts.RetrievalRequest(
                            UUID.randomUUID(),
                            workspaceId,
                            sourceIds,
                            ticketContext,
                            maxChunks,
                            maxCharacters));
            FormattedSourceContext sourceContext = formatSourceContext(retrieval);
            String groundedContext = sourceContext.text().isBlank()
                    ? ticketContext
                    : ticketContext + "\n\nSelected source context:\n" + sourceContext.text();
            Grounding grounding = sourceContext.text().isBlank()
                    ? Grounding.TICKET
                    : Grounding.TICKET_AND_CODE;
            return new TicketPromptContext(
                    groundedContext, mediaParts, ticketWithComments, grounding,
                    sourceContext.evidence(), mediaParts.size() / 2);
        } catch (RuntimeException exception) {
            logger.warnf(
                    "source_context_retrieval_failed workspace_id=%s ticket_key=%s selected_sources=%d failure=%s",
                    workspaceId, ticketWithComments.ticket().ticketKey(), sourceIds.size(),
                    exception.getClass().getSimpleName());
            logger.debug("Source context retrieval failure", exception);
            return new TicketPromptContext(
                    ticketContext, mediaParts, ticketWithComments,
                    Grounding.TICKET, List.of(), mediaParts.size() / 2);
        }
    }

    private List<AiContentPart> formatImageContext(TicketWithComments ticketWithComments) {
        Map<String, TicketMedia> uniqueImages = new LinkedHashMap<>();
        addImages(uniqueImages, ticketWithComments.ticket().media());
        for (TicketCommentResponse comment : ticketWithComments.comments()) {
            addImages(uniqueImages, comment.media());
        }

        List<AiContentPart> parts = new ArrayList<>();
        int number = 1;
        for (TicketMedia media : uniqueImages.values()) {
            if (number > MAX_IMAGE_CONTEXT) break;
            parts.add(AiContentPart.text(formatImageLabel(number, media)));
            parts.add(AiContentPart.image(media.url(), AiContentPart.ImageDetail.HIGH));
            number++;
        }
        return List.copyOf(parts);
    }

    private void addImages(Map<String, TicketMedia> images, List<TicketMedia> candidates) {
        if (candidates == null) return;
        candidates.stream()
                .filter(media -> media != null && media.type() == TicketMediaType.IMAGE)
                .forEach(media -> images.putIfAbsent(media.url(), media));
    }

    private String formatImageLabel(int number, TicketMedia media) {
        StringBuilder label = new StringBuilder("\n\nImage context ")
                .append(number)
                .append(" [origin=")
                .append(media.origin() == TicketMediaOrigin.DESCRIPTION ? "ticket description" : "comment");
        if (media.commentId() != null && !media.commentId().isBlank()) {
            label.append(", commentId=").append(media.commentId());
        }
        if (media.authorName() != null && !media.authorName().isBlank()) {
            label.append(", author=").append(media.authorName());
        }
        if (media.authorEmail() != null && !media.authorEmail().isBlank()) {
            label.append(", email=").append(media.authorEmail());
        }
        label.append(']');
        if (media.altText() != null && !media.altText().isBlank()) {
            label.append("\nAlt text: ").append(media.altText());
        }
        return label.toString();
    }

    private FormattedSourceContext formatSourceContext(CodeIntelligenceContracts.RetrievalResponse retrieval) {
        if (retrieval == null) return new FormattedSourceContext("", List.of());
        StringBuilder context = new StringBuilder();
        List<SourceEvidence> evidence = new ArrayList<>();
        Map<UUID, String> sourceNames = new LinkedHashMap<>();
        List<CodeIntelligenceContracts.SourceReference> chunks = retrieval.chunks() == null
                ? List.of()
                : retrieval.chunks();
        for (CodeIntelligenceContracts.SourceReference chunk : chunks) {
            if (chunk.sourceId() != null && chunk.sourceName() != null && !chunk.sourceName().isBlank()) {
                sourceNames.putIfAbsent(chunk.sourceId(), chunk.sourceName());
            }
        }
        List<CodeIntelligenceContracts.SourceProfile> profiles = retrieval.profiles() == null
                ? List.of()
                : retrieval.profiles();
        int profileNumber = 1;
        for (CodeIntelligenceContracts.SourceProfile profile : profiles) {
            String sourceName = sourceNames.getOrDefault(
                    profile.sourceId(), "Selected source " + profileNumber++);
            context.append("""
                    Repository profile:
                    Source: %s
                    Type: %s
                    Purpose: %s
                    Capabilities: %s
                    Stack: %s
                    Integrations: %s
                    Data: %s
                    Architecture: %s

                    """.formatted(
                    sourceName,
                    profile.type(),
                    profile.purpose(),
                    String.join(", ", profile.capabilities()),
                    profile.stack(),
                    String.join(", ", profile.integrations()),
                    profile.data(),
                    profile.architecture()));
            evidence.add(new SourceEvidence(profile.sourceId(), sourceName, null, true));
        }
        for (CodeIntelligenceContracts.SourceReference chunk : chunks) {
            String lines = chunk.startLine() == null
                    ? ""
                    : " (lines %s%s)".formatted(
                            chunk.startLine(),
                            chunk.endLine() == null || chunk.endLine().equals(chunk.startLine())
                                    ? ""
                                    : "-" + chunk.endLine());
            context.append("""
                    Relevant excerpt:
                    Source: %s
                    Path: %s%s
                    Revision: %s
                    %s

                    """.formatted(
                    chunk.sourceName(),
                    chunk.path(),
                    lines,
                    chunk.revision(),
                    chunk.text()));
            evidence.add(new SourceEvidence(
                    chunk.sourceId(), chunk.sourceName(), chunk.path(), false));
        }
        return new FormattedSourceContext(context.toString().strip(), List.copyOf(evidence));
    }

    private TicketWithComments getTicketWithComments(UUID userId, UUID workspaceId, String ticketKey) {
        Result<TicketWithComments> result = ticketCore.getTicketWithComments(userId, workspaceId, ticketKey);
        if (!result.isSuccess()) {
            throw new WebApplicationException(result.getMessage(), result.getStatus());
        }
        return result.getValue();
    }

    private AiService getAiService() {
        return aiServiceFactory.resolve(aiModelProvider)
                .orElseThrow(() -> new WebApplicationException("AI service not available.", 503));
    }

    private record TicketPromptContext(
            String text,
            List<AiContentPart> mediaParts,
            TicketWithComments ticket,
            Grounding grounding,
            List<SourceEvidence> sourceEvidence,
            int imageCount) {
        private List<AiContentPart> parts() {
            return parts(text);
        }

        private List<AiContentPart> parts(String textContent) {
            List<AiContentPart> parts = new ArrayList<>(mediaParts.size() + 1);
            parts.add(AiContentPart.text(textContent));
            parts.addAll(mediaParts);
            return List.copyOf(parts);
        }

        private List<String> imageUrls() {
            return mediaParts.stream()
                    .filter(part -> part instanceof AiContentPart.Image)
                    .map(part -> ((AiContentPart.Image) part).url())
                    .toList();
        }
    }

    private record ContextInputs(
            TicketWithComments ticket,
            String ticketText,
            List<AiContentPart> mediaParts,
            List<TicketContextCore.ReadySource> readySources) {
    }

    private record FormattedSourceContext(String text, List<SourceEvidence> evidence) {
    }
}
