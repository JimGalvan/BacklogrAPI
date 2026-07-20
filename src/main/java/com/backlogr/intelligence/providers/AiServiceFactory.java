package com.backlogr.intelligence.providers;

import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.providers.gemini.GeminiAiService;
import com.backlogr.intelligence.providers.ollama.OllamaAiService;
import com.backlogr.intelligence.providers.openai.OpenAiAiService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

@ApplicationScoped
public class AiServiceFactory {

    @Inject
    OllamaAiService ollamaAiService;

    @Inject
    GeminiAiService geminiAiService;

    @Inject
    OpenAiAiService openAiAiService;

    public Optional<AiService> resolve(AiModelProvider provider) {
        return switch (provider) {
            case OLLAMA -> Optional.of(ollamaAiService);
            case GEMINI -> Optional.of(geminiAiService);
            case OPENAI -> Optional.of(openAiAiService);
        };
    }
}
