package com.backlogr.tickets.domain.dto;

import com.backlogr.tickets.domain.RichTextContent;

import java.time.Instant;

public record TicketCommentResponse(
    String id,
    String authorEmail,
    String authorName,
    RichTextContent body,
    Instant createdAt,
    Instant updatedAt
) {}
