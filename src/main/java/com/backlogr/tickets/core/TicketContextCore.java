package com.backlogr.tickets.core;

import com.backlogr.common.Result;
import com.backlogr.sources.domain.Source;
import com.backlogr.sources.domain.SourceMapper;
import com.backlogr.sources.domain.dto.SourceResponse;
import com.backlogr.sources.repository.SourceRepository;
import com.backlogr.tickets.domain.Ticket;
import com.backlogr.tickets.domain.TicketContextSource;
import com.backlogr.tickets.domain.dto.UpdateTicketContextSourcesRequest;
import com.backlogr.tickets.repository.TicketContextSourceRepository;
import com.backlogr.tickets.repository.TicketRepository;
import com.backlogr.workspaces.core.BaseCore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class TicketContextCore extends BaseCore {

    @Inject
    TicketRepository ticketRepository;

    @Inject
    TicketContextSourceRepository ticketContextSourceRepository;

    @Inject
    SourceRepository sourceRepository;

    @Inject
    SourceMapper sourceMapper;

    public Result<List<SourceResponse>> getSources(
            UUID userId, UUID workspaceId, String ticketKey) {
        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        Ticket ticket = ticketRepository.findByTicketKeyAndWorkspaceId(ticketKey, workspaceId).orElse(null);
        if (ticket == null) return Result.notFound("Ticket " + ticketKey + " not found in this workspace.");

        Set<UUID> selectedIds = new LinkedHashSet<>(
                ticketContextSourceRepository.findSourceIdsByTicketId(ticket.id));
        List<Source> selected = sourceRepository.findByWorkspaceId(workspaceId).stream()
                .filter(source -> selectedIds.contains(source.id))
                .toList();
        return Result.ok(sourceMapper.toResponseList(selected));
    }

    @Transactional
    public Result<List<SourceResponse>> replaceSources(
            UUID userId,
            UUID workspaceId,
            String ticketKey,
            UpdateTicketContextSourcesRequest request) {
        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        Ticket ticket = ticketRepository.findByTicketKeyAndWorkspaceId(ticketKey, workspaceId).orElse(null);
        if (ticket == null) return Result.notFound("Ticket " + ticketKey + " not found in this workspace.");

        Set<UUID> requestedIds = new LinkedHashSet<>(request.sourceIds());
        List<Source> workspaceSources = sourceRepository.findByWorkspaceId(workspaceId);
        List<Source> selected = workspaceSources.stream()
                .filter(source -> requestedIds.contains(source.id))
                .toList();
        if (selected.size() != requestedIds.size()) {
            return Result.badRequest("Every selected source must belong to this workspace.");
        }

        ticketContextSourceRepository.deleteByTicketId(ticket.id);
        for (UUID sourceId : requestedIds) {
            TicketContextSource link = new TicketContextSource();
            link.ticketId = ticket.id;
            link.sourceId = sourceId;
            link.addedBy = userId;
            ticketContextSourceRepository.persist(link);
        }
        return Result.ok(sourceMapper.toResponseList(selected));
    }

    public List<UUID> selectedReadySourceIds(UUID workspaceId, String ticketKey) {
        return selectedReadySources(workspaceId, ticketKey).stream()
                .map(ReadySource::sourceId)
                .toList();
    }

    public List<ReadySource> selectedReadySources(UUID workspaceId, String ticketKey) {
        Ticket ticket = ticketRepository.findByTicketKeyAndWorkspaceId(ticketKey, workspaceId).orElse(null);
        if (ticket == null) return List.of();
        Set<UUID> selectedIds = new LinkedHashSet<>(
                ticketContextSourceRepository.findSourceIdsByTicketId(ticket.id));
        return sourceRepository.findByWorkspaceId(workspaceId).stream()
                .filter(source -> selectedIds.contains(source.id))
                .filter(source -> source.status == com.backlogr.sources.domain.SourceStatus.PROFILED)
                .map(source -> new ReadySource(source.id, source.indexedRevision))
                .toList();
    }

    public record ReadySource(UUID sourceId, String revision) {
    }

    public boolean hasSelectedSourceStillIndexing(UUID workspaceId, String ticketKey) {
        Ticket ticket = ticketRepository.findByTicketKeyAndWorkspaceId(ticketKey, workspaceId).orElse(null);
        if (ticket == null) return false;
        Set<UUID> selectedIds = new LinkedHashSet<>(
                ticketContextSourceRepository.findSourceIdsByTicketId(ticket.id));
        return sourceRepository.findByWorkspaceId(workspaceId).stream()
                .filter(source -> selectedIds.contains(source.id))
                .anyMatch(source -> source.status == com.backlogr.sources.domain.SourceStatus.CONNECTED
                        || source.status == com.backlogr.sources.domain.SourceStatus.PROFILING);
    }
}
