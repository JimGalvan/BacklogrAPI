package com.backlogr.tickets.domain;

import java.util.Objects;

/**
 * Provider-neutral media discovered in ticket content. Provider adapters own
 * discovery and access; downstream analysis consumes this provenance only.
 */
public record TicketMedia(
        String id,
        TicketMediaType type,
        String url,
        String mimeType,
        String altText,
        TicketMediaOrigin origin,
        String commentId,
        String authorName,
        String authorEmail
) {
    public TicketMedia {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(origin, "origin");
    }
}
