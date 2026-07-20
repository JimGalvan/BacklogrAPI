package com.backlogr.intelligence.providers.openai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Covers both the blocking response (choices[].message) and the streaming
 * chunks (choices[].delta); only one of the two is populated per payload.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenAiChatResponse(List<Choice> choices) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Choice(OpenAiMessage message, OpenAiMessage delta) {}
}
