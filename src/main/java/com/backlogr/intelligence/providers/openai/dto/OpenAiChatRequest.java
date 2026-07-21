package com.backlogr.intelligence.providers.openai.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OpenAiChatRequest(
        String model,
        List<OpenAiRequestMessage> messages,
        boolean stream,
        @JsonProperty("reasoning_effort") String reasoningEffort) {}
