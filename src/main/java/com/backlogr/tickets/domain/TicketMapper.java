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
    @Mapping(target = "description", ignore = true)
    @Mapping(target = "media", expression = "java(java.util.List.of())")
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "priority", ignore = true)
    @Mapping(target = "assignee", ignore = true)
    @Mapping(target = "storyPoints", ignore = true)
    @Mapping(target = "tags", ignore = true)
    TicketAggregateResponse toResponse(Ticket ticket);

    List<TicketAggregateResponse> toResponseList(List<Ticket> tickets);
}
