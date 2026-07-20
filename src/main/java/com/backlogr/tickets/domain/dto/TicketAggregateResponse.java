package com.backlogr.tickets.domain.dto;

import com.backlogr.connections.domain.Provider;
import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.tickets.domain.TicketMedia;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TicketAggregateResponse(
    UUID id,
    String ticketKey,
    UUID workspaceId,
    UUID importedBy,
    String projectKey,
    String title,
    Provider provider,
    String externalUrl,
    RichTextContent description,
    List<TicketMedia> media,
    TicketStatus status,
    TicketPriority priority,
    String assignee,
    Integer storyPoints,
    List<String> tags,
    Instant createdAt,
    Instant importedAt
) {
    public TicketAggregateResponse {
        media = media == null ? List.of() : List.copyOf(media);
    }
}
