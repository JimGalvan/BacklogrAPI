package com.backlogr.intelligence.providers.ollama.dto;

public record OllamaChatResponse(String model, OllamaMessage message, boolean done) {}
