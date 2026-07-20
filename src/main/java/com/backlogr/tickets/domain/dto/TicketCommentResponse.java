package com.backlogr.tickets.domain.dto;

import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.tickets.domain.TicketMedia;

import java.time.Instant;
import java.util.List;

public record TicketCommentResponse(
    String id,
    String authorEmail,
    String authorName,
    RichTextContent body,
    List<TicketMedia> media,
    Instant createdAt,
    Instant updatedAt
) {
    public TicketCommentResponse {
        media = media == null ? List.of() : List.copyOf(media);
    }
}
