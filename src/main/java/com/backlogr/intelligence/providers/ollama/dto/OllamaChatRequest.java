package com.backlogr.intelligence.providers.ollama.dto;

import java.util.List;

public record OllamaChatRequest(String model, List<OllamaMessage> messages, boolean stream) {}
