package com.backlogr.intelligence.providers.gemini;

import com.backlogr.intelligence.domain.AiMessage;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.providers.AiService;
import com.google.genai.Client;
import com.google.genai.ResponseStream;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.Part;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class GeminiAiService implements AiService {

    // Optional so the application still starts when a different provider is active.
    @ConfigProperty(name = "gemini.api.key")
    Optional<String> apiKey;

    @ConfigProperty(name = "gemini.model", defaultValue = "gemini-2.5-flash")
    String defaultModel;

    private Client geminiClient;

    @PostConstruct
    void init() {
        geminiClient = Client.builder().apiKey(apiKey.orElse("")).build();
    }

    @Override
    public boolean supports(AiModelProvider provider) {
        return provider == AiModelProvider.GEMINI;
    }

    @Override
    public AiModelProvider getProvider() {
        return AiModelProvider.GEMINI;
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
        // The google-genai client is blocking — run it on a worker thread.
        return Uni.createFrom()
                .item(() -> geminiClient.models.generateContent(defaultModel, buildContents(prompt), buildConfig(prompt)))
                .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
                .map(response -> response.text() == null ? "" : response.text());
    }

    @Override
    public Multi<String> stream(Prompt prompt) {
        return Multi.createFrom().<String>emitter(emitter -> {
                    try (ResponseStream<GenerateContentResponse> responseStream =
                                 geminiClient.models.generateContentStream(defaultModel, buildContents(prompt), buildConfig(prompt))) {
                        for (GenerateContentResponse chunk : responseStream) {
                            String token = chunk.text();
                            if (token != null && !token.isBlank()) {
                                emitter.emit(token);
                            }
                        }
                        emitter.complete();
                    } catch (Exception exception) {
                        emitter.fail(exception);
                    }
                })
                .runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
    }

    public Uni<String> fallbackAsk(Prompt prompt) {
        return Uni.createFrom().item("AI service is currently unavailable. Please try again later.");
    }

    // Gemini has no "system" role: system messages go into the config's
    // systemInstruction, and the assistant role is called "model".
    private List<Content> buildContents(Prompt prompt) {
        List<Content> contents = new ArrayList<>();
        for (AiMessage message : prompt.messages()) {
            if ("system".equals(message.role())) {
                continue;
            }
            String geminiRole = "assistant".equals(message.role()) ? "model" : "user";
            contents.add(Content.builder()
                    .role(geminiRole)
                    .parts(List.of(Part.fromText(message.content())))
                    .build());
        }
        return contents;
    }

    private GenerateContentConfig buildConfig(Prompt prompt) {
        List<String> systemInstructions = prompt.messages().stream()
                .filter(message -> "system".equals(message.role()))
                .map(AiMessage::content)
                .toList();

        GenerateContentConfig.Builder configBuilder = GenerateContentConfig.builder();
        if (!systemInstructions.isEmpty()) {
            configBuilder.systemInstruction(
                    Content.fromParts(Part.fromText(String.join("\n\n", systemInstructions))));
        }
        return configBuilder.build();
    }
}
