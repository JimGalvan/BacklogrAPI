package com.backlogr.tickets.domain;

import com.backlogr.tickets.domain.Ticket;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface TicketMapper {

    @Mapping(target = "createdAt",  source = "externalCreatedAt")
    @Mapping(target = "importedAt", source = "createdAt")
    TicketAggregateResponse toResponse(Ticket ticket);

    List<TicketAggregateResponse> toResponseList(List<Ticket> tickets);
}
