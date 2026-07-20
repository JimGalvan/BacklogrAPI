package com.backlogr.tickets.domain;

import java.time.Instant;

public record TicketComment(
    String id,
    String authorEmail,
    String authorName,
    RichTextContent body,
    Instant createdAt,
    Instant updatedAt
) {}
