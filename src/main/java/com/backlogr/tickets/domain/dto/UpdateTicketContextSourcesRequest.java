package com.backlogr.tickets.domain.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record UpdateTicketContextSourcesRequest(
        @NotNull List<@NotNull UUID> sourceIds
) {}
