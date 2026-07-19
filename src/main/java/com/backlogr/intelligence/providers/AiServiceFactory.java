package com.backlogr.intelligence.providers;

import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.gemini.GeminiAiService;
import com.backlogr.intelligence.providers.ollama.OllamaAiService;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

@Startup
@ApplicationScoped
public class AiServiceFactory {

    @Inject
    OllamaAiService ollamaAiService;

    @Inject
    GeminiAiService geminiAiService;

    private static AiServiceFactory instance;

    @PostConstruct
    void init() {
        instance = this;
    }

    public static Optional<AiService> build(AiModelProvider provider) {
        return switch (provider) {
            case OLLAMA -> Optional.of(instance.ollamaAiService);
            case GEMINI -> Optional.of(instance.geminiAiService);
            case OPENAI -> Optional.empty();
        };
    }
}
