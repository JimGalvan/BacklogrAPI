package com.backlogr.tickets.domain.dto;

import com.backlogr.connections.domain.Provider;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;
import com.fasterxml.jackson.databind.JsonNode;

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
    JsonNode description,
    TicketStatus status,
    TicketPriority priority,
    String assignee,
    Integer storyPoints,
    List<String> tags,
    Instant createdAt,
    Instant importedAt
) {}
