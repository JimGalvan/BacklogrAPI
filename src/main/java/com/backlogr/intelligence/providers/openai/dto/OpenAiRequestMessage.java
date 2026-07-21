package com.backlogr.intelligence.providers.openai.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Request-only message shape; response messages remain text-only DTOs. */
public record OpenAiRequestMessage(String role, Object content) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ContentPart(
            String type,
            String text,
            @JsonProperty("image_url") ImageUrl imageUrl) {

        public static ContentPart text(String text) {
            return new ContentPart("text", text, null);
        }

        public static ContentPart image(String url, String detail) {
            return new ContentPart("image_url", null, new ImageUrl(url, detail));
        }
    }

    public record ImageUrl(String url, String detail) {
    }
}
