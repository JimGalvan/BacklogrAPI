package com.backlogr.tickets.domain.dto;

import java.util.List;

public record TicketWithComments(
    TicketAggregateResponse ticket,
    List<TicketCommentResponse> comments
) {}
