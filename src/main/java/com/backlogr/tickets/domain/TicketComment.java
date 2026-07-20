package com.backlogr.tickets.domain;

import java.time.Instant;
import java.util.List;

public record TicketComment(
    String id,
    String authorEmail,
    String authorName,
    RichTextContent body,
    List<TicketMedia> media,
    Instant createdAt,
    Instant updatedAt
) {
    public TicketComment {
        media = media == null ? List.of() : List.copyOf(media);
    }
}
