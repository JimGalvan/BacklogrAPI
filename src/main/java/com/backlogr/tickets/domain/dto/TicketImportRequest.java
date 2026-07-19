package com.backlogr.tickets.domain.dto;

import jakarta.validation.constraints.NotBlank;

public record TicketImportRequest(
    @NotBlank String url
) {}
