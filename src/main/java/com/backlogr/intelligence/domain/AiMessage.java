package com.backlogr.intelligence.domain;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public record AiMessage(String role, List<AiContentPart> parts) {

    public AiMessage {
        Objects.requireNonNull(role, "role");
        parts = List.copyOf(Objects.requireNonNull(parts, "parts"));
    }

    public static AiMessage user(String content) {
        return user(List.of(AiContentPart.text(content)));
    }

    public static AiMessage user(List<AiContentPart> parts) {
        return new AiMessage("user", parts);
    }

    public static AiMessage system(String content) {
        return new AiMessage("system", List.of(AiContentPart.text(content)));
    }

    public static AiMessage assistant(String content) {
        return new AiMessage("assistant", List.of(AiContentPart.text(content)));
    }

    /** Text-only fallback used by providers that do not map image parts yet. */
    public String content() {
        return parts.stream()
                .filter(AiContentPart.Text.class::isInstance)
                .map(AiContentPart.Text.class::cast)
                .map(AiContentPart.Text::text)
                .collect(Collectors.joining());
    }
}
