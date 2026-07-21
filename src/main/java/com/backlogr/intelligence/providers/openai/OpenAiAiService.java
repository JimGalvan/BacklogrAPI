package com.backlogr.intelligence.providers.openai;

import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.AiContentPart;
import com.backlogr.intelligence.domain.AiMessage;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.openai.dto.OpenAiChatRequest;
import com.backlogr.intelligence.providers.openai.dto.OpenAiChatResponse;
import com.backlogr.intelligence.providers.openai.dto.OpenAiMessage;
import com.backlogr.intelligence.providers.openai.dto.OpenAiRequestMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@ApplicationScoped
public class OpenAiAiService implements AiService {

    private static final Logger logger = Logger.getLogger(OpenAiAiService.class);
    private static final String STREAM_DONE_SENTINEL = "[DONE]";

    // Optional so the application still starts when a different provider is active.
    @ConfigProperty(name = "openai.api.key")
    Optional<String> apiKey;

    @ConfigProperty(name = "openai.model", defaultValue = "gpt-5.6-terra")
    String defaultModel;

    @ConfigProperty(name = "openai.reasoning-effort", defaultValue = "low")
    String reasoningEffort;

    @Inject
    @RestClient
    OpenAiHttpClient openAiHttpClient;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public boolean supports(AiModelProvider provider) {
        return provider == AiModelProvider.OPENAI;
    }

    @Override
    public AiModelProvider getProvider() {
        return AiModelProvider.OPENAI;
    }

    @Override
    public String getModelName() {
        return defaultModel;
    }

    @Override
    @Retry(maxRetries = 2, delay = 1000)
    @Timeout(value = 90, unit = ChronoUnit.SECONDS)
    @CircuitBreaker(requestVolumeThreshold = 5, failureRatio = 0.6)
    @Fallback(fallbackMethod = "fallbackAsk")
    public Uni<String> ask(Prompt prompt) {
        return openAiHttpClient
                .chat(authorizationHeader(), buildRequest(prompt, false))
                .map(response -> {
                    OpenAiMessage message = firstChoice(response, OpenAiChatResponse.Choice::message);
                    return message == null || message.content() == null ? "" : message.content();
                });
    }

    @Override
    public Multi<String> stream(Prompt prompt) {
        return openAiHttpClient
                .streamChat(authorizationHeader(), buildRequest(prompt, true))
                .map(this::parseToken)
                .filter(token -> !token.isEmpty());
    }

    public Uni<String> fallbackAsk(Prompt prompt) {
        return Uni.createFrom().item("AI service is currently unavailable. Please try again later.");
    }

    /**
     * Returns the text of one streamed chunk, or an empty string for chunks that carry
     * no text — the "[DONE]" sentinel, the opening role-only delta, and anything
     * unparseable. Never returns null: Mutiny's map() rejects null items.
     */
    String parseToken(String eventData) {
        if (eventData == null || eventData.isBlank()) return "";
        String payload = eventData.strip();
        if (STREAM_DONE_SENTINEL.equals(payload)) return "";
        try {
            OpenAiChatResponse chunk = objectMapper.readValue(payload, OpenAiChatResponse.class);
            OpenAiMessage delta = firstChoice(chunk, OpenAiChatResponse.Choice::delta);
            return delta == null || delta.content() == null ? "" : delta.content();
        } catch (Exception exception) {
            logger.warnf("Skipping unparseable OpenAI stream payload: %s", payload);
            return "";
        }
    }

    private static OpenAiMessage firstChoice(
            OpenAiChatResponse response,
            java.util.function.Function<OpenAiChatResponse.Choice, OpenAiMessage> extractor) {
        if (response == null || response.choices() == null || response.choices().isEmpty()) return null;
        return extractor.apply(response.choices().get(0));
    }

    OpenAiChatRequest buildRequest(Prompt prompt, boolean stream) {
        List<OpenAiRequestMessage> openAiMessages = prompt.messages().stream()
                .map(this::toRequestMessage)
                .toList();

        return new OpenAiChatRequest(defaultModel, openAiMessages, stream, reasoningEffort);
    }

    private OpenAiRequestMessage toRequestMessage(AiMessage message) {
        boolean containsImage = message.parts().stream().anyMatch(AiContentPart.Image.class::isInstance);
        if (!containsImage) {
            return new OpenAiRequestMessage(message.role(), message.content());
        }

        List<OpenAiRequestMessage.ContentPart> content = message.parts().stream()
                .map(this::toContentPart)
                .toList();
        return new OpenAiRequestMessage(message.role(), content);
    }

    private OpenAiRequestMessage.ContentPart toContentPart(AiContentPart part) {
        return switch (part) {
            case AiContentPart.Text text -> OpenAiRequestMessage.ContentPart.text(text.text());
            case AiContentPart.Image image -> OpenAiRequestMessage.ContentPart.image(
                    image.url(), image.detail().name().toLowerCase(Locale.ROOT));
        };
    }

    private String authorizationHeader() {
        return "Bearer " + apiKey.orElse("");
    }
}
