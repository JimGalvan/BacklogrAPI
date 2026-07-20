package com.backlogr.tickets.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.util.Objects;

/**
 * Provider-neutral rich text. The format describes how consumers should
 * interpret the native content without needing to know its provider.
 */
public record RichTextContent(RichTextFormat format, JsonNode content) {

    public RichTextContent {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(content, "content");
    }

    public static RichTextContent adf(JsonNode content) {
        return new RichTextContent(RichTextFormat.ADF, content);
    }

    public static RichTextContent markdown(String content) {
        return new RichTextContent(RichTextFormat.MARKDOWN, TextNode.valueOf(content == null ? "" : content));
    }

    public static RichTextContent html(String content) {
        return new RichTextContent(RichTextFormat.HTML, TextNode.valueOf(content == null ? "" : content));
    }

    public static RichTextContent plainText(String content) {
        return new RichTextContent(RichTextFormat.PLAIN_TEXT, TextNode.valueOf(content == null ? "" : content));
    }
}
