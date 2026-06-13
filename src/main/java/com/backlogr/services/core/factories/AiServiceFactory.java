package com.backlogr.services.core.factories;

import com.backlogr.domain.enums.AiModelProvider;
import com.backlogr.services.ai.AiService;
import com.backlogr.services.ai.gemini.GeminiAiService;
import com.backlogr.services.ai.ollama.OllamaAiService;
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
