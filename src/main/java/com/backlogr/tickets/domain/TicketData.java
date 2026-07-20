package com.backlogr.tickets.domain;

import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;
import java.time.Instant;
import java.util.List;

public record TicketData(
    String key,
    String title,
    RichTextContent description,
    List<TicketMedia> media,
    TicketStatus status,
    TicketPriority priority,
    String assignee,
    Integer storyPoints,
    List<String> tags,
    Instant externalCreatedAt
) {
    public TicketData {
        media = media == null ? List.of() : List.copyOf(media);
    }
}
