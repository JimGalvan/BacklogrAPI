package com.backlogr.intelligence.observability;

import com.backlogr.intelligence.providers.AiService;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;
import org.jboss.logging.Logger;

import java.util.UUID;

/**
 * Structured logging for AI operations. Extracted from AiCore so the core
 * only orchestrates prompts while this class owns start/outcome telemetry.
 */
@ApplicationScoped
public class AiTelemetry {

    private static final Logger logger = Logger.getLogger(AiTelemetry.class);

    public TelemetrySpan start(String operation, UUID workspaceId, String ticketKey) {
        logger.infof(
                "ai_operation_started operation=%s workspace_id=%s ticket_key=%s",
                operation, workspaceId, ticketKey);
        return new TelemetrySpan(operation, workspaceId, ticketKey, System.nanoTime());
    }

    /** Captures one operation's identity and start time; logs its outcome. */
    public static final class TelemetrySpan {

        private final String operation;
        private final UUID workspaceId;
        private final String ticketKey;
        private final long startedAtNanos;

        private TelemetrySpan(String operation, UUID workspaceId, String ticketKey, long startedAtNanos) {
            this.operation = operation;
            this.workspaceId = workspaceId;
            this.ticketKey = ticketKey;
            this.startedAtNanos = startedAtNanos;
        }

        /** Attaches completion/failure/cancellation logging to the stream. */
        public Multi<String> observe(AiService aiService, Multi<String> stream) {
            return stream
                    .onCompletion().invoke(() -> logOutcome(aiService, "success", null))
                    .onFailure().invoke(exception -> logOutcome(aiService, "failure", failureCategory(exception)))
                    .onCancellation().invoke(() -> logOutcome(aiService, "cancelled", null));
        }

        public void recordFailure(AiService aiService, RuntimeException exception) {
            logOutcome(aiService, "failure", failureCategory(exception));
        }

        public void recordSuccess(AiService aiService) {
            logOutcome(aiService, "success", null);
        }

        private void logOutcome(AiService aiService, String outcome, String failureCategory) {
            String provider = aiService == null ? "unavailable" : aiService.getProvider().name();
            String model = aiService == null ? "unavailable" : aiService.getModelName();
            long durationMillis = Math.max(0, (System.nanoTime() - startedAtNanos) / 1_000_000);
            logger.infof(
                    "ai_operation_finished operation=%s workspace_id=%s ticket_key=%s "
                            + "model_provider=%s model_name=%s duration_ms=%d outcome=%s failure_category=%s",
                    operation, workspaceId, ticketKey, provider, model,
                    durationMillis, outcome, failureCategory == null ? "none" : failureCategory);
        }

        private static String failureCategory(Throwable exception) {
            if (exception instanceof WebApplicationException webException) {
                return "http_" + webException.getResponse().getStatus();
            }
            return exception.getClass().getSimpleName();
        }
    }
}
